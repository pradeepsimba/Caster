package mano.algo.caster.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mano.algo.caster.CrashLog
import java.util.concurrent.Executors

/**
 * Pure-Kotlin USB/Bluetooth HID Report Descriptor & byte builders for a Combo Mouse + Keyboard + Media remote.
 * Kept free of Android classes so it can be unit-tested on the JVM.
 */
object HidReports {
    const val REPORT_ID_MOUSE = 1
    const val REPORT_ID_KEYBOARD = 2
    const val REPORT_ID_CONSUMER = 3

    const val MOD_LCTRL = 0x01
    const val MOD_LSHIFT = 0x02
    const val MOD_LALT = 0x04
    const val MOD_LGUI = 0x08

    const val KEY_ENTER = 0x28
    const val KEY_ESC = 0x29
    const val KEY_BACKSPACE = 0x2A
    const val KEY_TAB = 0x2B
    const val KEY_SPACE = 0x2C
    const val KEY_F5 = 0x3E
    const val KEY_RIGHT = 0x4F
    const val KEY_LEFT = 0x50
    const val KEY_DOWN = 0x51
    const val KEY_UP = 0x52

    const val MEDIA_NEXT = 0x00B5
    const val MEDIA_PREV = 0x00B6
    const val MEDIA_PLAY_PAUSE = 0x00CD
    const val MEDIA_MUTE = 0x00E2
    const val MEDIA_VOL_UP = 0x00E9
    const val MEDIA_VOL_DOWN = 0x00EA

    /** Standard combo Mouse (ID 1) + Keyboard (ID 2) + Consumer Media Control (ID 3) HID descriptor. */
    val DESCRIPTOR: ByteArray = byteArrayOf(
        // Report ID 1: Mouse (3 buttons, X, Y, Wheel)
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x02, // Usage (Mouse)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), REPORT_ID_MOUSE.toByte(),
        0x09, 0x01, // Usage (Pointer)
        0xA1.toByte(), 0x00, // Collection (Physical)
        0x05, 0x09, // Usage Page (Button)
        0x19, 0x01, // Usage Minimum (1)
        0x29, 0x03, // Usage Maximum (3)
        0x15, 0x00, // Logical Minimum (0)
        0x25, 0x01, // Logical Maximum (1)
        0x95.toByte(), 0x03, // Report Count (3)
        0x75, 0x01, // Report Size (1)
        0x81.toByte(), 0x02, // Input (Data, Variable, Absolute)
        0x95.toByte(), 0x01, // Report Count (1)
        0x75, 0x05, // Report Size (5) padding
        0x81.toByte(), 0x03, // Input (Constant)
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x30, // Usage (X)
        0x09, 0x31, // Usage (Y)
        0x09, 0x38, // Usage (Wheel)
        0x15, 0x81.toByte(), // Logical Minimum (-127)
        0x25, 0x7F, // Logical Maximum (127)
        0x75, 0x08, // Report Size (8)
        0x95.toByte(), 0x03, // Report Count (3)
        0x81.toByte(), 0x06, // Input (Data, Variable, Relative)
        0xC0.toByte(), // End Collection (Physical)
        0xC0.toByte(), // End Collection (Application)

        // Report ID 2: Keyboard (Modifier + Reserved + 6 keys)
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x06, // Usage (Keyboard)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), REPORT_ID_KEYBOARD.toByte(),
        0x05, 0x07, // Usage Page (Keyboard/Keypad)
        0x19, 0xE0.toByte(), // Usage Minimum (Left Control)
        0x29, 0xE7.toByte(), // Usage Maximum (Right GUI)
        0x15, 0x00,
        0x25, 0x01,
        0x75, 0x01,
        0x95.toByte(), 0x08,
        0x81.toByte(), 0x02, // Modifier byte
        0x95.toByte(), 0x01,
        0x75, 0x08,
        0x81.toByte(), 0x01, // Reserved byte
        0x95.toByte(), 0x06,
        0x75, 0x08,
        0x15, 0x00,
        0x25, 0x65,
        0x05, 0x07,
        0x19, 0x00,
        0x29, 0x65,
        0x81.toByte(), 0x00, // 6 key array
        0xC0.toByte(), // End Collection

        // Report ID 3: Consumer Control (Media keys)
        0x05, 0x0C, // Usage Page (Consumer)
        0x09, 0x01, // Usage (Consumer Control)
        0xA1.toByte(), 0x01,
        0x85.toByte(), REPORT_ID_CONSUMER.toByte(),
        0x19, 0x00,
        0x2A, 0xFF.toByte(), 0x02,
        0x15, 0x00,
        0x26, 0xFF.toByte(), 0x02,
        0x95.toByte(), 0x01,
        0x75, 0x10, // 16-bit usage
        0x81.toByte(), 0x00,
        0xC0.toByte(),
    )

    fun mouseReport(buttons: Int, dx: Int, dy: Int, wheel: Int = 0): ByteArray = byteArrayOf(
        (buttons and 0x07).toByte(),
        dx.coerceIn(-127, 127).toByte(),
        dy.coerceIn(-127, 127).toByte(),
        wheel.coerceIn(-127, 127).toByte(),
    )

    fun keyboardReport(modifier: Int, keyCode: Int): ByteArray = byteArrayOf(
        (modifier and 0xFF).toByte(),
        0x00,
        (keyCode and 0xFF).toByte(),
        0x00,
        0x00,
        0x00,
        0x00,
        0x00,
    )

    fun consumerReport(usage16: Int): ByteArray = byteArrayOf(
        (usage16 and 0xFF).toByte(),
        ((usage16 ushr 8) and 0xFF).toByte(),
    )

    /** Maps a printable US-QWERTY character to `(modifier, hidUsageId)`. Returns null if unmapped. */
    fun charToHid(c: Char): Pair<Int, Int>? = when (c) {
        in 'a'..'z' -> 0 to (0x04 + (c.code - 'a'.code))
        in 'A'..'Z' -> MOD_LSHIFT to (0x04 + (c.code - 'A'.code))
        in '1'..'9' -> 0 to (0x1E + (c.code - '1'.code))
        '0' -> 0 to 0x27
        '\n', '\r' -> 0 to KEY_ENTER
        '\t' -> 0 to KEY_TAB
        '\b' -> 0 to KEY_BACKSPACE
        ' ' -> 0 to KEY_SPACE
        '-' -> 0 to 0x2D
        '_' -> MOD_LSHIFT to 0x2D
        '=' -> 0 to 0x2E
        '+' -> MOD_LSHIFT to 0x2E
        '[' -> 0 to 0x2F
        '{' -> MOD_LSHIFT to 0x2F
        ']' -> 0 to 0x30
        '}' -> MOD_LSHIFT to 0x30
        '\\' -> 0 to 0x31
        '|' -> MOD_LSHIFT to 0x31
        ';' -> 0 to 0x33
        ':' -> MOD_LSHIFT to 0x33
        '\'' -> 0 to 0x34
        '"' -> MOD_LSHIFT to 0x34
        '`' -> 0 to 0x35
        '~' -> MOD_LSHIFT to 0x35
        ',' -> 0 to 0x36
        '<' -> MOD_LSHIFT to 0x36
        '.' -> 0 to 0x37
        '>' -> MOD_LSHIFT to 0x37
        '/' -> 0 to 0x38
        '?' -> MOD_LSHIFT to 0x38
        '!' -> MOD_LSHIFT to 0x1E
        '@' -> MOD_LSHIFT to 0x1F
        '#' -> MOD_LSHIFT to 0x20
        '$' -> MOD_LSHIFT to 0x21
        '%' -> MOD_LSHIFT to 0x22
        '^' -> MOD_LSHIFT to 0x23
        '&' -> MOD_LSHIFT to 0x24
        '*' -> MOD_LSHIFT to 0x25
        '(' -> MOD_LSHIFT to 0x26
        ')' -> MOD_LSHIFT to 0x27
        else -> null
    }
}

data class BondedBtDevice(
    val name: String,
    val address: String,
)

/**
 * Registers the phone as a real Bluetooth HID Combo Mouse + Keyboard ([BluetoothHidDevice])
 * so any paired computer (Windows, macOS, Linux) can be controlled directly over Bluetooth.
 */
object BluetoothHidController {
    sealed class State {
        data object Unsupported : State()
        data object NeedsPermission : State()
        data object BluetoothOff : State()
        data object Registering : State()
        data class Ready(val paired: List<BondedBtDevice>) : State()
        data class Connecting(val device: BondedBtDevice, val paired: List<BondedBtDevice>) : State()
        data class Connected(val device: BondedBtDevice, val paired: List<BondedBtDevice>) : State()
        data class Error(val message: String) : State()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val executor = Executors.newSingleThreadExecutor()

    private val _state = MutableStateFlow<State>(State.Registering)
    val state: StateFlow<State> = _state.asStateFlow()

    private var appContext: Context? = null
    private var hidDevice: BluetoothHidDevice? = null
    private var connectedBtDevice: BluetoothDevice? = null
    private var appRegistered = false

    fun isSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) return false
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        val st = _state.value
        if (st is State.Unsupported) return false
        if (st is State.Error && adapter.isEnabled) return false
        return true
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun tryEnableBluetooth(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return false
        if (!hasConnectPermission(context)) return false
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        if (adapter.isEnabled) {
            init(context)
            return true
        }
        val started = runCatching { adapter.enable() }.getOrDefault(false)
        if (started) {
            val app = context.applicationContext
            scope.launch {
                repeat(8) {
                    delay(350)
                    if (adapter.isEnabled) {
                        init(app)
                        return@launch
                    }
                }
            }
        }
        return started
    }

    fun hasConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun init(context: Context) {
        appContext = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.value = State.Unsupported
            return
        }
        if (!hasConnectPermission(context)) {
            _state.value = State.NeedsPermission
            return
        }
        val bm = context.getSystemService(BluetoothManager::class.java)
        val adapter = bm?.adapter
        if (adapter == null) {
            _state.value = State.Unsupported
            return
        }
        if (!adapter.isEnabled) {
            _state.value = State.BluetoothOff
            return
        }
        if (hidDevice != null && appRegistered) {
            refreshDevices()
            return
        }
        _state.value = State.Registering
        val ok = runCatching {
            adapter.getProfileProxy(context.applicationContext, profileListener, BluetoothProfile.HID_DEVICE)
        }.getOrDefault(false)
        if (!ok) {
            _state.value = State.Error("Bluetooth HID Device profile is disabled by this phone's system ROM.")
            return
        }
        scope.launch {
            delay(3_000)
            if (_state.value is State.Registering) {
                _state.value = State.Error("Bluetooth HID service did not respond on this device.")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshDevices() {
        val ctx = appContext ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasConnectPermission(ctx)) return
        val bm = ctx.getSystemService(BluetoothManager::class.java) ?: return
        val adapter = bm.adapter ?: return
        if (!adapter.isEnabled) {
            _state.value = State.BluetoothOff
            return
        }
        val paired = runCatching {
            adapter.bondedDevices.orEmpty().map {
                BondedBtDevice(name = it.name?.takeIf { n -> n.isNotBlank() } ?: it.address, address = it.address)
            }.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())

        val dev = connectedBtDevice
        if (dev != null) {
            val bonded = BondedBtDevice(dev.name?.takeIf { it.isNotBlank() } ?: dev.address, dev.address)
            _state.value = State.Connected(bonded, paired)
        } else if (appRegistered) {
            _state.value = State.Ready(paired)
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        val ctx = appContext ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasConnectPermission(ctx)) return
        val hid = hidDevice ?: run {
            init(ctx)
            return
        }
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        val target = adapter.bondedDevices?.firstOrNull { it.address == address } ?: return
        val paired = (_state.value as? State.Ready)?.paired ?: emptyList()
        val info = BondedBtDevice(target.name ?: target.address, target.address)
        _state.value = State.Connecting(info, paired)
        runCatching { hid.connect(target) }.onFailure {
            _state.value = State.Error(it.message ?: "Bluetooth HID connect failed")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { hid.disconnect(dev) }
        }
        connectedBtDevice = null
        refreshDevices()
    }

    @SuppressLint("MissingPermission")
    fun sendMouseMove(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        sendReport(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, dx, dy, 0))
    }

    @SuppressLint("MissingPermission")
    fun sendMouseClick(buttonMask: Int) {
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        scope.launch {
            runCatching {
                hid.sendReport(dev, HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(buttonMask, 0, 0, 0))
                delay(18)
                hid.sendReport(dev, HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, 0, 0, 0))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun sendMouseScroll(wheel: Int) {
        if (wheel == 0) return
        sendReport(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, 0, 0, wheel))
    }

    @SuppressLint("MissingPermission")
    fun sendMouseScrollH(wheelH: Int) {
        if (wheelH == 0) return
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        scope.launch {
            runCatching {
                hid.sendReport(dev, HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(HidReports.MOD_LSHIFT, 0))
                hid.sendReport(dev, HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, 0, 0, wheelH))
                delay(18)
                hid.sendReport(dev, HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(0, 0))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun sendKey(modifier: Int, usageId: Int) {
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        scope.launch {
            runCatching {
                hid.sendReport(dev, HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(modifier, usageId))
                delay(18)
                hid.sendReport(dev, HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(0, 0))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun sendMediaKey(usage16: Int) {
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        scope.launch {
            runCatching {
                hid.sendReport(dev, HidReports.REPORT_ID_CONSUMER, HidReports.consumerReport(usage16))
                delay(25)
                hid.sendReport(dev, HidReports.REPORT_ID_CONSUMER, HidReports.consumerReport(0))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun typeText(text: String) {
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || text.isEmpty()) return
        scope.launch {
            for (ch in text) {
                val (mod, key) = HidReports.charToHid(ch) ?: continue
                runCatching {
                    hid.sendReport(dev, HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(mod, key))
                    delay(14)
                    hid.sendReport(dev, HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(0, 0))
                    delay(10)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendReport(reportId: Int, data: ByteArray) {
        val dev = connectedBtDevice ?: return
        val hid = hidDevice ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching { hid.sendReport(dev, reportId, data) }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private val profileListener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            val hid = proxy as? BluetoothHidDevice ?: return
            hidDevice = hid
            val sdp = BluetoothHidDeviceAppSdpSettings(
                "Caster Touchpad",
                "Bluetooth Mouse & Keyboard",
                "Caster",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                HidReports.DESCRIPTOR,
            )
            runCatching {
                hid.registerApp(sdp, null, null, executor, hidCallback)
            }.onFailure {
                _state.value = State.Error(it.message ?: "Failed to register Bluetooth HID")
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                connectedBtDevice = null
                appRegistered = false
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private val hidCallback = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            appRegistered = registered
            appContext?.let { CrashLog.note(it, "BT HID registered=$registered") }
            if (registered) {
                if (pluggedDevice != null) {
                    val hid = hidDevice
                    if (hid != null && hid.getConnectionState(pluggedDevice) == BluetoothProfile.STATE_CONNECTED) {
                        connectedBtDevice = pluggedDevice
                    }
                }
                refreshDevices()
            } else {
                connectedBtDevice = null
                _state.value = State.Error("Bluetooth HID unregistered")
            }
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedBtDevice = device
                    appContext?.let { CrashLog.note(it, "BT HID connected: ${device?.address}") }
                    refreshDevices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedBtDevice?.address == device?.address) connectedBtDevice = null
                    appContext?.let { CrashLog.note(it, "BT HID disconnected") }
                    refreshDevices()
                }
            }
        }
    }
}
