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
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors

/**
 * Wi-Fi bridge for controlling a PC running the standalone Caster PC Remote desktop application.
 * The PC app authenticates via pairing approval or 6-digit access code, then long-polls
 * `/api/pc-remote/events` on [mano.algo.caster.server.LocalMediaServer] for mouse, keyboard,
 * and media events.
 */
object PcWifiFileBridge {
    data class RunningPc(
        val id: String,
        val name: String,
        val ip: String,
        val lastSeenMs: Long,
        val os: String = "",
    )

    data class PairRequest(
        val id: String,
        val name: String,
        val ip: String,
        val requestedAt: Long,
        val code: String = "",
    )

    enum class PairOutcome { PENDING, APPROVED, DENIED }

    sealed class State {
        data class WaitingForPc(
            val runningDevices: List<RunningPc> = emptyList(),
        ) : State() {
            val receiverRunning: Boolean get() = runningDevices.isNotEmpty()
        }

        data class Connected(
            val pcName: String,
            val lastSeenMs: Long,
            val activeId: String = "",
            val activeIp: String = "",
            val runningDevices: List<RunningPc> = emptyList(),
            val os: String = "",
        ) : State()
    }

    private const val STALE_MS = 10_000L
    private const val PAIR_EXPIRY_MS = 90_000L
    private const val MAX_QUEUED = 64
    private const val PREFS_NAME = "pc_remote_prefs"
    private const val KEY_AUTH = "pc_remote_key"

    private val queue = ConcurrentLinkedQueue<String>()
    private val waiter = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeDevices = ConcurrentHashMap<String, RunningPc>()
    private val pairOutcomes = ConcurrentHashMap<String, PairOutcome>()

    private val _state = MutableStateFlow<State>(State.WaitingForPc())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _pendingPair = MutableStateFlow<PairRequest?>(null)
    val pendingPair: StateFlow<PairRequest?> = _pendingPair.asStateFlow()

    @Volatile
    private var cachedAuthKey: String? = null

    @Volatile
    private var cachedPairCode: String? = null

    @Volatile
    private var selectedId: String? = null

    /** Whether the active PC receives our UDP input packets (see [UdpPathState]). */
    private val udpPath = UdpPathState()

    /** True if mouse input may go out over UDP; false while the active PC says its UDP port is not reachable. */
    fun udpUsable(): Boolean = udpPath.usable()

    /** Records the PC's `udp=` poll parameter (ignored unless it comes from the active PC). */
    fun noteUdpReport(pcId: String, param: String?) {
        if (pcId != selectedId) return
        udpPath.report(UdpPathState.parse(param))
    }

    /** True when the caller should send one harmless signed UDP packet now (the PC says UDP is not arriving). */
    fun shouldProbeUdp(): Boolean = PcUdpInputClient.isConfigured() && udpPath.shouldProbe()

    private val _gamepadCapable = MutableStateFlow(false)

    /** True while the active PC app says it understands the game controller (`gp=1` in its poll). */
    val gamepadCapable: StateFlow<Boolean> = _gamepadCapable.asStateFlow()

    /** Records the PC's `gp=` poll parameter (ignored unless it comes from the active PC). */
    fun noteGamepadSupport(pcId: String, param: String?) {
        if (pcId != selectedId) return
        _gamepadCapable.value = param == "1"
    }

    /** Tells the PC which game layout is open (`gpl:name`), so it can use that game's own keys; only the latest matters. */
    fun sendGamepadProfile(command: String) {
        queue.removeIf { it.startsWith("gpl:") }
        enqueue(command)
    }

    /** Sends one game controller state; a queued older state is dropped, as only the latest one matters. */
    fun sendGamepad(command: String) {
        queue.removeIf { it.startsWith("gp:") }
        enqueue(command)
    }

    @Volatile
    private var paused = false

    @Volatile
    private var lastPublishedMs = 0L

    init {
        scope.launch {
            while (true) {
                delay(if (activeDevices.isEmpty() && _pendingPair.value == null) 5_000L else 1_000L)
                pruneAndPublish()
            }
        }
    }

    @Synchronized
    fun authKey(context: Context): String {
        cachedAuthKey?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_AUTH, null)?.takeIf { it.isNotBlank() }
        if (existing != null) {
            cachedAuthKey = existing
            return existing
        }
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val generated = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_AUTH, generated).apply()
        cachedAuthKey = generated
        return generated
    }

    fun isValidKey(context: Context, key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        return key == authKey(context)
    }

    /** Marks a PC receiver as alive (called by `/api/pc-remote/events`). */
    fun markAlive(pcId: String, pcName: String?, ip: String?, os: String = "") {
        val now = System.currentTimeMillis()
        val cleanName = pcName?.takeIf { it.isNotBlank() } ?: "PC Receiver"
        val cleanIp = ip?.takeIf { it.isNotBlank() } ?: ""
        val cleanOs = os.trim().lowercase()
        activeDevices[pcId] = RunningPc(id = pcId, name = cleanName, ip = cleanIp, lastSeenMs = now, os = cleanOs)
        if (!paused) {
            val curId = selectedId
            val curDev = curId?.let { activeDevices[it] }
            if (curDev == null || now - curDev.lastSeenMs > STALE_MS) {
                if (selectedId != pcId) {
                    udpPath.reset()
                    _gamepadCapable.value = false
                }
                selectedId = pcId
            }
        }
        pruneAndPublish(now)
    }

    fun markStopped(pcId: String? = null) {
        if (pcId == null || pcId == selectedId) PcTools.clearLists()
        if (pcId == null) {
            activeDevices.clear()
            selectedId = null
            queue.clear()
            udpPath.reset()
            _gamepadCapable.value = false
        } else {
            activeDevices.remove(pcId)
            if (selectedId == pcId) {
                selectedId = null
                queue.clear()
                udpPath.reset()
                _gamepadCapable.value = false
            }
        }
        synchronized(waiter) { (waiter as Object).notifyAll() }
        pruneAndPublish()
    }

    fun resume() {
        paused = false
    }

    /** True after "Disconnect" on the phone, until the phone (or the PC's Connect button) reconnects. */
    fun isPaused(): Boolean = paused

    fun selectDevice(pcId: String): Boolean {
        val now = System.currentTimeMillis()
        val dev = activeDevices[pcId] ?: return false
        if (now - dev.lastSeenMs > STALE_MS) {
            activeDevices.remove(pcId)
            pruneAndPublish(now)
            return false
        }
        paused = false
        if (selectedId != pcId) PcTools.clearLists()
        selectedId = pcId
        queue.clear()
        synchronized(waiter) { (waiter as Object).notifyAll() }
        pruneAndPublish(now)
        return true
    }

    fun tryReconnect(): Boolean {
        paused = false
        val now = System.currentTimeMillis()
        val alive = aliveList(now)
        if (alive.isEmpty()) {
            pruneAndPublish(now)
            return false
        }
        val cur = selectedId?.let { id -> alive.firstOrNull { it.id == id } }
        selectedId = (cur ?: alive.first()).id
        synchronized(waiter) { (waiter as Object).notifyAll() }
        pruneAndPublish(now)
        return true
    }

    fun disconnect() {
        paused = true
        queue.clear()
        synchronized(waiter) { (waiter as Object).notifyAll() }
        pruneAndPublish()
    }

    private fun aliveList(now: Long = System.currentTimeMillis()): List<RunningPc> {
        activeDevices.entries.removeIf { now - it.value.lastSeenMs > STALE_MS }
        return activeDevices.values
            .sortedWith(compareBy<RunningPc> { it.name.lowercase() }.thenBy { it.ip })
    }

    private fun pruneAndPublish(now: Long = System.currentTimeMillis()) {
        val running = aliveList(now)
        val sel = selectedId?.let { id -> running.firstOrNull { it.id == id } }
        val next: State = if (!paused && sel != null) {
            State.Connected(
                pcName = sel.name,
                lastSeenMs = sel.lastSeenMs,
                activeId = sel.id,
                activeIp = sel.ip,
                runningDevices = running,
                os = sel.os,
            )
        } else {
            State.WaitingForPc(runningDevices = running)
        }
        if (next is State.Connected && next.activeIp.isNotBlank()) {
            PcUdpInputClient.configure(next.activeIp, authKey = cachedAuthKey)
        } else {
            PcUdpInputClient.configure(null)
            PcUdpInputClient.close()
        }
        val prev = _state.value
        val structuralChanged = when {
            prev is State.Connected && next is State.Connected ->
                prev.pcName != next.pcName ||
                    prev.activeId != next.activeId ||
                    prev.activeIp != next.activeIp ||
                    prev.os != next.os ||
                    prev.runningDevices.size != next.runningDevices.size ||
                    prev.runningDevices.zip(next.runningDevices).any { (a, b) ->
                        a.id != b.id || a.name != b.name || a.ip != b.ip || a.os != b.os
                    }
            prev is State.WaitingForPc && next is State.WaitingForPc ->
                prev.runningDevices.size != next.runningDevices.size ||
                    prev.runningDevices.zip(next.runningDevices).any { (a, b) ->
                        a.id != b.id || a.name != b.name || a.ip != b.ip || a.os != b.os
                    }
            else -> true
        }
        if (structuralChanged || now - lastPublishedMs >= 2_500L) {
            lastPublishedMs = now
            _state.value = next
        }
    }

    /** Returns a stable 6-digit pairing code for manual PC app authentication. */
    @Synchronized
    fun pairCode(context: Context): String {
        cachedPairCode?.let { return it }
        val key = authKey(context)
        val digits = key.take(8).toLongOrNull(16) ?: 482910L
        val code = "%06d".format((digits % 1_000_000L).toInt())
        cachedPairCode = code
        return code
    }

    private var wrongCodes = 0
    private var codeBlockedUntilMs = 0L

    /** Five wrong codes block further tries for a minute, so the 6 digits cannot be guessed by brute force. */
    @Synchronized
    fun verifyPairCode(context: Context, code: String?): Boolean {
        val now = System.currentTimeMillis()
        if (now < codeBlockedUntilMs) return false
        val clean = code?.trim().orEmpty()
        if (clean.length != 6) return false
        if (clean == pairCode(context)) {
            wrongCodes = 0
            return true
        }
        if (++wrongCodes >= 5) {
            wrongCodes = 0
            codeBlockedUntilMs = now + 60_000L
        }
        return false
    }

    fun requestPair(id: String, name: String, ip: String, code: String = "") {
        val cleanId = id.trim().ifEmpty { "$ip|$name" }
        val cleanName = name.trim().ifEmpty { "PC App" }
        val cleanCode = code.trim()
        pairOutcomes[cleanId] = PairOutcome.PENDING
        _pendingPair.value = PairRequest(
            id = cleanId,
            name = cleanName,
            ip = ip,
            requestedAt = System.currentTimeMillis(),
            code = cleanCode,
        )
    }

    fun approveWithCode(enteredCode: String): Boolean {
        val clean = enteredCode.trim().replace(" ", "")
        if (clean.length != 6) return false
        val req = _pendingPair.value ?: return false
        if (req.code.isNotEmpty() && req.code != clean) return false
        pairOutcomes[req.id] = PairOutcome.APPROVED
        _pendingPair.value = null
        return true
    }

    fun approvePair() {
        val req = _pendingPair.value ?: return
        pairOutcomes[req.id] = PairOutcome.APPROVED
        _pendingPair.value = null
    }

    fun denyPair() {
        val req = _pendingPair.value ?: return
        pairOutcomes[req.id] = PairOutcome.DENIED
        _pendingPair.value = null
    }

    fun pairStatus(id: String): PairOutcome {
        val req = _pendingPair.value
        if (req != null && System.currentTimeMillis() - req.requestedAt > PAIR_EXPIRY_MS) {
            pairOutcomes[req.id] = PairOutcome.DENIED
            _pendingPair.value = null
        }
        return pairOutcomes[id] ?: PairOutcome.PENDING
    }

    fun sendMouseMove(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        enqueue("m:$dx,$dy")
    }

    fun sendMouseClick(buttonMask: Int) {
        enqueue("c:$buttonMask")
    }

    fun sendMouseDown(buttonMask: Int) {
        enqueue("md:$buttonMask")
    }

    fun sendMouseUp(buttonMask: Int) {
        enqueue("mu:$buttonMask")
    }

    fun sendSystemAction(action: String) {
        enqueue("sys:$action")
    }

    /** `tools:now`: the task manager or app list was just opened, so the PC app should send its data at once. */
    fun sendToolsNow() {
        enqueue("tools:now")
    }

    /** `url:<link>`: the PC app opens it in its browser (it only accepts http/https). */
    fun sendOpenUrl(url: String) {
        enqueue("url:${oneLine(url)}")
    }

    /** `app:<name>`: starts an application by the name the PC listed for it. */
    fun sendLaunchApp(name: String) {
        enqueue("app:${oneLine(name)}")
    }

    /** `kill:<pid>`: force-closes a process of the PC's task manager list. */
    fun sendKillProcess(pid: Long) {
        enqueue("kill:$pid")
    }

    /** `run:<id>:<command line>`: the PC runs it once and posts the output back under [id] (if the PC allows it). */
    fun sendRunCommand(id: String, command: String) {
        enqueue("run:$id:${oneLine(command)}")
    }

    private fun oneLine(text: String): String = text.replace("\r", " ").replace("\n", " ")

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

    private val signalQueue = java.util.concurrent.ConcurrentLinkedQueue<String>()

    /** Queues a JSON WebRTC signaling payload (e.g. `webrtc_offer`) for the selected PC WebSocket. */
    fun queueSignal(jsonPayload: String) {
        if (signalQueue.size >= 16) signalQueue.poll()
        signalQueue.add(jsonPayload)
        synchronized(waiter) { (waiter as Object).notifyAll() }
    }

    fun drainSignals(): List<String> {
        val out = mutableListOf<String>()
        while (true) {
            val s = signalQueue.poll() ?: break
            out.add(s)
        }
        return out
    }

    private fun enqueue(cmd: String) {
        if (queue.size >= MAX_QUEUED) {
            queue.poll()
        }
        queue.add(cmd)
        synchronized(waiter) { (waiter as Object).notifyAll() }
    }

    fun drainOrWait(pcId: String, waitMs: Long): List<String> {
        fun isActiveSelected(): Boolean = !paused && selectedId == pcId
        if (isActiveSelected()) {
            drain().takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (waitMs <= 0L) return emptyList()
        val deadline = System.currentTimeMillis() + waitMs
        val wasPaused = paused
        synchronized(waiter) {
            // A disconnect or reconnect ends the wait at once, so the PC hears about it without delay.
            while (paused == wasPaused) {
                if (isActiveSelected()) {
                    drain().takeIf { it.isNotEmpty() }?.let { return it }
                }
                val rem = deadline - System.currentTimeMillis()
                if (rem <= 0L) break
                try {
                    (waiter as Object).wait(rem)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        return if (isActiveSelected()) drain() else emptyList()
    }

    private fun drain(): List<String> {
        val raw = generateSequence { queue.poll() }.toList()
        if (raw.size <= 1) return raw
        val merged = ArrayList<String>(raw.size)
        var accDx = 0
        var accDy = 0
        fun flushMove() {
            if (accDx != 0 || accDy != 0) {
                merged.add("m:$accDx,$accDy")
                accDx = 0
                accDy = 0
            }
        }
        for (cmd in raw) {
            if (cmd.startsWith("m:")) {
                val comma = cmd.indexOf(',', 2)
                if (comma > 2) {
                    val dx = cmd.substring(2, comma).toIntOrNull()
                    val dy = cmd.substring(comma + 1).toIntOrNull()
                    if (dx != null && dy != null) {
                        accDx += dx
                        accDy += dy
                        continue
                    }
                }
            }
            flushMove()
            merged.add(cmd)
        }
        flushMove()
        return merged
    }
}

/**
 * Wi-Fi UDP HID bridge for a tiny USB dongle (ESP32-S3 / Raspberry Pi Pico W) plugged into any PC.
 * Sends raw HID report frames `[reportId, ...payload]` over UDP port 4210 so the dongle forwards
 * them directly over USB HID with zero PC software or configuration.
 */
object PcWifiDongleController {
    data class DongleDevice(
        val host: String,
        val port: Int = DEFAULT_PORT,
        val name: String = host,
        val online: Boolean = false,
    ) {
        val address: String get() = if (port == DEFAULT_PORT) host else "$host:$port"
    }

    const val DEFAULT_PORT = 4210
    private const val PREFS_NAME = "pc_dongle_prefs"
    private const val KEY_HOST = "dongle_host"
    private const val KEY_SAVED_LIST = "dongle_saved_list"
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

    private val _devices = MutableStateFlow<List<DongleDevice>>(emptyList())
    val devices: StateFlow<List<DongleDevice>> = _devices.asStateFlow()

    @Volatile
    private var targetHost: String? = null

    @Volatile
    private var targetPort: Int = DEFAULT_PORT

    @Volatile
    private var resolvedAddr: InetAddress? = null

    @Volatile
    private var socket: DatagramSocket? = null

    fun init(context: Context) {
        loadSaved(context)
        if (_state.value is State.Connected) return
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HOST, null)
            ?.trim()
            .orEmpty()
        if (saved.isNotEmpty()) {
            connect(context, saved)
        }
    }

    private fun loadSaved(context: Context): List<DongleDevice> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SAVED_LIST, null).orEmpty()
        val parsed = raw.split(";").mapNotNull { entry ->
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val parts = trimmed.split("|")
            val addrParts = parts[0].split(":")
            val host = addrParts[0].trim()
            if (host.isEmpty()) return@mapNotNull null
            val port = addrParts.getOrNull(1)?.toIntOrNull() ?: DEFAULT_PORT
            val name = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: host
            DongleDevice(host = host, port = port, name = name, online = false)
        }
        if (_devices.value.isEmpty() && parsed.isNotEmpty()) {
            _devices.value = parsed
        }
        return parsed
    }

    private fun saveDevice(context: Context, dev: DongleDevice) {
        val merged = (_devices.value.filterNot { it.host == dev.host && it.port == dev.port } + dev)
            .sortedBy { it.name.lowercase() }
        _devices.value = merged
        val encoded = merged.joinToString(";") { "${it.address}|${it.name.replace(";", "").replace("|", "")}" }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HOST, dev.address)
            .putString(KEY_SAVED_LIST, encoded)
            .apply()
    }

    fun connect(context: Context, hostInput: String, name: String? = null) {
        val trimmed = hostInput.trim()
        if (trimmed.isEmpty()) return
        val parts = trimmed.split(":")
        val host = parts[0].trim()
        val port = parts.getOrNull(1)?.toIntOrNull() ?: DEFAULT_PORT
        val existingName = _devices.value.firstOrNull { it.host == host && it.port == port }?.name
        val label = name?.takeIf { it.isNotBlank() } ?: existingName ?: host
        scope.launch {
            runCatching {
                val addr = InetAddress.getByName(host)
                resolvedAddr = addr
                targetHost = host
                targetPort = port
                if (socket == null || socket?.isClosed == true) {
                    socket = DatagramSocket()
                }
                saveDevice(context, DongleDevice(host = host, port = port, name = label, online = true))
                _state.value = State.Connected(host, port)
            }.onFailure {
                _state.value = State.Error(it.message ?: "Invalid dongle address")
            }
        }
    }

    fun disconnect() {
        targetHost = null
        resolvedAddr = null
        runCatching { socket?.close() }
        socket = null
        _state.value = State.Unconfigured
    }

    fun discover(context: Context) {
        _state.value = State.Searching
        scope.launch {
            val found = linkedMapOf<String, DongleDevice>()
            runCatching {
                mano.algo.caster.tv.LanNetwork.refresh(context)
                DatagramSocket().use { sock ->
                    mano.algo.caster.tv.LanNetwork.bind(sock)
                    sock.broadcast = true
                    val req = DISCOVER_REQ.toByteArray(Charsets.UTF_8)
                    val bcast = InetAddress.getByName("255.255.255.255")
                    sock.send(DatagramPacket(req, req.size, bcast, DEFAULT_PORT))
                    val deadline = System.currentTimeMillis() + 1_500L
                    val buf = ByteArray(128)
                    while (true) {
                        val rem = (deadline - System.currentTimeMillis()).toInt()
                        if (rem <= 0) break
                        sock.soTimeout = rem
                        val resp = DatagramPacket(buf, buf.size)
                        try {
                            sock.receive(resp)
                        } catch (_: java.net.SocketTimeoutException) {
                            break
                        }
                        val msg = String(resp.data, 0, resp.length, Charsets.UTF_8).trim()
                        if (msg.startsWith(DISCOVER_ACK)) {
                            val host = resp.address.hostAddress ?: continue
                            val segs = msg.split(":")
                            val port = segs.getOrNull(1)?.toIntOrNull() ?: DEFAULT_PORT
                            val label = segs.getOrNull(2)?.takeIf { it.isNotBlank() } ?: host
                            val key = "$host:$port"
                            found[key] = DongleDevice(host = host, port = port, name = label, online = true)
                        }
                    }
                }
            }
            val saved = loadSaved(context)
            val merged = (found.values + saved.filter { s -> found["${s.host}:${s.port}"] == null })
                .sortedWith(compareByDescending<DongleDevice> { it.online }.thenBy { it.name.lowercase() })
            _devices.value = merged
            val firstOnline = found.values.firstOrNull()
            if (firstOnline != null) {
                connect(context, firstOnline.address, firstOnline.name)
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
