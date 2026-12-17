package mano.algo.caster.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mano.algo.caster.CrashLog
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Process-wide pure-Kotlin RDP session manager.
 * Handles X.224/TLS/CredSSP negotiation, MCS channel setup, Client Info/Capabilities,
 * zero-copy framebuffer updates, and serialized mouse/keyboard input PDUs.
 */
object RdpSession {
    sealed class State {
        data object Idle : State()
        data class Connecting(val profile: ConnectionProfile) : State()
        data class Connected(val profile: ConnectionProfile, val width: Int, val height: Int) : State()
        data class Failed(val profile: ConnectionProfile, val reason: String) : State()
    }

    data class FrameSnapshot(
        val width: Int = 1920,
        val height: Int = 1080,
        val pixels: IntArray = IntArray(1),
        val revision: Long = 0L,
        val dirtyLeft: Int = 0,
        val dirtyTop: Int = 0,
        val dirtyRight: Int = 1920,
        val dirtyBottom: Int = 1080,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _frame = MutableStateFlow(FrameSnapshot())
    val frame: StateFlow<FrameSnapshot> = _frame.asStateFlow()

    /** Increments when the host switches to an I-beam text cursor after a user tap. */
    private val _textInputPulse = MutableStateFlow(0L)
    val textInputPulse: StateFlow<Long> = _textInputPulse.asStateFlow()

    /** True once the initial desktop burst has painted the full screen. */
    private val _initialFrameReady = MutableStateFlow(false)
    val initialFrameReady: StateFlow<Boolean> = _initialFrameReady.asStateFlow()

    /** Latest clipboard text received from the RDP host via `cliprdr`. */
    private val _remoteClipboard = MutableStateFlow("")
    val remoteClipboard: StateFlow<String> = _remoteClipboard.asStateFlow()

    private var generation = 0L
    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var readerJob: Job? = null
    private var writerJob: Job? = null
    private var txQueue: Channel<ByteArray>? = null

    private var userId = 1002
    private var shareId = 0
    private var fbWidth = 1920
    private var fbHeight = 1080
    private var rdpsndChannelId = 1004
    private var drdynvcChannelId = 1005
    private var cliprdrChannelId = 1006
    @Volatile private var localClipboardText = ""
    private val audioPlayer = RdpAudioPlayer()
    private var fbPixels = IntArray(1920 * 1080)
    private var frameRev = 0L
    private val fpFragmentBuf = ByteArrayOutputStream()

    private val pointerCacheIsIBeam = HashMap<Int, Boolean>()
    @Volatile private var lastTapAtMs = 0L
    @Volatile private var lastFrameEmitMs = 0L
    private var pendingFrameJob: Job? = null
    @Volatile private var pendingSinceMs = 0L
    @Volatile private var lastTileAtMs = 0L
    @Volatile private var lastInputMs = 0L
    private val FRAME_QUIET_MS = 20L
    private val FRAME_MAX_WAIT_MS = 80L

    private var coveredRows = BooleanArray(0)
    private var coveredRowCount = 0
    private var initialReadyJob: Job? = null
    private val frameLock = Any()
    private var dirtyLeft = 0
    private var dirtyTop = 0
    private var dirtyRight = 0
    private var dirtyBottom = 0
    private var fullCopyPending = true
    @Volatile private var connectStartMs = 0L

    fun connect(profile: ConnectionProfile) {
        val mine = synchronized(this) {
            closeInternal()
            // A phone screen cannot show more than ~1366 px of desktop; a smaller desktop means far
            // fewer pixels per update, which is what makes open/close redraws fast.
            val reqW = profile.rdpWidth.coerceIn(640, 1920)
            val reqH = profile.rdpHeight.coerceIn(480, 1080)
            val scale = minOf(1f, 1366f / reqW)
            fbWidth = ((reqW * scale).toInt() and 3.inv()).coerceAtLeast(640)
            fbHeight = (reqH * scale).toInt().coerceAtLeast(480)
            fbPixels = IntArray(fbWidth * fbHeight) { 0xFF10141A.toInt() }
            frameRev = 0L
            coveredRows = BooleanArray((fbHeight + 15) / 16)
            coveredRowCount = 0
            synchronized(frameLock) {
                dirtyLeft = 0
                dirtyTop = 0
                dirtyRight = fbWidth
                dirtyBottom = fbHeight
                fullCopyPending = true
            }
            pointerCacheIsIBeam.clear()
            lastTapAtMs = 0L
            _initialFrameReady.value = false
            _frame.value = FrameSnapshot(fbWidth, fbHeight, fbPixels, 0L, 0, 0, fbWidth, fbHeight)
            ++generation
        }

        _state.value = State.Connecting(profile)
        connectStartMs = System.currentTimeMillis()
        ConnectionStore.appContext?.let { CrashLog.note(it, "RDP connecting to ${profile.host}:${profile.port}") }

        scope.launch {
            try {
                val rawSocket = Socket()
                mano.algo.caster.tv.LanNetwork.bind(rawSocket)
                rawSocket.tcpNoDelay = true
                rawSocket.receiveBufferSize = 262_144
                rawSocket.connect(InetSocketAddress(profile.host, profile.port), 6_000)
                rawSocket.soTimeout = 30_000

                var inStream: java.io.InputStream = java.io.BufferedInputStream(rawSocket.getInputStream(), 65_536)
                var outStream = rawSocket.getOutputStream()

                // 1. X.224 Connection Request
                outStream.write(RdpProtocol.buildX224ConnectionRequest(profile.username))
                outStream.flush()

                val (_, ccPayload) = RdpProtocol.readPacket(inStream)
                android.util.Log.d("CasterRdpPerf", "x224: ${System.currentTimeMillis() - connectStartMs}ms")
                val neg = RdpProtocol.parseX224ConnectionConfirm(ccPayload)
                if (neg.failureCode != null) {
                    val reason = when (neg.failureCode) {
                        RdpProtocol.FAILURE_HYBRID_REQUIRED ->
                            "Server requires NLA (CredSSP). Disable Network Level Authentication on the target Windows/xrdp host to connect."
                        RdpProtocol.FAILURE_SSL_REQUIRED -> "Server requires TLS security."
                        else -> "RDP negotiation failed (code 0x${neg.failureCode.toString(16)})"
                    }
                    error(reason)
                }

                // 2. TLS Upgrade + optional CredSSP (NLA) if negotiated
                var activeSocket: Socket = rawSocket
                if ((neg.selectedProtocol and (RdpProtocol.PROTOCOL_SSL or RdpProtocol.PROTOCOL_HYBRID)) != 0) {
                    val sslSocket = wrapTls(rawSocket, profile.host, profile.port)
                    sslSocket.startHandshake()
                    activeSocket = sslSocket
                    inStream = java.io.BufferedInputStream(sslSocket.inputStream, 65_536)
                    outStream = sslSocket.outputStream

                    if ((neg.selectedProtocol and RdpProtocol.PROTOCOL_HYBRID) != 0) {
                        val cert = sslSocket.session.peerCertificates.firstOrNull() as? X509Certificate
                            ?: error("CredSSP: server presented no X.509 certificate")
                        RdpCredSsp.authenticate(
                            input = inStream,
                            output = outStream,
                            serverCert = cert,
                            domain = profile.rdpDomain,
                            username = profile.username,
                            password = profile.password,
                        )
                        android.util.Log.d("CasterRdpPerf", "credssp: ${System.currentTimeMillis() - connectStartMs}ms")
                    }
                }

                // 3. MCS Connect-Initial / Response
                outStream.write(RdpProtocol.buildMcsConnectInitial(fbWidth, fbHeight, neg.selectedProtocol))
                outStream.flush()
                RdpProtocol.readPacket(inStream)

                // 4. Erect Domain + Attach User + Join Channels
                outStream.write(RdpProtocol.buildMcsErectDomain())
                outStream.write(RdpProtocol.buildMcsAttachUser())
                outStream.flush()

                val (_, aucPayload) = RdpProtocol.readPacket(inStream)
                val uid = RdpProtocol.parseMcsAttachUserConfirm(aucPayload)

                outStream.write(RdpProtocol.buildMcsChannelJoin(uid, uid))
                outStream.flush()
                RdpProtocol.readPacket(inStream)

                outStream.write(RdpProtocol.buildMcsChannelJoin(uid, RdpProtocol.MCS_GLOBAL_CHANNEL))
                outStream.flush()
                RdpProtocol.readPacket(inStream)

                // Join RDPSND (1004), DRDYNVC (1005), and CLIPRDR (1006) virtual channels if offered
                for (vcId in listOf(rdpsndChannelId, drdynvcChannelId, cliprdrChannelId)) {
                    outStream.write(RdpProtocol.buildMcsChannelJoin(uid, vcId))
                    outStream.flush()
                    runCatching { RdpProtocol.readPacket(inStream) }
                }

                // 5. Client Info PDU
                outStream.write(
                    RdpProtocol.buildClientInfoPdu(
                        userId = uid,
                        domain = profile.rdpDomain,
                        username = profile.username,
                        password = profile.password,
                    ),
                )
                outStream.flush()

                val queue = Channel<ByteArray>(Channel.UNLIMITED)
                synchronized(this@RdpSession) {
                    if (mine != generation) {
                        runCatching { activeSocket.close() }
                        return@launch
                    }
                    socket = activeSocket
                    input = inStream
                    output = outStream
                    userId = uid
                    txQueue = queue
                }

                activeSocket.soTimeout = 0
                val bufferedIn = inStream as? java.io.BufferedInputStream ?: java.io.BufferedInputStream(inStream, 65_536)
                val bufferedOut = java.io.BufferedOutputStream(outStream, 16_384)
                ConnectionStore.markConnected(profile.id)
                _state.value = State.Connected(profile, fbWidth, fbHeight)
                android.util.Log.d("CasterRdpPerf", "connectedState: ${System.currentTimeMillis() - connectStartMs}ms")
                ConnectionStore.appContext?.let { CrashLog.note(it, "RDP connected to ${profile.host}:${profile.port}") }
                initialReadyJob = scope.launch {
                    kotlinx.coroutines.delay(1_200L)
                    if (mine == generation && !_initialFrameReady.value) {
                        emitFrameNow()
                        _initialFrameReady.value = true
                    }
                }
                startWriter(mine, bufferedOut, queue)
                startReader(mine, bufferedIn, queue, profile)
            } catch (e: Throwable) {
                if (mine != generation) return@launch
                val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                ConnectionStore.appContext?.let { CrashLog.note(it, "RDP failed: $msg") }
                synchronized(this@RdpSession) { closeInternal() }
                _state.value = State.Failed(profile, msg)
            }
        }
    }

    private fun startWriter(mine: Long, outStream: OutputStream, queue: Channel<ByteArray>) {
        writerJob?.cancel()
        writerJob = scope.launch {
            try {
                for (pkt in queue) {
                    if (mine != generation) break
                    outStream.write(pkt)
                    // Batch any immediately queued packets before flushing for lower latency.
                    while (true) {
                        val next = queue.tryReceive().getOrNull() ?: break
                        outStream.write(next)
                    }
                    outStream.flush()
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun startReader(
        mine: Long,
        inStream: InputStream,
        queue: Channel<ByteArray>,
        profile: ConnectionProfile,
    ) {
        readerJob?.cancel()
        readerJob = scope.launch {
            try {
                while (mine == generation) {
                    val (isFastPath, payload) = RdpProtocol.readPacket(inStream)
                    if (isFastPath) {
                        handleFastPath(payload)
                    } else {
                        val chId = RdpChannels.extractMcsChannelId(payload)
                        val inner = RdpProtocol.unwrapMcsSendData(payload)
                        when (chId) {
                            rdpsndChannelId -> handleRdpsnd(inner, queue)
                            drdynvcChannelId -> handleDrdynvc(inner, queue)
                            cliprdrChannelId -> handleCliprdr(inner, queue)
                            else -> if (inner.size >= 6) handleSlowPath(inner, queue)
                        }
                    }
                }
            } catch (e: Throwable) {
                if (mine == generation && _state.value is State.Connected) {
                    _state.value = State.Failed(profile, e.message ?: "RDP connection closed")
                }
            }
        }
    }

    private fun handleRdpsnd(raw: ByteArray, queue: Channel<ByteArray>) {
        if (raw.size <= 8) return
        val body = raw.copyOfRange(8, raw.size)
        val msgType = body[0].toInt() and 0xFF
        when (msgType) {
            RdpChannels.SNDC_FORMATS -> {
                queue.trySend(RdpChannels.wrapChannelPdu(userId, rdpsndChannelId, RdpChannels.buildRdpsndFormatsReply()))
            }
            RdpChannels.SNDC_WAVE -> {
                val wave = RdpChannels.parseRdpsndWave(body) ?: return
                audioPlayer.playPcm(wave.pcmData)
                queue.trySend(RdpChannels.wrapChannelPdu(userId, rdpsndChannelId, RdpChannels.buildRdpsndConfirm(wave.timestamp, wave.blockNo)))
            }
            RdpChannels.SNDC_TRAINING -> {
                queue.trySend(RdpChannels.wrapChannelPdu(userId, rdpsndChannelId, RdpChannels.buildRdpsndTrainingReply(body)))
            }
        }
    }

    private fun handleCliprdr(raw: ByteArray, queue: Channel<ByteArray>) {
        if (raw.size <= 8) return
        val body = raw.copyOfRange(8, raw.size)
        val hdr = RdpChannels.parseCliprdrHeader(body) ?: return
        when (hdr.first) {
            RdpChannels.CB_MONITOR_READY -> {
                queue.trySend(RdpChannels.wrapChannelPdu(userId, cliprdrChannelId, RdpChannels.buildCliprdrCaps()))
                queue.trySend(RdpChannels.wrapChannelPdu(userId, cliprdrChannelId, RdpChannels.buildCliprdrFormatList()))
            }
            RdpChannels.CB_FORMAT_LIST -> {
                queue.trySend(RdpChannels.wrapChannelPdu(userId, cliprdrChannelId, RdpChannels.buildCliprdrFormatListResponse(true)))
                queue.trySend(RdpChannels.wrapChannelPdu(userId, cliprdrChannelId, RdpChannels.buildCliprdrDataRequest(RdpChannels.CF_UNICODETEXT)))
            }
            RdpChannels.CB_FORMAT_DATA_REQUEST -> {
                queue.trySend(RdpChannels.wrapChannelPdu(userId, cliprdrChannelId, RdpChannels.buildCliprdrTextDataResponse(localClipboardText)))
            }
            RdpChannels.CB_FORMAT_DATA_RESPONSE -> {
                val text = RdpChannels.parseCliprdrUnicodeText(body)
                if (!text.isNullOrEmpty()) {
                    _remoteClipboard.value = text
                }
            }
        }
    }

    /** Sends [text] to the remote Windows clipboard via `cliprdr`. */
    fun pushClipboardText(text: String) {
        localClipboardText = text
        txQueue?.trySend(RdpChannels.wrapChannelPdu(userId, cliprdrChannelId, RdpChannels.buildCliprdrFormatList()))
    }

    private fun handleDrdynvc(raw: ByteArray, queue: Channel<ByteArray>) {
        if (raw.size <= 8) return
        val body = raw.copyOfRange(8, raw.size)
        val cmd = body[0].toInt() and 0xF0
        if (cmd == RdpChannels.DYNVC_CAPS_RSP) {
            queue.trySend(RdpChannels.wrapChannelPdu(userId, drdynvcChannelId, RdpChannels.buildDrdynvcCapsResponse()))
        }
    }

    private fun handleSlowPath(pdu: ByteArray, queue: Channel<ByteArray>) {
        val buf = ByteBuffer.wrap(pdu).order(ByteOrder.LITTLE_ENDIAN)
        val totalLen = buf.short.toInt() and 0xFFFF
        val typeFull = ByteBuffer.wrap(pdu, 2, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
        if (totalLen <= 0) return

        when (typeFull and 0x000F) {
            RdpProtocol.PDU_DEMAND_ACTIVE and 0x000F -> {
                if (pdu.size >= 10) {
                    shareId = ByteBuffer.wrap(pdu, 6, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    queue.trySend(RdpProtocol.buildConfirmActivePdu(userId, shareId, fbWidth, fbHeight))
                    queue.trySend(RdpProtocol.buildSynchronizePdu(userId, shareId))
                    queue.trySend(RdpProtocol.buildControlPdu(userId, shareId, 0x0004))
                    queue.trySend(RdpProtocol.buildControlPdu(userId, shareId, 0x0001))
                    queue.trySend(RdpProtocol.buildFontListPdu(userId, shareId))
                }
            }
            RdpProtocol.PDU_DATA and 0x000F -> {
                if (pdu.size >= 18) {
                    val pduType2 = pdu[14].toInt() and 0xFF
                    if (pduType2 == RdpProtocol.PDU2_UPDATE) {
                        val updateType = ByteBuffer.wrap(pdu, 18, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                        if (updateType == RdpProtocol.UPDATE_BITMAP) {
                            val rects = RdpProtocol.parseBitmapRects(pdu, 20)
                            if (rects.isNotEmpty()) {
                                applyBitmapRects(rects, generation)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleFastPath(payload: ByteArray) {
        if (payload.size < 4) return
        val updateHeader = payload[1].toInt() and 0xFF
        val updateCode = updateHeader and 0x0F
        val fragmentation = (updateHeader ushr 4) and 0x03
        val compression = (updateHeader ushr 6) and 0x03
        val sizeOff = if ((compression and 0x02) != 0) 3 else 2
        val dataStart = sizeOff + 2
        if (payload.size <= dataStart) return

        val updateData: ByteArray = when (fragmentation) {
            0 -> payload.copyOfRange(dataStart, payload.size)
            2 -> {
                fpFragmentBuf.reset()
                fpFragmentBuf.write(payload, dataStart, payload.size - dataStart)
                return
            }
            3 -> {
                fpFragmentBuf.write(payload, dataStart, payload.size - dataStart)
                return
            }
            1 -> {
                fpFragmentBuf.write(payload, dataStart, payload.size - dataStart)
                val full = fpFragmentBuf.toByteArray()
                fpFragmentBuf.reset()
                full
            }
            else -> return
        }

        when (updateCode) {
            0x01 -> { // FASTPATH_UPDATETYPE_BITMAP
                if (updateData.size >= 4) {
                    val rects = RdpProtocol.parseBitmapRects(updateData, 2)
                    if (rects.isNotEmpty()) {
                        applyBitmapRects(rects, generation)
                    }
                }
            }
            0x03 -> { // FASTPATH_UPDATETYPE_SYNCHRONIZE -> flush frame immediately
                emitFrameNow()
            }
            0x09, 0x0B -> { // FASTPATH_UPDATETYPE_COLOR (0x09) / FASTPATH_UPDATETYPE_POINTER (0x0B)
                val isIBeam = inspectFastPathPointer(updateData, hasXorBpp = (updateCode == 0x0B))
                if (isIBeam && System.currentTimeMillis() - lastTapAtMs <= 700L) {
                    _textInputPulse.value++
                }
            }
            0x0A -> { // FASTPATH_UPDATETYPE_CACHED
                if (updateData.size >= 2) {
                    val cacheIdx = (updateData[0].toInt() and 0xFF) or ((updateData[1].toInt() and 0xFF) shl 8)
                    if (pointerCacheIsIBeam[cacheIdx] == true && System.currentTimeMillis() - lastTapAtMs <= 700L) {
                        _textInputPulse.value++
                    }
                }
            }
        }
    }

    private fun inspectFastPathPointer(data: ByteArray, hasXorBpp: Boolean): Boolean {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val minSize = if (hasXorBpp) 16 else 14
        if (data.size < minSize) return false
        if (hasXorBpp) buf.short // xorBpp
        val cacheIdx = buf.short.toInt() and 0xFFFF
        buf.short; buf.short // hotSpotX, hotSpotY
        val w = buf.short.toInt() and 0xFFFF
        val h = buf.short.toInt() and 0xFFFF
        val lenAndMask = buf.short.toInt() and 0xFFFF
        val lenXorMask = buf.short.toInt() and 0xFFFF
        val andOffset = buf.position() + lenXorMask
        if (andOffset + lenAndMask > data.size || lenAndMask <= 0) return false
        val andMask = data.copyOfRange(andOffset, andOffset + lenAndMask)
        val isIBeam = RdpProtocol.isIBeamAndMask(andMask, w, h)
        pointerCacheIsIBeam[cacheIdx] = isIBeam
        return isIBeam
    }

    private fun expandDirty(r: RdpProtocol.BitmapRect) {
        val l = r.destLeft.coerceIn(0, fbWidth)
        val t = r.destTop.coerceIn(0, fbHeight)
        val ri = (r.destLeft + r.width).coerceIn(l, fbWidth)
        val b = (r.destTop + r.height).coerceIn(t, fbHeight)
        if (l < dirtyLeft) dirtyLeft = l
        if (t < dirtyTop) dirtyTop = t
        if (ri > dirtyRight) dirtyRight = ri
        if (b > dirtyBottom) dirtyBottom = b
    }

    private fun applyBitmapRects(rects: List<RdpProtocol.BitmapRect>, mine: Long) {
        for (r in rects) {
            RdpProtocol.blitBitmapRect(r, fbPixels, fbWidth, fbHeight, frameLock)
            synchronized(frameLock) {
                expandDirty(r)
                if (!_initialFrameReady.value && coveredRows.isNotEmpty() && r.width >= 16 && r.height >= 16) {
                    val topBand = (r.destTop / 16).coerceIn(0, coveredRows.lastIndex)
                    val botBand = ((r.destTop + r.height - 1) / 16).coerceIn(topBand, coveredRows.lastIndex)
                    for (b in topBand..botBand) {
                        if (!coveredRows[b]) {
                            coveredRows[b] = true
                            coveredRowCount++
                        }
                    }
                }
            }
        }
        if (!_initialFrameReady.value) {
            if (coveredRows.isNotEmpty() && coveredRowCount >= (coveredRows.size * 8) / 10) {
                initialReadyJob?.cancel()
                emitFrameNow()
                _initialFrameReady.value = true
            } else {
                // Reveal once the initial burst settles for 250ms.
                initialReadyJob?.cancel()
                initialReadyJob = scope.launch {
                    kotlinx.coroutines.delay(250L)
                    if (mine == generation && !_initialFrameReady.value) {
                        emitFrameNow()
                        _initialFrameReady.value = true
                    }
                }
            }
        } else {
            scheduleFrameEmit(mine = mine)
        }
    }

    /**
     * Servers send one screen change (a window opening, a fade, a scroll) as a burst of many small
     * tiles. Showing each tile as it lands makes the screen paint piece by piece, so wait until the
     * burst goes quiet (trailing debounce) and show it as one frame. [FRAME_MAX_WAIT_MS] caps the
     * delay so constant motion (video) still updates.
     */
    private fun scheduleFrameEmit(mine: Long) {
        val now = System.currentTimeMillis()
        lastTileAtMs = now
        if (pendingSinceMs == 0L) pendingSinceMs = now
        if (pendingFrameJob?.isActive == true) return
        pendingFrameJob = scope.launch {
            while (mine == generation) {
                val t = System.currentTimeMillis()
                val interactive = t - lastInputMs < 1_200L
                val quiet = if (interactive) 8L else FRAME_QUIET_MS
                val maxWait = if (interactive) 32L else FRAME_MAX_WAIT_MS
                val quietLeft = (lastTileAtMs + quiet) - t
                val maxLeft = (pendingSinceMs + maxWait) - t
                val wait = minOf(quietLeft, maxLeft)
                if (wait <= 0L) break
                kotlinx.coroutines.delay(wait)
            }
            if (mine == generation) emitFrameNow()
        }
    }

    private fun emitFrameNow() {
        lastFrameEmitMs = System.currentTimeMillis()
        pendingSinceMs = 0L
        _frame.value = FrameSnapshot(fbWidth, fbHeight, fbPixels, ++frameRev)
        if (!_initialFrameReady.value) {
            android.util.Log.d("CasterRdpPerf", "initialFrameReady: ${lastFrameEmitMs - connectStartMs}ms covered=$coveredRowCount/${coveredRows.size}")
        }
    }

    /**
     * Atomically copies all accumulated dirty pixels since the last call into [bitmap].
     * Guarantees no tiles are ever lost even if Compose/StateFlow conflates intermediate revisions.
     */
    fun copyDirtyTo(bitmap: android.graphics.Bitmap): Boolean {
        synchronized(frameLock) {
            if (bitmap.width != fbWidth || bitmap.height != fbHeight) return false
            if (fullCopyPending) {
                bitmap.setPixels(fbPixels, 0, fbWidth, 0, 0, fbWidth, fbHeight)
                fullCopyPending = false
                dirtyLeft = fbWidth; dirtyTop = fbHeight; dirtyRight = 0; dirtyBottom = 0
                return true
            }
            val l = dirtyLeft.coerceIn(0, fbWidth)
            val t = dirtyTop.coerceIn(0, fbHeight)
            val w = (dirtyRight - l).coerceIn(0, fbWidth - l)
            val h = (dirtyBottom - t).coerceIn(0, fbHeight - t)
            dirtyLeft = fbWidth; dirtyTop = fbHeight; dirtyRight = 0; dirtyBottom = 0
            if (w <= 0 || h <= 0) return false
            bitmap.setPixels(fbPixels, t * fbWidth + l, fbWidth, l, t, w, h)
            return true
        }
    }

    fun noteUserTap() {
        lastTapAtMs = System.currentTimeMillis()
    }

    fun sendMouse(pointerFlags: Int, x: Int, y: Int) {
        lastInputMs = System.currentTimeMillis()
        val q = txQueue ?: return
        val clampedX = x.coerceIn(0, fbWidth - 1)
        val clampedY = y.coerceIn(0, fbHeight - 1)
        q.trySend(RdpProtocol.buildMouseInputPdu(userId, shareId, pointerFlags, clampedX, clampedY))
    }

    fun sendMouseWheel(delta: Int, x: Int, y: Int) {
        lastInputMs = System.currentTimeMillis()
        val q = txQueue ?: return
        val clampedX = x.coerceIn(0, fbWidth - 1)
        val clampedY = y.coerceIn(0, fbHeight - 1)
        val mag = delta.coerceIn(-120, 120)
        if (mag == 0) return
        // MS-RDPBCGR 2.2.8.1.1.3.1.1.3: 9-bit signed two's complement in WheelRotationMask (0x01FF).
        val flags = RdpProtocol.PTRFLAGS_WHEEL or (mag and 0x01FF)
        q.trySend(RdpProtocol.buildMouseInputPdu(userId, shareId, flags, clampedX, clampedY))
    }

    fun sendCtrlAltDel() {
        val q = txQueue ?: return
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, 0, 0x1D))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, 0, 0x38))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_EXTENDED, 0x53))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_EXTENDED or RdpProtocol.KBDFLAGS_RELEASE, 0x53))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_RELEASE, 0x38))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_RELEASE, 0x1D))
    }

    fun sendAltTab() {
        val q = txQueue ?: return
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, 0, 0x38))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, 0, 0x0F))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_RELEASE, 0x0F))
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_RELEASE, 0x38))
    }

    fun sendKey(scancode: Int, extended: Boolean = false, release: Boolean = false) {
        lastInputMs = System.currentTimeMillis()
        val q = txQueue ?: return
        var flags = 0
        if (extended) flags = flags or RdpProtocol.KBDFLAGS_EXTENDED
        if (release) flags = flags or RdpProtocol.KBDFLAGS_RELEASE
        q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, flags, scancode))
    }

    /** Presses [keys] in order (scancode, extended) and releases them in reverse, e.g. Win+D. */
    fun sendChord(vararg keys: Pair<Int, Boolean>) {
        lastInputMs = System.currentTimeMillis()
        val q = txQueue ?: return
        for ((code, ext) in keys) {
            q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, if (ext) RdpProtocol.KBDFLAGS_EXTENDED else 0, code))
        }
        for ((code, ext) in keys.reversed()) {
            q.trySend(RdpProtocol.buildKeyInputPdu(userId, shareId, RdpProtocol.KBDFLAGS_RELEASE or (if (ext) RdpProtocol.KBDFLAGS_EXTENDED else 0), code))
        }
    }

    fun sendUnicode(ch: Char) {
        lastInputMs = System.currentTimeMillis()
        val q = txQueue ?: return
        val code = ch.code
        q.trySend(RdpProtocol.buildUnicodeInputPdu(userId, shareId, release = false, codeUnit = code))
        q.trySend(RdpProtocol.buildUnicodeInputPdu(userId, shareId, release = true, codeUnit = code))
    }

    /** Types clipboard text into the remote session via Unicode input PDUs. */
    fun sendClipboardText(text: String) {
        if (text.isEmpty()) return
        for (ch in text.take(2048)) {
            if (ch == '\n') {
                sendKey(0x1C) // Enter scancode
            } else {
                sendUnicode(ch)
            }
        }
    }

    fun disconnect() {
        synchronized(this) {
            generation++
            closeInternal()
        }
        _state.value = State.Idle
    }

    private fun closeInternal() {
        audioPlayer.release()
        initialReadyJob?.cancel()
        initialReadyJob = null
        pendingFrameJob?.cancel()
        pendingFrameJob = null
        readerJob?.cancel()
        readerJob = null
        writerJob?.cancel()
        writerJob = null
        txQueue?.close()
        txQueue = null
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    private fun wrapTls(raw: Socket, host: String, port: Int): SSLSocket {
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            },
        )
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, trustAll, SecureRandom())
        return (ctx.socketFactory.createSocket(raw, host, port, true) as SSLSocket).apply {
            val supported = supportedProtocols.toSet()
            if ("TLSv1.2" in supported) {
                enabledProtocols = arrayOf("TLSv1.2")
            }
        }
    }
}
