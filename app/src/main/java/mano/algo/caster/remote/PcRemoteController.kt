package mano.algo.caster.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Unified PC Remote dispatcher supporting three transport modes:
 * - [Mode.BLUETOOTH]: Built-in Bluetooth HID (no PC software required)
 * - [Mode.WIFI_FILE]: Wi-Fi HTTP long-poll to Caster's lightweight PC receiver script
 * - [Mode.WIFI_DONGLE]: Wi-Fi UDP HID bridge to an ESP32-S3 / Pico W USB dongle
 */
object PcRemoteController {
    enum class Mode {
        BLUETOOTH,
        WIFI_FILE,
        WIFI_DONGLE,
    }

    private val _mode = MutableStateFlow(Mode.BLUETOOTH)
    val mode: StateFlow<Mode> = _mode.asStateFlow()
    private val udpScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun setMode(newMode: Mode) {
        _mode.value = newMode
    }

    fun sendMouseMove(dx: Int, dy: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMouseMove(dx, dy)
            Mode.WIFI_FILE -> {
                if (PcUdpInputClient.isConfigured()) {
                    udpScope.launch {
                        if (!PcUdpInputClient.sendMove(dx, dy)) PcWifiFileBridge.sendMouseMove(dx, dy)
                    }
                } else {
                    PcWifiFileBridge.sendMouseMove(dx, dy)
                }
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMouseMove(dx, dy)
        }
    }

    fun sendMouseClick(buttonMask: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMouseClick(buttonMask)
            Mode.WIFI_FILE -> {
                if (PcUdpInputClient.isConfigured()) {
                    udpScope.launch {
                        if (!PcUdpInputClient.sendClick(buttonMask)) PcWifiFileBridge.sendMouseClick(buttonMask)
                    }
                } else {
                    PcWifiFileBridge.sendMouseClick(buttonMask)
                }
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMouseClick(buttonMask)
        }
    }

    fun sendMouseDown(buttonMask: Int) {
        if (_mode.value == Mode.WIFI_FILE) {
            if (PcUdpInputClient.isConfigured()) {
                udpScope.launch {
                    if (!PcUdpInputClient.sendDown(buttonMask)) PcWifiFileBridge.sendMouseDown(buttonMask)
                }
            } else {
                PcWifiFileBridge.sendMouseDown(buttonMask)
            }
        }
    }

    fun sendMouseUp(buttonMask: Int) {
        if (_mode.value == Mode.WIFI_FILE) {
            if (PcUdpInputClient.isConfigured()) {
                udpScope.launch {
                    if (!PcUdpInputClient.sendUp(buttonMask)) PcWifiFileBridge.sendMouseUp(buttonMask)
                }
            } else {
                PcWifiFileBridge.sendMouseUp(buttonMask)
            }
        }
    }

    fun sendSystemAction(action: String) {
        if (_mode.value == Mode.WIFI_FILE) PcWifiFileBridge.sendSystemAction(action)
    }

    fun sendMouseScroll(wheel: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMouseScroll(wheel)
            Mode.WIFI_FILE -> {
                if (PcUdpInputClient.isConfigured()) {
                    udpScope.launch {
                        if (!PcUdpInputClient.sendWheel(wheel)) PcWifiFileBridge.sendMouseScroll(wheel)
                    }
                } else {
                    PcWifiFileBridge.sendMouseScroll(wheel)
                }
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMouseScroll(wheel)
        }
    }

    fun sendMouseScrollH(wheelH: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMouseScrollH(wheelH)
            Mode.WIFI_FILE -> PcWifiFileBridge.sendMouseScrollH(wheelH)
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMouseScrollH(wheelH)
        }
    }

    fun sendKey(modifier: Int, usageId: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendKey(modifier, usageId)
            Mode.WIFI_FILE -> PcWifiFileBridge.sendKey(modifier, usageId)
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendKey(modifier, usageId)
        }
    }

    fun sendMediaKey(usage16: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMediaKey(usage16)
            Mode.WIFI_FILE -> PcWifiFileBridge.sendMediaKey(usage16)
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMediaKey(usage16)
        }
    }

    fun typeText(text: String) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.typeText(text)
            Mode.WIFI_FILE -> PcWifiFileBridge.typeText(text)
            Mode.WIFI_DONGLE -> PcWifiDongleController.typeText(text)
        }
    }
}
