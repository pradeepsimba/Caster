package mano.algo.caster.remote

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mano.algo.caster.server.RemoteControl
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors

/**
 * Wi-Fi bridge for controlling a PC running Caster's lightweight receiver script.
 * The PC script long-polls `/api/pc-remote/events` on [mano.algo.caster.server.LocalMediaServer]
 * and executes mouse, keyboard, and media events locally.
 */
object PcWifiFileBridge {
    sealed class State {
        data class WaitingForPc(val receiverRunning: Boolean = false) : State()
        data class Connected(val pcName: String, val lastSeenMs: Long) : State()
    }

    private const val STALE_MS = 7_500L
    private const val MAX_QUEUED = 64
    private const val PREFS_NAME = "pc_remote_prefs"
    private const val KEY_AUTH = "pc_remote_key"

    private val queue = ConcurrentLinkedQueue<String>()
    private val waiter = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<State>(State.WaitingForPc(false))
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var lastPollAt = 0L

    @Volatile
    private var lastBackgroundPollAt = 0L

    @Volatile
    private var connectedName = "PC Receiver"

    @Volatile
    private var paused = false

    init {
        scope.launch {
            while (true) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                val last = lastPollAt
                val running = lastBackgroundPollAt > 0L && now - lastBackgroundPollAt <= STALE_MS
                if (last > 0L && now - last > STALE_MS) {
                    if (_state.value != State.WaitingForPc(running)) {
                        _state.value = State.WaitingForPc(running)
                    }
                } else if (_state.value is State.WaitingForPc) {
                    if (_state.value != State.WaitingForPc(running)) {
                        _state.value = State.WaitingForPc(running)
                    }
                }
            }
        }
    }

    @Synchronized
    fun authKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_AUTH, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val generated = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_AUTH, generated).apply()
        return generated
    }

    fun isValidKey(context: Context, key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        return key == authKey(context)
    }

    /** Marks the PC receiver as alive (called by `/api/pc-remote/events`). */
    fun markAlive(pcName: String?) {
        val now = System.currentTimeMillis()
        lastBackgroundPollAt = now
        val label = pcName?.takeIf { it.isNotBlank() } ?: connectedName
        connectedName = label
        if (paused) {
            if (_state.value != State.WaitingForPc(true)) {
                _state.value = State.WaitingForPc(true)
            }
            return
        }
        lastPollAt = now
        _state.value = State.Connected(label, now)
    }

    fun markStopped() {
        lastPollAt = 0L
        lastBackgroundPollAt = 0L
        queue.clear()
        synchronized(waiter) { (waiter as Object).notifyAll() }
        _state.value = State.WaitingForPc(false)
    }

    fun resume() {
        paused = false
    }

    fun tryReconnect(): Boolean {
        paused = false
        val now = System.currentTimeMillis()
        if (lastBackgroundPollAt > 0L && now - lastBackgroundPollAt <= STALE_MS) {
            lastPollAt = now
            _state.value = State.Connected(connectedName, now)
            return true
        }
        return false
    }

    fun disconnect() {
        paused = true
        lastPollAt = 0L
        queue.clear()
        synchronized(waiter) { (waiter as Object).notifyAll() }
        val running = lastBackgroundPollAt > 0L && System.currentTimeMillis() - lastBackgroundPollAt <= STALE_MS
        _state.value = State.WaitingForPc(running)
    }

    /** Tells any open Caster webpage on the PC to auto-download the receiver script. */
    fun triggerAutoDownloadOnWebClients(): Int {
        val clients = RemoteControl.all.value
        clients.forEach { st ->
            RemoteControl.send(st.deviceId, "download-pc-remote")
        }
        return clients.size
    }

    fun sendMouseMove(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        enqueue("m:$dx,$dy")
    }

    fun sendMouseClick(buttonMask: Int) {
        enqueue("c:$buttonMask")
    }

    fun sendMouseScroll(wheel: Int) {
        if (wheel == 0) return
        enqueue("s:$wheel")
    }

    fun sendMouseScrollH(wheelH: Int) {
        if (wheelH == 0) return
        enqueue("sh:$wheelH")
    }

    fun sendKey(modifier: Int, usageId: Int) {
        enqueue("k:$modifier,$usageId")
    }

    fun sendMediaKey(usage16: Int) {
        enqueue("mk:$usage16")
    }

    fun typeText(text: String) {
        if (text.isEmpty()) return
        // Base64-free safe encoding: replace newlines/tabs, send UTF-8 text
        val clean = text.replace("\r", "").replace("\n", " ")
        enqueue("t:$clean")
    }

    private fun enqueue(cmd: String) {
        if (queue.size >= MAX_QUEUED) {
            queue.poll()
        }
        queue.add(cmd)
        synchronized(waiter) { (waiter as Object).notifyAll() }
    }

    fun drainOrWait(waitMs: Long): List<String> {
        drain().takeIf { it.isNotEmpty() }?.let { return it }
        if (waitMs <= 0L) return emptyList()
        synchronized(waiter) {
            drain().takeIf { it.isNotEmpty() }?.let { return it }
            runCatching { (waiter as Object).wait(waitMs) }
        }
        return drain()
    }

    private fun drain(): List<String> = generateSequence { queue.poll() }.toList()
}

/**
 * Wi-Fi UDP HID bridge for a tiny USB dongle (ESP32-S3 / Raspberry Pi Pico W) plugged into any PC.
 * Sends raw HID report frames `[reportId, ...payload]` over UDP port 4210 so the dongle forwards
 * them directly over USB HID with zero PC software or configuration.
 */
object PcWifiDongleController {
    const val DEFAULT_PORT = 4210
    private const val PREFS_NAME = "pc_dongle_prefs"
    private const val KEY_HOST = "dongle_host"
    private const val DISCOVER_REQ = "CASTER_HID_DISCOVER"
    private const val DISCOVER_ACK = "CASTER_HID_DONGLE"

    sealed class State {
        data object Unconfigured : State()
        data object Searching : State()
        data class Connected(val host: String, val port: Int) : State()
        data class Error(val message: String) : State()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val executor = Executors.newSingleThreadExecutor()

    private val _state = MutableStateFlow<State>(State.Unconfigured)
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var targetHost: String? = null

    @Volatile
    private var targetPort: Int = DEFAULT_PORT

    @Volatile
    private var resolvedAddr: InetAddress? = null

    @Volatile
    private var socket: DatagramSocket? = null

    fun init(context: Context) {
        if (_state.value is State.Connected) return
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HOST, null)
            ?.trim()
            .orEmpty()
        if (saved.isNotEmpty()) {
            connect(context, saved)
        }
    }

    fun connect(context: Context, hostInput: String) {
        val trimmed = hostInput.trim()
        if (trimmed.isEmpty()) return
        val parts = trimmed.split(":")
        val host = parts[0].trim()
        val port = parts.getOrNull(1)?.toIntOrNull() ?: DEFAULT_PORT
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HOST, if (port == DEFAULT_PORT) host else "$host:$port")
            .apply()
        scope.launch {
            runCatching {
                val addr = InetAddress.getByName(host)
                resolvedAddr = addr
                targetHost = host
                targetPort = port
                if (socket == null || socket?.isClosed == true) {
                    socket = DatagramSocket()
                }
                _state.value = State.Connected(host, port)
            }.onFailure {
                _state.value = State.Error(it.message ?: "Invalid dongle address")
            }
        }
    }

    fun disconnect() {
        targetHost = null
        resolvedAddr = null
        _state.value = State.Unconfigured
    }

    fun discover(context: Context) {
        _state.value = State.Searching
        scope.launch {
            var foundHost: String? = null
            var foundPort = DEFAULT_PORT
            runCatching {
                DatagramSocket().use { sock ->
                    sock.broadcast = true
                    sock.soTimeout = 1_500
                    val req = DISCOVER_REQ.toByteArray(Charsets.UTF_8)
                    val bcast = InetAddress.getByName("255.255.255.255")
                    sock.send(DatagramPacket(req, req.size, bcast, DEFAULT_PORT))
                    val buf = ByteArray(128)
                    val resp = DatagramPacket(buf, buf.size)
                    sock.receive(resp)
                    val msg = String(resp.data, 0, resp.length, Charsets.UTF_8).trim()
                    if (msg.startsWith(DISCOVER_ACK)) {
                        foundHost = resp.address.hostAddress
                        foundPort = msg.substringAfter(":", "").toIntOrNull() ?: DEFAULT_PORT
                    }
                }
            }
            val host = foundHost
            if (host != null) {
                connect(context, if (foundPort == DEFAULT_PORT) host else "$host:$foundPort")
            } else {
                _state.value = State.Error("No dongle found — enter IP")
            }
        }
    }

    fun sendMouseMove(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        sendFrame(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, dx, dy, 0))
    }

    fun sendMouseClick(buttonMask: Int) {
        sendFrame(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(buttonMask, 0, 0, 0))
        sendFrame(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, 0, 0, 0))
    }

    fun sendMouseScroll(wheel: Int) {
        if (wheel == 0) return
        sendFrame(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, 0, 0, wheel))
    }

    fun sendMouseScrollH(wheelH: Int) {
        if (wheelH == 0) return
        executor.execute {
            sendFrameSync(HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(HidReports.MOD_LSHIFT, 0))
            sendFrameSync(HidReports.REPORT_ID_MOUSE, HidReports.mouseReport(0, 0, 0, wheelH))
            sendFrameSync(HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(0, 0))
        }
    }

    fun sendKey(modifier: Int, usageId: Int) {
        sendFrame(HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(modifier, usageId))
        sendFrame(HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(0, 0))
    }

    fun sendMediaKey(usage16: Int) {
        sendFrame(HidReports.REPORT_ID_CONSUMER, HidReports.consumerReport(usage16))
        sendFrame(HidReports.REPORT_ID_CONSUMER, HidReports.consumerReport(0))
    }

    fun typeText(text: String) {
        if (text.isEmpty()) return
        executor.execute {
            for (ch in text) {
                val (mod, key) = HidReports.charToHid(ch) ?: continue
                sendFrameSync(HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(mod, key))
                sendFrameSync(HidReports.REPORT_ID_KEYBOARD, HidReports.keyboardReport(0, 0))
                runCatching { Thread.sleep(10) }
            }
        }
    }

    private fun sendFrame(reportId: Int, payload: ByteArray) {
        executor.execute { sendFrameSync(reportId, payload) }
    }

    private fun sendFrameSync(reportId: Int, payload: ByteArray) {
        val addr = resolvedAddr ?: return
        val sock = socket ?: return
        val frame = ByteArray(1 + payload.size)
        frame[0] = reportId.toByte()
        System.arraycopy(payload, 0, frame, 1, payload.size)
        runCatching {
            sock.send(DatagramPacket(frame, frame.size, addr, targetPort))
        }
    }
}
