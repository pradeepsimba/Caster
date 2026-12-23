package mano.algo.caster.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mano.algo.caster.CrashLog
import mano.algo.caster.tv.LanNetwork
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pure-Kotlin Telnet / Raw TCP terminal session with RFC 854 IAC negotiation and NAWS (window size).
 */
object TelnetSession {
    sealed class State {
        data object Idle : State()
        data class Connecting(val profile: ConnectionProfile) : State()
        data class Connected(val profile: ConnectionProfile) : State()
        data class Error(val profile: ConnectionProfile, val message: String) : State()
    }

    private const val IAC = 255
    private const val DONT = 254
    private const val DO = 253
    private const val WONT = 252
    private const val WILL = 251
    private const val SB = 250
    private const val SE = 240
    private const val OPT_ECHO = 1
    private const val OPT_SGA = 3
    private const val OPT_NAWS = 31

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One thread of work, so typed characters reach the server in the order they were typed. */
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val generation = AtomicInteger(0)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val buffer = TerminalBuffer(cols = 80, rows = 28)
    private val _terminal = MutableStateFlow(buffer.snapshot())
    val terminal: StateFlow<TerminalBuffer.Snapshot> = _terminal.asStateFlow()

    private var socket: Socket? = null
    private var out: OutputStream? = null
    private var readJob: Job? = null
    private val writeLock = Any()

    fun connect(profile: ConnectionProfile, cols: Int = 80, rows: Int = 24) {
        val mine = generation.incrementAndGet()
        closeResources()
        buffer.resize(cols, rows)
        buffer.clearAll()
        _terminal.value = buffer.snapshot()
        _state.value = State.Connecting(profile)
        ConnectionStore.appContext?.let { CrashLog.note(it, "Telnet connecting to ${profile.host}:${profile.port}") }

        readJob = scope.launch {
            try {
                val sock = Socket()
                ConnectionStore.appContext?.let { LanNetwork.bind(sock) }
                sock.tcpNoDelay = true
                sock.connect(InetSocketAddress(profile.host, profile.port), 8_000)
                if (mine != generation.get()) {
                    runCatching { sock.close() }
                    return@launch
                }
                socket = sock
                val input: InputStream = sock.getInputStream()
                val output: OutputStream = sock.getOutputStream()
                out = output

                ConnectionStore.markConnected(profile.id)
                _state.value = State.Connected(profile)

                val chunk = ByteArray(4096)
                val clean = ByteArray(4096)
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
                var heldCommand = ByteArray(0) // an IAC sequence cut off by the end of a packet
                var heldText = ByteArray(0)    // the first bytes of a character cut off the same way
                while (mine == generation.get()) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    val raw = heldCommand + chunk.copyOf(read)
                    heldCommand = ByteArray(0)
                    val n = raw.size
                    val clean = ByteArray(n)
                    var cleanLen = 0
                    var i = 0
                    while (i < n) {
                        val b = raw[i].toInt() and 0xFF
                        if (b == IAC) {
                            val whole = when {
                                i + 1 >= n -> false
                                (raw[i + 1].toInt() and 0xFF) in WILL..DONT -> i + 2 < n
                                (raw[i + 1].toInt() and 0xFF) == SB -> (i + 2 until n - 1).any {
                                    (raw[it].toInt() and 0xFF) == IAC && (raw[it + 1].toInt() and 0xFF) == SE
                                }
                                else -> true
                            }
                            if (!whole && n - i < 512) {
                                heldCommand = raw.copyOfRange(i, n)
                                break
                            }
                        }
                        if (b == IAC && i + 1 < n) {
                            val cmd = raw[i + 1].toInt() and 0xFF
                            when {
                                cmd == IAC -> {
                                    clean[cleanLen++] = IAC.toByte()
                                    i += 2
                                }
                                cmd in WILL..DONT && i + 2 < n -> {
                                    val opt = raw[i + 2].toInt() and 0xFF
                                    handleIac(cmd, opt, output, buffer.cols, buffer.rows)
                                    i += 3
                                }
                                cmd == SB -> {
                                    var j = i + 2
                                    while (j + 1 < n && !((raw[j].toInt() and 0xFF) == IAC && (raw[j + 1].toInt() and 0xFF) == SE)) {
                                        j++
                                    }
                                    i = if (j + 1 < n) j + 2 else n
                                }
                                else -> i += 2
                            }
                        } else {
                            clean[cleanLen++] = raw[i]
                            i++
                        }
                    }
                    if (cleanLen > 0) {
                        val bytes = java.nio.ByteBuffer.wrap(heldText + clean.copyOf(cleanLen))
                        val chars = java.nio.CharBuffer.allocate(bytes.remaining())
                        decoder.decode(bytes, chars, false)
                        heldText = ByteArray(bytes.remaining()).also { bytes.get(it) }
                        chars.flip()
                        buffer.append(chars.toString())
                        _terminal.value = buffer.snapshot()
                    }
                }
                if (mine == generation.get()) _state.value = State.Idle
            } catch (e: Exception) {
                if (mine == generation.get()) {
                    _state.value = State.Error(profile, e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    private fun handleIac(cmd: Int, opt: Int, output: OutputStream, cols: Int, rows: Int) {
        synchronized(writeLock) {
            when (cmd) {
                DO -> when (opt) {
                    OPT_NAWS -> {
                        output.write(byteArrayOf(IAC.toByte(), WILL.toByte(), OPT_NAWS.toByte()))
                        sendNaws(output, cols, rows)
                    }
                    OPT_SGA -> output.write(byteArrayOf(IAC.toByte(), WILL.toByte(), opt.toByte()))
                    else -> output.write(byteArrayOf(IAC.toByte(), WONT.toByte(), opt.toByte()))
                }
                WILL -> when (opt) {
                    OPT_ECHO, OPT_SGA -> output.write(byteArrayOf(IAC.toByte(), DO.toByte(), opt.toByte()))
                    else -> output.write(byteArrayOf(IAC.toByte(), DONT.toByte(), opt.toByte()))
                }
            }
            output.flush()
        }
    }

    private fun sendNaws(output: OutputStream, cols: Int, rows: Int) {
        output.write(
            byteArrayOf(
                IAC.toByte(), SB.toByte(), OPT_NAWS.toByte(),
                ((cols shr 8) and 0xFF).toByte(), (cols and 0xFF).toByte(),
                ((rows shr 8) and 0xFF).toByte(), (rows and 0xFF).toByte(),
                IAC.toByte(), SE.toByte(),
            ),
        )
    }

    fun send(text: String) {
        val output = out ?: return
        writer.launch {
            runCatching {
                synchronized(writeLock) {
                    output.write(text.toByteArray(Charsets.UTF_8))
                    output.flush()
                }
            }
        }
    }

    fun resize(cols: Int, rows: Int) {
        buffer.resize(cols, rows)
        val output = out ?: return
        scope.launch {
            runCatching {
                synchronized(writeLock) {
                    sendNaws(output, cols, rows)
                    output.flush()
                }
            }
        }
    }

    fun disconnect() {
        generation.incrementAndGet()
        closeResources()
        _state.value = State.Idle
    }

    private fun closeResources() {
        readJob?.cancel()
        readJob = null
        runCatching { out?.close() }
        runCatching { socket?.close() }
        out = null
        socket = null
    }
}
