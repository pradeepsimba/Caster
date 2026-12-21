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

    private val _screenConfigJson = MutableStateFlow("""{"max_width":854,"quality":60,"fps":15,"fmt":"WEBP","monitor":1}""")
    val screenConfigJson: StateFlow<String> = _screenConfigJson.asStateFlow()

    fun updateScreenConfig(maxWidth: Int, quality: Int, fps: Int, fmt: String = "WEBP", monitor: Int = 1) {
        val safeFmt = if (fmt.equals("WEBP", ignoreCase = true)) "WEBP" else "JPEG"
        val safeFps = fps.coerceIn(1, 30)
        val safeW = maxWidth.coerceIn(320, 1920)
        val safeQ = quality.coerceIn(20, 95)
        val safeMon = monitor.coerceAtLeast(1)
        _screenConfigJson.value =
            """{"max_width":$safeW,"quality":$safeQ,"fps":$safeFps,"fmt":"$safeFmt","monitor":$safeMon}"""
    }

    fun updatePcStats(json: String) {
        if (json.isNotBlank()) _pcStatsJson.value = json
    }

    @Volatile var latestFrame: Bitmap? = null
        private set

    @Volatile private var audioTrack: AudioTrack? = null

    fun setScreenActive(enabled: Boolean) {
        _screenActive.value = enabled
        if (!enabled) {
            latestFrame = null
            _frameTick.value++
        }
    }

    fun pushScreenJpeg(jpegBytes: ByteArray) {
        if (!_screenActive.value || jpegBytes.isEmpty()) return
        val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return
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
