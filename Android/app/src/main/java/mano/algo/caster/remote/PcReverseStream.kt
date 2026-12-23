package mano.algo.caster.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Receives reverse PC screen JPEG frames and 16 kHz mono PCM audio pushed by `caster_pc_remote`
 * over `/api/pc-remote/screen` and `/api/pc-remote/pc-audio`.
 */
object PcReverseStream {
    private val _screenActive = MutableStateFlow(false)
    val screenActive: StateFlow<Boolean> = _screenActive.asStateFlow()

    private val _audioActive = MutableStateFlow(false)
    val audioActive: StateFlow<Boolean> = _audioActive.asStateFlow()

    private val _frameTick = MutableStateFlow(0L)
    val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    private val _pcStatsJson = MutableStateFlow("")
    val pcStatsJson: StateFlow<String> = _pcStatsJson.asStateFlow()

    private val _screenConfigJson = MutableStateFlow("""{"max_width":854,"quality":60,"fps":15,"fmt":"WEBP","monitor":1,"src":"screen"}""")
    val screenConfigJson: StateFlow<String> = _screenConfigJson.asStateFlow()

    data class WebRtcSignal(val pcId: String, val sdp: String = "", val sdpType: String = "", val error: String? = null)

    private val _webrtcSignal = MutableStateFlow<WebRtcSignal?>(null)
    val webrtcSignal: StateFlow<WebRtcSignal?> = _webrtcSignal.asStateFlow()

    fun onWebRtcAnswer(pcId: String, sdp: String, sdpType: String = "answer") {
        _webrtcSignal.value = WebRtcSignal(pcId = pcId, sdp = sdp, sdpType = sdpType, error = null)
        applyRemoteAnswer(sdp, sdpType)
    }

    fun onWebRtcError(pcId: String, error: String) {
        _webrtcSignal.value = WebRtcSignal(pcId = pcId, error = error)
        stopWebRtc()
    }

    fun clearWebRtcSignal() {
        _webrtcSignal.value = null
    }

    @Volatile private var pcFactory: org.webrtc.PeerConnectionFactory? = null
    @Volatile private var peerConnection: org.webrtc.PeerConnection? = null
    @Volatile private var controlChannel: org.webrtc.DataChannel? = null
    @Volatile private var webrtcInitialized = false
    @Volatile private var activeSink: org.webrtc.VideoSink? = null
    private val _remoteVideoTrack = MutableStateFlow<org.webrtc.VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<org.webrtc.VideoTrack?> = _remoteVideoTrack.asStateFlow()

    /** Sends a JSON control event over the active WebRTC `control` DataChannel, if open. */
    fun sendDataChannelControl(json: String): Boolean {
        val dc = controlChannel ?: return false
        if (dc.state() != org.webrtc.DataChannel.State.OPEN) return false
        return runCatching {
            val bytes = json.toByteArray(Charsets.UTF_8)
            dc.send(org.webrtc.DataChannel.Buffer(java.nio.ByteBuffer.wrap(bytes), false))
        }.getOrDefault(false)
    }

    private fun attachFrameSink(track: org.webrtc.VideoTrack) {
        activeSink?.let { old -> runCatching { track.removeSink(old) } }
        val sink = org.webrtc.VideoSink { frame ->
            if (!_screenActive.value) return@VideoSink
            val i420 = frame.buffer.toI420() ?: return@VideoSink
            try {
                val bmp = i420ToBitmap(i420) ?: return@VideoSink
                latestFrame = bmp
                _frameTick.value++
            } finally {
                i420.release()
            }
        }
        activeSink = sink
        track.addSink(sink)
    }

    private val frameBufferLock = Any()
    private var pixelScratch = IntArray(0)
    private var frameBufA: Bitmap? = null
    private var frameBufB: Bitmap? = null
    private var useFrameA = true

    private fun i420ToBitmap(i420: org.webrtc.VideoFrame.I420Buffer): Bitmap? {
        val w = i420.width
        val h = i420.height
        if (w <= 0 || h <= 0) return null
        val needed = w * h
        return synchronized(frameBufferLock) {
            if (pixelScratch.size < needed) {
                pixelScratch = IntArray(needed)
            }
            val pixels = pixelScratch
            val yBuf = i420.dataY
            val uBuf = i420.dataU
            val vBuf = i420.dataV
            val yStride = i420.strideY
            val uStride = i420.strideU
            val vStride = i420.strideV
            var outIdx = 0
            for (j in 0 until h) {
                val yRow = j * yStride
                val uRow = (j shr 1) * uStride
                val vRow = (j shr 1) * vStride
                for (i in 0 until w) {
                    val y = (yBuf.get(yRow + i).toInt() and 0xFF) - 16
                    val u = (uBuf.get(uRow + (i shr 1)).toInt() and 0xFF) - 128
                    val v = (vBuf.get(vRow + (i shr 1)).toInt() and 0xFF) - 128
                    val y1 = if (y < 0) 0 else y
                    val r = ((298 * y1 + 409 * v + 128) shr 8).coerceIn(0, 255)
                    val g = ((298 * y1 - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255)
                    val b = ((298 * y1 + 516 * u + 128) shr 8).coerceIn(0, 255)
                    pixels[outIdx++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            val target = (if (useFrameA) frameBufA else frameBufB)
                ?.takeIf { it.width == w && it.height == h && !it.isRecycled }
                ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    if (useFrameA) frameBufA = it else frameBufB = it
                }
            useFrameA = !useFrameA
            target.setPixels(pixels, 0, w, 0, 0, w, h)
            target
        }
    }

    /** Initiates a receive-only WebRTC offer to `caster_pc_remote` over the PC WebSocket. */
    fun startWebRtc(context: android.content.Context) {
        Thread({
            try {
                val appCtx = context.applicationContext
                val f = pcFactory ?: synchronized(this) {
                    pcFactory ?: run {
                        if (!webrtcInitialized) {
                            org.webrtc.PeerConnectionFactory.initialize(
                                org.webrtc.PeerConnectionFactory.InitializationOptions.builder(appCtx)
                                    .setEnableInternalTracer(false)
                                    .createInitializationOptions(),
                            )
                            webrtcInitialized = true
                        }
                        org.webrtc.PeerConnectionFactory.builder().createPeerConnectionFactory().also { pcFactory = it }
                    }
                }
                stopWebRtc()
                val cfg = org.webrtc.PeerConnection.RTCConfiguration(emptyList()).apply {
                    sdpSemantics = org.webrtc.PeerConnection.SdpSemantics.UNIFIED_PLAN
                }
                val iceComplete = java.util.concurrent.CountDownLatch(1)
                val pcRef = java.util.concurrent.atomic.AtomicReference<org.webrtc.PeerConnection?>(null)
                val pc = f.createPeerConnection(
                    cfg,
                    object : org.webrtc.PeerConnection.Observer {
                        override fun onSignalingChange(s: org.webrtc.PeerConnection.SignalingState?) = Unit
                        override fun onIceConnectionChange(s: org.webrtc.PeerConnection.IceConnectionState?) {
                            if (s == org.webrtc.PeerConnection.IceConnectionState.FAILED ||
                                s == org.webrtc.PeerConnection.IceConnectionState.CLOSED
                            ) {
                                if (peerConnection === pcRef.get()) stopWebRtc()
                            }
                        }
                        override fun onIceConnectionReceivingChange(r: Boolean) = Unit
                        override fun onIceGatheringChange(s: org.webrtc.PeerConnection.IceGatheringState?) {
                            if (s == org.webrtc.PeerConnection.IceGatheringState.COMPLETE) {
                                iceComplete.countDown()
                            }
                        }
                        override fun onIceCandidate(c: org.webrtc.IceCandidate?) = Unit
                        override fun onIceCandidatesRemoved(c: Array<out org.webrtc.IceCandidate>?) = Unit
                        override fun onAddStream(ms: org.webrtc.MediaStream?) = Unit
                        override fun onRemoveStream(ms: org.webrtc.MediaStream?) = Unit
                        override fun onDataChannel(dc: org.webrtc.DataChannel?) = Unit
                        override fun onRenegotiationNeeded() = Unit
                        override fun onAddTrack(r: org.webrtc.RtpReceiver?, streams: Array<out org.webrtc.MediaStream>?) {
                            if (peerConnection !== pcRef.get()) return
                            val track = r?.track() as? org.webrtc.VideoTrack ?: return
                            track.setEnabled(true)
                            _remoteVideoTrack.value = track
                            attachFrameSink(track)
                        }
                    },
                ) ?: return@Thread
                pcRef.set(pc)
                peerConnection = pc
                runCatching {
                    controlChannel = pc.createDataChannel("control", org.webrtc.DataChannel.Init())
                }
                pc.addTransceiver(
                    org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                    org.webrtc.RtpTransceiver.RtpTransceiverInit(org.webrtc.RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
                )
                val constraints = org.webrtc.MediaConstraints()
                pc.createOffer(
                    object : org.webrtc.SdpObserver {
                        override fun onCreateSuccess(desc: org.webrtc.SessionDescription?) {
                            if (desc == null || peerConnection !== pc) return
                            pc.setLocalDescription(
                                object : org.webrtc.SdpObserver {
                                    override fun onCreateSuccess(d: org.webrtc.SessionDescription?) = Unit
                                    override fun onSetSuccess() {
                                        if (peerConnection !== pc) return
                                        Thread({
                                            iceComplete.await(2, java.util.concurrent.TimeUnit.SECONDS)
                                            if (peerConnection !== pc) return@Thread
                                            val offer = pc.localDescription ?: desc
                                            val payload = org.json.JSONObject()
                                                .put("type", "webrtc_offer")
                                                .put("sdp", offer.description)
                                                .put("sdpType", offer.type.canonicalForm())
                                                .toString()
                                            PcWifiFileBridge.queueSignal(payload)
                                        }, "caster-pc-webrtc-ice").start()
                                    }
                                    override fun onCreateFailure(e: String?) = Unit
                                    override fun onSetFailure(e: String?) = Unit
                                },
                                desc,
                            )
                        }
                        override fun onSetSuccess() = Unit
                        override fun onCreateFailure(e: String?) = Unit
                        override fun onSetFailure(e: String?) = Unit
                    },
                    constraints,
                )
            } catch (_: Exception) {
                stopWebRtc()
            }
        }, "caster-pc-webrtc").start()
    }

    private fun applyRemoteAnswer(sdp: String, sdpType: String) {
        val pc = peerConnection ?: return
        val type = if (sdpType.equals("offer", ignoreCase = true)) {
            org.webrtc.SessionDescription.Type.OFFER
        } else {
            org.webrtc.SessionDescription.Type.ANSWER
        }
        runCatching {
            pc.setRemoteDescription(
                object : org.webrtc.SdpObserver {
                    override fun onCreateSuccess(d: org.webrtc.SessionDescription?) = Unit
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(e: String?) = Unit
                    override fun onSetFailure(e: String?) = Unit
                },
                org.webrtc.SessionDescription(type, sdp),
            )
        }
    }

    fun stopWebRtc() {
        val dc = controlChannel
        val pc = peerConnection
        val track = _remoteVideoTrack.value
        val sink = activeSink
        controlChannel = null
        peerConnection = null
        activeSink = null
        _remoteVideoTrack.value = null
        if (dc != null) runCatching { dc.close() }
        if (track != null && sink != null) runCatching { track.removeSink(sink) }
        runCatching { pc?.close() }
    }

    private data class ScreenParams(
        val maxWidth: Int = 854,
        val quality: Int = 60,
        val fps: Int = 15,
        val fmt: String = "WEBP",
        val monitor: Int = 1,
        val source: String = "screen",
    )

    @Volatile private var screenParams = ScreenParams()

    private fun publishScreenConfig() {
        val p = screenParams
        _screenConfigJson.value =
            """{"max_width":${p.maxWidth},"quality":${p.quality},"fps":${p.fps},"fmt":"${p.fmt}","monitor":${p.monitor},"src":"${p.source}"}"""
    }

    /** Keeps the picture source ("screen" or "webcam") that [setScreenSource] chose. */
    fun updateScreenConfig(maxWidth: Int, quality: Int, fps: Int, fmt: String = "WEBP", monitor: Int = 1) {
        screenParams = screenParams.copy(
            maxWidth = maxWidth.coerceIn(320, 1920),
            quality = quality.coerceIn(20, 95),
            fps = fps.coerceIn(1, 30),
            fmt = if (fmt.equals("WEBP", ignoreCase = true)) "WEBP" else "JPEG",
            monitor = monitor.coerceAtLeast(1),
        )
        publishScreenConfig()
    }

    private val _screenSource = MutableStateFlow("screen")

    /** What the PC sends to the live view: "screen" or "webcam". Older PC apps ignore it and keep sending the screen. */
    val screenSource: StateFlow<String> = _screenSource.asStateFlow()

    fun setScreenSource(source: String) {
        val safe = if (source == "webcam") "webcam" else "screen"
        screenParams = screenParams.copy(source = safe)
        _screenSource.value = safe
        publishScreenConfig()
    }

    fun updatePcStats(json: String) {
        if (json.isNotBlank()) _pcStatsJson.value = json
    }

    @Volatile var latestFrame: Bitmap? = null
        private set

    @Volatile private var audioTrack: AudioTrack? = null

    fun setScreenActive(enabled: Boolean, context: android.content.Context? = null) {
        _screenActive.value = enabled
        if (enabled && context != null) {
            startWebRtc(context)
        } else if (!enabled) {
            stopWebRtc()
            latestFrame = null
            synchronized(frameBufferLock) {
                frameBufA = null
                frameBufB = null
                pixelScratch = IntArray(0)
            }
            _frameTick.value++
        }
    }

    fun pushScreenJpeg(jpegBytes: ByteArray) {
        if (!_screenActive.value || jpegBytes.isEmpty()) return
        val reusable = synchronized(frameBufferLock) {
            (if (useFrameA) frameBufA else frameBufB)?.takeIf { !it.isRecycled && it.isMutable }
        }
        val opts = BitmapFactory.Options().apply {
            inMutable = true
            if (reusable != null) inBitmap = reusable
        }
        val bmp = try {
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, opts)
        } catch (_: IllegalArgumentException) {
            // Dimension mismatch; fall back to fresh allocation once and cache it.
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, BitmapFactory.Options().apply { inMutable = true })
        } ?: return
        synchronized(frameBufferLock) {
            if (useFrameA) frameBufA = bmp else frameBufB = bmp
            useFrameA = !useFrameA
        }
        latestFrame = bmp
        _frameTick.value++
    }

    fun setAudioActive(enabled: Boolean) {
        _audioActive.value = enabled
        if (enabled) {
            ensureAudioTrack()
        } else {
            val t = audioTrack
            audioTrack = null
            runCatching { t?.stop() }
            runCatching { t?.release() }
        }
    }

    fun pushPcPcm(pcm: ByteArray) {
        if (!_audioActive.value || pcm.isEmpty()) return
        val track = ensureAudioTrack() ?: return
        runCatching { track.write(pcm, 0, pcm.size) }
    }

    @Synchronized
    private fun ensureAudioTrack(): AudioTrack? {
        audioTrack?.let { return it }
        val sampleRate = 16_000
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    audioTrack = it
                }
        }.getOrNull()
    }
}
