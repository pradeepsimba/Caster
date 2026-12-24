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
    // One at a time, so a button-up can never overtake its button-down.
    private val udpScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /** UDP only while it is configured and the PC does not report that the packets are lost on the way. */
    private fun useUdp(): Boolean = PcUdpInputClient.isConfigured() && PcWifiFileBridge.udpUsable()

    private val gamepadSeq = java.util.concurrent.atomic.AtomicInteger((System.nanoTime() / 1_000_000L).toInt() and 0xFFFF)

    /**
     * Sends the whole state of the game controller to the PC app (Wi-Fi PC App only). The PC compares it with what it
     * holds, so repeating it is harmless and a lost one is replaced by the next; see [GamepadState].
     */
    fun sendGamepad(state: GamepadState) {
        if (_mode.value != Mode.WIFI_FILE) return
        val seq = gamepadSeq.incrementAndGet() and 0xFFFF
        if (useUdp()) {
            udpScope.launch {
                if (!PcUdpInputClient.sendGamepad(seq, state)) PcWifiFileBridge.sendGamepad(GamepadPacket.httpCommand(seq, state))
            }
        } else {
            PcWifiFileBridge.sendGamepad(GamepadPacket.httpCommand(seq, state))
        }
    }

    /** Names the game layout that is open; the PC app uses the keys it has set for that name (see `gamepadProfiles`). */
    fun sendGamepadProfile(name: String) {
        if (_mode.value != Mode.WIFI_FILE) return
        val clean = name.replace(Regex("[\\p{Cntrl}]"), " ").trim().take(GamepadLayout.MAX_NAME)
        if (clean.isNotEmpty()) PcWifiFileBridge.sendGamepadProfile("gpl:$clean")
    }

    fun setMode(newMode: Mode) {
        _mode.value = newMode
    }

    private fun toBackendButton(buttonMask: Int): Int = when (buttonMask) {
        1 -> 1
        2 -> 2
        4 -> 3
        else -> buttonMask
    }

    private fun trySendWebRtc(payload: org.json.JSONObject): Boolean =
        runCatching { PcReverseStream.sendDataChannelControl(payload.toString()) }.getOrDefault(false)

    fun sendMouseMove(dx: Int, dy: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMouseMove(dx, dy)
            Mode.WIFI_FILE -> {
                if (trySendWebRtc(org.json.JSONObject().put("type", "move").put("dx", dx).put("dy", dy))) return
                if (useUdp()) {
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
                val btn = toBackendButton(buttonMask)
                if (trySendWebRtc(org.json.JSONObject().put("type", "click").put("button", btn))) return
                if (useUdp()) {
                    udpScope.launch {
                        if (!PcUdpInputClient.sendClick(btn)) PcWifiFileBridge.sendMouseClick(btn)
                    }
                } else {
                    PcWifiFileBridge.sendMouseClick(btn)
                }
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMouseClick(buttonMask)
        }
    }

    fun sendMouseDown(buttonMask: Int) {
        if (_mode.value == Mode.WIFI_FILE) {
            val btn = toBackendButton(buttonMask)
            if (trySendWebRtc(org.json.JSONObject().put("type", "down").put("button", btn))) return
            if (useUdp()) {
                udpScope.launch {
                    if (!PcUdpInputClient.sendDown(btn)) PcWifiFileBridge.sendMouseDown(btn)
                }
            } else {
                PcWifiFileBridge.sendMouseDown(btn)
            }
        }
    }

    fun sendMouseUp(buttonMask: Int) {
        if (_mode.value == Mode.WIFI_FILE) {
            val btn = toBackendButton(buttonMask)
            if (trySendWebRtc(org.json.JSONObject().put("type", "up").put("button", btn))) return
            if (useUdp()) {
                udpScope.launch {
                    if (!PcUdpInputClient.sendUp(btn)) PcWifiFileBridge.sendMouseUp(btn)
                }
            } else {
                PcWifiFileBridge.sendMouseUp(btn)
            }
        }
    }

    /** Tells the PC app to send the process or application list now (older PC apps ignore it and answer within a second). */
    fun sendToolsNow() {
        if (_mode.value == Mode.WIFI_FILE) PcWifiFileBridge.sendToolsNow()
    }

    fun sendSystemAction(action: String) {
        if (_mode.value == Mode.WIFI_FILE) {
            if (trySendWebRtc(org.json.JSONObject().put("type", "system").put("action", action))) return
            PcWifiFileBridge.sendSystemAction(action)
        }
    }

    fun sendMouseScroll(wheel: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMouseScroll(wheel)
            Mode.WIFI_FILE -> {
                if (trySendWebRtc(org.json.JSONObject().put("type", "wheel").put("delta", wheel))) return
                if (useUdp()) {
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
            Mode.WIFI_FILE -> {
                if (trySendWebRtc(org.json.JSONObject().put("type", "hwheel").put("delta", wheelH))) return
                PcWifiFileBridge.sendMouseScrollH(wheelH)
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMouseScrollH(wheelH)
        }
    }

    fun sendKey(modifier: Int, usageId: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendKey(modifier, usageId)
            Mode.WIFI_FILE -> {
                if (trySendWebRtc(org.json.JSONObject().put("type", "key").put("mods", modifier).put("usage", usageId))) return
                PcWifiFileBridge.sendKey(modifier, usageId)
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendKey(modifier, usageId)
        }
    }

    fun sendMediaKey(usage16: Int) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.sendMediaKey(usage16)
            Mode.WIFI_FILE -> {
                if (trySendWebRtc(org.json.JSONObject().put("type", "media_key").put("usage", usage16))) return
                PcWifiFileBridge.sendMediaKey(usage16)
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.sendMediaKey(usage16)
        }
    }

    fun typeText(text: String) {
        when (_mode.value) {
            Mode.BLUETOOTH -> BluetoothHidController.typeText(text)
            Mode.WIFI_FILE -> {
                if (trySendWebRtc(org.json.JSONObject().put("type", "text").put("text", text))) return
                PcWifiFileBridge.typeText(text)
            }
            Mode.WIFI_DONGLE -> PcWifiDongleController.typeText(text)
        }
    }
}
