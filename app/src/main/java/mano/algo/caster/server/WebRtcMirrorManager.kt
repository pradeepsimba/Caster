package mano.algo.caster.server

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import mano.algo.caster.CrashLog
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.JavaI420Buffer
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Manages WebRTC PeerConnections for low-latency Live Mirror / PC signaling using
 * `io.getstream:stream-webrtc-android`.
 */
object WebRtcMirrorManager {
    @Volatile private var initialized = false
    @Volatile private var eglBase: EglBase? = null
    @Volatile private var factory: PeerConnectionFactory? = null
    @Volatile private var videoSource: VideoSource? = null
    @Volatile private var videoTrack: VideoTrack? = null
    @Volatile private var audioSource: AudioSource? = null
    @Volatile private var audioTrack: AudioTrack? = null
    private val activeConnections = mutableListOf<PeerConnection>()
    private val lock = Any()
    private val pixelLock = Any()
    private var pixelScratch = IntArray(0)

    /** True when at least one WebRTC viewer PeerConnection is active. */
    fun hasClients(): Boolean = synchronized(lock) { activeConnections.isNotEmpty() }

    /** Pushes a captured ARGB_8888 screen frame into the shared WebRTC [VideoTrack]. */
    fun pushBitmap(bitmap: Bitmap) {
        val src = videoSource ?: return
        if (!hasClients()) return
        val w = bitmap.width and 1.inv()
        val h = bitmap.height and 1.inv()
        if (w < 16 || h < 16) return
        val needed = w * h
        val i420 = JavaI420Buffer.allocate(w, h)
        var frameCreated = false
        try {
            synchronized(pixelLock) {
                if (pixelScratch.size < needed) {
                    pixelScratch = IntArray(needed)
                }
                bitmap.getPixels(pixelScratch, 0, w, 0, 0, w, h)
                argbToI420(
                    pixelScratch,
                    w,
                    h,
                    i420.dataY,
                    i420.strideY,
                    i420.dataU,
                    i420.strideU,
                    i420.dataV,
                    i420.strideV,
                )
            }
            val frame = VideoFrame(i420, 0, System.nanoTime())
            frameCreated = true
            try {
                src.capturerObserver.onFrameCaptured(frame)
            } finally {
                frame.release()
            }
        } catch (_: Exception) {
            if (!frameCreated) i420.release()
        }
    }

    private fun argbToI420(
        argb: IntArray,
        width: Int,
        height: Int,
        yBuf: ByteBuffer,
        yStride: Int,
        uBuf: ByteBuffer,
        uStride: Int,
        vBuf: ByteBuffer,
        vStride: Int,
    ) {
        var idx = 0
        for (j in 0 until height) {
            val yRow = j * yStride
            val uvRow = (j shr 1) * uStride
            val vRow = (j shr 1) * vStride
            val evenRow = (j and 1) == 0
            for (i in 0 until width) {
                val p = argb[idx++]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(yRow + i, y.coerceIn(0, 255).toByte())
                if (evenRow && (i and 1) == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val col = i shr 1
                    uBuf.put(uvRow + col, u.coerceIn(0, 255).toByte())
                    vBuf.put(vRow + col, v.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun ensureFactory(context: Context): PeerConnectionFactory? {
        factory?.let { return it }
        synchronized(lock) {
            factory?.let { return it }
            return runCatching {
                if (!initialized) {
                    val opts = PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(opts)
                    initialized = true
                }
                val egl = eglBase ?: EglBase.create().also { eglBase = it }
                val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, /* enableIntelVp8Encoder = */ true, /* enableH264HighProfile = */ true)
                val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
                PeerConnectionFactory.builder()
                    .setVideoEncoderFactory(encoderFactory)
                    .setVideoDecoderFactory(decoderFactory)
                    .createPeerConnectionFactory()
                    .also { f ->
                        factory = f
                        val src = f.createVideoSource(false)
                        videoSource = src
                        videoTrack = f.createVideoTrack("caster_mirror_video", src).apply {
                            setEnabled(true)
                        }
                        val hasAudioPerm = ContextCompat.checkSelfPermission(
                            context.applicationContext,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasAudioPerm) {
                            runCatching {
                                val aSrc = f.createAudioSource(MediaConstraints())
                                audioSource = aSrc
                                audioTrack = f.createAudioTrack("caster_mirror_audio", aSrc).apply {
                                    setEnabled(true)
                                }
                            }.onFailure {
                                CrashLog.note(context, "WebRTC audio track init failed: ${it.message}")
                            }
                        }
                    }
            }.onFailure {
                CrashLog.note(context, "WebRTC init failed: ${it.message}")
            }.getOrNull()
        }
    }

    /**
     * Negotiates an SDP offer and returns `(answerType, answerSdp)` once ICE gathering completes
     * (or times out with whatever local candidates were gathered).
     */
    fun handleOffer(context: Context, sdp: String, type: String = "offer"): Pair<String, String>? {
        if (!type.equals("offer", ignoreCase = true) || sdp.isBlank()) {
            CrashLog.note(context, "WebRTC ignored non-offer SDP type=$type")
            return null
        }
        val f = ensureFactory(context) ?: return null
        val rtcConfig = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val iceComplete = CountDownLatch(1)
        val pcRef = AtomicReference<PeerConnection?>(null)

        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (state == PeerConnection.IceConnectionState.FAILED ||
                    state == PeerConnection.IceConnectionState.CLOSED
                ) {
                    val pc = pcRef.get()
                    if (pc != null) {
                        synchronized(lock) { activeConnections.remove(pc) }
                        runCatching { pc.close() }
                    }
                }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                if (state == PeerConnection.IceGatheringState.COMPLETE) iceComplete.countDown()
            }
            override fun onIceCandidate(candidate: IceCandidate?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
        }

        val pc = f.createPeerConnection(rtcConfig, observer) ?: return null
        videoTrack?.let { track ->
            runCatching { pc.addTrack(track, listOf("caster_mirror_stream")) }
        }
        audioTrack?.let { track ->
            runCatching { pc.addTrack(track, listOf("caster_mirror_stream")) }
        }
        pcRef.set(pc)
        synchronized(lock) { activeConnections.add(pc) }

        val setRemoteOk = awaitSdp { obs ->
            pc.setRemoteDescription(obs, SessionDescription(SessionDescription.Type.OFFER, sdp))
        }
        if (!setRemoteOk) {
            closeConnection(pc)
            return null
        }

        val answerRef = AtomicReference<SessionDescription?>(null)
        val createDone = CountDownLatch(1)
        pc.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                answerRef.set(desc)
                createDone.countDown()
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String?) { createDone.countDown() }
            override fun onSetFailure(error: String?) = Unit
        }, MediaConstraints())
        createDone.await(5, TimeUnit.SECONDS)

        val answer = answerRef.get() ?: run {
            closeConnection(pc)
            return null
        }

        val setLocalOk = awaitSdp { obs ->
            pc.setLocalDescription(obs, answer)
        }
        if (!setLocalOk) {
            closeConnection(pc)
            return null
        }

        iceComplete.await(2, TimeUnit.SECONDS)
        val local = pc.localDescription ?: answer
        return local.type.canonicalForm() to local.description
    }

    private fun awaitSdp(block: (SdpObserver) -> Unit): Boolean {
        val latch = CountDownLatch(1)
        val ok = AtomicReference(false)
        block(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onSetSuccess() {
                ok.set(true)
                latch.countDown()
            }
            override fun onCreateFailure(error: String?) { latch.countDown() }
            override fun onSetFailure(error: String?) { latch.countDown() }
        })
        latch.await(5, TimeUnit.SECONDS)
        return ok.get()
    }

    private fun closeConnection(pc: PeerConnection) {
        synchronized(lock) { activeConnections.remove(pc) }
        runCatching { pc.close() }
    }

    fun closeAll() {
        val copy: List<PeerConnection>
        synchronized(lock) {
            copy = activeConnections.toList()
            activeConnections.clear()
        }
        copy.forEach { runCatching { it.close() } }
    }
}
