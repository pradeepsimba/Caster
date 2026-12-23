package mano.algo.caster.remote

import android.graphics.Bitmap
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
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/**
 * Process-wide VNC (RFB 3.8) client session.
 * Streams framebuffer updates into a mutable ARGB_8888 [Bitmap] and sends keyboard/mouse/clipboard events.
 */
object VncSession {
    sealed class State {
        data object Idle : State()
        data class Connecting(val profile: ConnectionProfile) : State()
        data class Connected(
            val profile: ConnectionProfile,
            val desktopName: String,
            val width: Int,
            val height: Int,
        ) : State()
        data class Error(val profile: ConnectionProfile, val message: String) : State()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generation = AtomicInteger(0)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _frameTick = MutableStateFlow(0L)
    val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    private val _serverClipboard = MutableStateFlow("")
    val serverClipboard: StateFlow<String> = _serverClipboard.asStateFlow()

    @Volatile
    var bitmap: Bitmap? = null
        private set

    private var socket: Socket? = null
    private var out: BufferedOutputStream? = null
    private var job: Job? = null
    private val writeLock = Any()

    fun connect(profile: ConnectionProfile) {
        val mine = generation.incrementAndGet()
        closeResources()
        _state.value = State.Connecting(profile)
        ConnectionStore.appContext?.let { CrashLog.note(it, "VNC connecting to ${profile.host}:${profile.port}") }

        job = scope.launch {
            try {
                val sock = Socket()
                ConnectionStore.appContext?.let { LanNetwork.bind(sock) }
                sock.tcpNoDelay = true
                sock.soTimeout = 15_000
                sock.connect(InetSocketAddress(profile.host, profile.port), 8_000)
                if (mine != generation.get()) {
                    runCatching { sock.close() }
                    return@launch
                }
                sock.soTimeout = 0
                socket = sock

                val input = DataInputStream(BufferedInputStream(sock.getInputStream(), 65536))
                val output = BufferedOutputStream(sock.getOutputStream(), 16384)
                out = output

                // 1. Version handshake
                val serverVer = String(VncProtocol.readExact(input, 12), Charsets.US_ASCII)
                if (!serverVer.startsWith("RFB ")) {
                    throw IllegalStateException("Not a VNC server ($serverVer)")
                }
                output.write(VncProtocol.CLIENT_VERSION.toByteArray(Charsets.US_ASCII))
                output.flush()

                // 2. Security types
                val secCount = input.readUnsignedByte()
                if (secCount == 0) {
                    val reasonLen = input.readInt().coerceIn(0, 4096)
                    val reason = String(VncProtocol.readExact(input, reasonLen), Charsets.UTF_8)
                    throw IllegalStateException("VNC refused: $reason")
                }
                val secTypes = VncProtocol.readExact(input, secCount).map { it.toInt() and 0xFF }
                val chosenSec = when {
                    VncProtocol.SEC_NONE in secTypes -> VncProtocol.SEC_NONE
                    VncProtocol.SEC_VNC_AUTH in secTypes -> VncProtocol.SEC_VNC_AUTH
                    else -> throw IllegalStateException("Unsupported VNC security types: $secTypes")
                }
                output.write(chosenSec)
                output.flush()

                if (chosenSec == VncProtocol.SEC_VNC_AUTH) {
                    val challenge = VncProtocol.readExact(input, 16)
                    val response = VncProtocol.encryptVncChallenge(challenge, profile.password)
                    output.write(response)
                    output.flush()
                }

                // SecurityResult (RFB 3.8 always sends this for None & VncAuth)
                val secResult = input.readInt()
                if (secResult != 0) {
                    val reasonLen = runCatching { input.readInt().coerceIn(0, 4096) }.getOrDefault(0)
                    val reason = if (reasonLen > 0) {
                        String(VncProtocol.readExact(input, reasonLen), Charsets.UTF_8)
                    } else "Authentication failed"
                    throw IllegalStateException(reason)
                }

                // 3. ClientInit (shared = 1) & ServerInit
                output.write(1)
                output.flush()

                var width = input.readUnsignedShort().coerceIn(1, 4096)
                var height = input.readUnsignedShort().coerceIn(1, 4096)
                VncProtocol.readExact(input, 16) // server pixel format (we override below)
                val nameLen = input.readInt().coerceIn(0, 4096)
                val desktopName = String(VncProtocol.readExact(input, nameLen), Charsets.UTF_8)

                // 4. Configure 32bpp RGBX + Raw/CopyRect/DesktopSize
                synchronized(writeLock) {
                    output.write(VncProtocol.buildSetPixelFormat32bpp())
                    output.write(VncProtocol.buildSetEncodings())
                    output.write(VncProtocol.buildFramebufferUpdateRequest(false, 0, 0, width, height))
                    output.flush()
                }

                var bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap = bmp
                var rowInts = IntArray(width * height)
                var rawBuf = ByteArray(0)
                val zrleInflater = java.util.zip.Inflater()
                val zrleOut = ByteArray(64 * 1024)
                val zrleBaos = java.io.ByteArrayOutputStream(64 * 1024)
                val tilePixels = IntArray(64 * 64)
                try {

                ConnectionStore.markConnected(profile.id)
                _state.value = State.Connected(profile, desktopName.ifBlank { profile.displayTitle() }, width, height)
                ConnectionStore.appContext?.let { CrashLog.note(it, "VNC connected: $desktopName (${width}x$height)") }

                // 5. Read loop
                while (mine == generation.get()) {
                    val msgType = input.readUnsignedByte()
                    when (msgType) {
                        VncProtocol.MSG_FRAMEBUFFER_UPDATE -> {
                            input.readUnsignedByte() // padding
                            val rectCount = input.readUnsignedShort()
                            for (r in 0 until rectCount) {
                                val rx = input.readUnsignedShort()
                                val ry = input.readUnsignedShort()
                                val rw = input.readUnsignedShort()
                                val rh = input.readUnsignedShort()
                                val enc = input.readInt()
                                when (enc) {
                                    VncProtocol.ENC_RAW -> {
                                        val byteCount = rw * rh * 4
                                        if (rawBuf.size < byteCount) rawBuf = ByteArray(byteCount)
                                        input.readFully(rawBuf, 0, byteCount)
                                        if (rx + rw <= width && ry + rh <= height && rw > 0 && rh > 0) {
                                            val intBuf = ByteBuffer.wrap(rawBuf, 0, byteCount).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
                                            val needed = rw * rh
                                            if (rowInts.size < needed) rowInts = IntArray(needed)
                                            intBuf.get(rowInts, 0, needed)
                                            for (i in 0 until needed) {
                                                rowInts[i] = rowInts[i] or (0xFF shl 24)
                                            }
                                            bmp.setPixels(rowInts, 0, rw, rx, ry, rw, rh)
                                        }
                                    }
                                    VncProtocol.ENC_COPY_RECT -> {
                                        val sx = input.readUnsignedShort()
                                        val sy = input.readUnsignedShort()
                                        if (sx + rw <= width && sy + rh <= height && rx + rw <= width && ry + rh <= height && rw > 0 && rh > 0) {
                                            val needed = rw * rh
                                            if (rowInts.size < needed) rowInts = IntArray(needed)
                                            bmp.getPixels(rowInts, 0, rw, sx, sy, rw, rh)
                                            bmp.setPixels(rowInts, 0, rw, rx, ry, rw, rh)
                                        }
                                    }
                                    VncProtocol.ENC_ZRLE -> {
                                        val zLen = input.readInt().coerceIn(0, 64 * 1024 * 1024)
                                        if (rawBuf.size < zLen) rawBuf = ByteArray(zLen)
                                        input.readFully(rawBuf, 0, zLen)
                                        zrleInflater.setInput(rawBuf, 0, zLen)
                                        zrleBaos.reset()
                                        while (!zrleInflater.finished()) {
                                            val n = zrleInflater.inflate(zrleOut)
                                            if (n > 0) zrleBaos.write(zrleOut, 0, n)
                                            else if (zrleInflater.needsInput() || zrleInflater.needsDictionary()) break
                                        }
                                        val inflated = zrleBaos.toByteArray()
                                        var pos = 0
                                        var ty = ry
                                        while (ty < ry + rh) {
                                            val th = minOf(64, ry + rh - ty)
                                            var tx = rx
                                            while (tx < rx + rw) {
                                                val tw = minOf(64, rx + rw - tx)
                                                pos = VncProtocol.decodeZrleTile(inflated, pos, tw, th, tilePixels)
                                                if (tx + tw <= width && ty + th <= height && tw > 0 && th > 0) {
                                                    bmp.setPixels(tilePixels, 0, tw, tx, ty, tw, th)
                                                }
                                                tx += 64
                                            }
                                            ty += 64
                                        }
                                    }
                                    VncProtocol.ENC_DESKTOP_SIZE -> {
                                        if (rw in 1..4096 && rh in 1..4096) {
                                            width = rw
                                            height = rh
                                            bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                            bitmap = bmp
                                            rowInts = IntArray(width * height)
                                            _state.value = State.Connected(profile, desktopName.ifBlank { profile.displayTitle() }, width, height)
                                        }
                                    }
                                    else -> throw IllegalStateException("Unsupported VNC encoding $enc")
                                }
                            }
                            _frameTick.value = _frameTick.value + 1
                            sendPacket(VncProtocol.buildFramebufferUpdateRequest(true, 0, 0, width, height))
                        }
                        VncProtocol.MSG_SET_COLOUR_MAP -> {
                            input.readUnsignedByte()
                            input.readUnsignedShort()
                            val numColors = input.readUnsignedShort()
                            VncProtocol.readExact(input, numColors * 6)
                        }
                        VncProtocol.MSG_BELL -> Unit
                        VncProtocol.MSG_SERVER_CUT_TEXT -> {
                            VncProtocol.readExact(input, 3)
                            val len = input.readInt().coerceIn(0, 65536)
                            val text = String(VncProtocol.readExact(input, len), Charsets.ISO_8859_1)
                            _serverClipboard.value = text
                        }
                        else -> throw IllegalStateException("Unknown VNC server message $msgType")
                    }
                }
                } finally {
                    zrleInflater.end()
                }
            } catch (e: Exception) {
                if (mine == generation.get()) {
                    val rawMsg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val msg = if (e is java.net.ConnectException) {
                        "Connection refused on ${profile.host}:${profile.port} — ensure a VNC server is running (or try RDP on port 3389)."
                    } else rawMsg
                    ConnectionStore.appContext?.let { CrashLog.note(it, "VNC error: $msg") }
                    _state.value = State.Error(profile, msg)
                }
            }
        }
    }

    fun sendPointer(buttonMask: Int, x: Int, y: Int) {
        sendPacket(VncProtocol.buildPointerEvent(buttonMask, x, y))
    }

    fun sendKey(keysym: Int, down: Boolean) {
        sendPacket(VncProtocol.buildKeyEvent(down, keysym))
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        val out = java.io.ByteArrayOutputStream(text.length * 16)
        for (c in text) {
            val ks = VncProtocol.charToKeysym(c)
            out.write(VncProtocol.buildKeyEvent(true, ks))
            out.write(VncProtocol.buildKeyEvent(false, ks))
        }
        sendPacket(out.toByteArray())
    }

    fun sendClipboard(text: String) {
        sendPacket(VncProtocol.buildClientCutText(text))
    }

    fun requestFullRefresh() {
        val st = _state.value as? State.Connected ?: return
        sendPacket(VncProtocol.buildFramebufferUpdateRequest(false, 0, 0, st.width, st.height))
    }

    private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)

    private fun sendPacket(bytes: ByteArray) {
        val output = out ?: return
        scope.launch(writeDispatcher) {
            runCatching {
                synchronized(writeLock) {
                    output.write(bytes)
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
        job?.cancel()
        job = null
        runCatching { out?.close() }
        runCatching { socket?.close() }
        out = null
        socket = null
        bitmap = null
    }
}
