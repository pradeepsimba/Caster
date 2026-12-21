package mano.algo.caster.server

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.view.Surface
import androidx.core.content.ContextCompat
import mano.algo.caster.CrashLog
import java.io.ByteArrayOutputStream

/**
 * Shared hardware H.264 + optional AAC live encoder that feeds [FragmentedMp4Writer]
 * into [LiveMirrorServer] (`/api/live.mp4`) for both [ScreenMirrorService] and [CameraMirrorController].
 */
class H264LiveEncoder(
    private val context: Context,
    private val width: Int,
    private val height: Int,
    private val bitrate: Int = 0,
    private val fps: Int = 30,
    private val projectionForAudio: MediaProjection? = null,
    private val captureMicAudio: Boolean = false,
) {
    private var videoCodec: MediaCodec? = null
    private var audioCodec: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    var inputSurface: Surface? = null
        private set

    @Volatile private var running = false
    @Volatile private var sentFirstFragment = false
    private var encodedWidth = width
    private var encodedHeight = height
    private val writerLock = Any()
    private val writerOut = ByteArrayOutputStream(65536)
    private var writer: FragmentedMp4Writer? = null
    private var avcSps: List<ByteArray> = emptyList()
    private var avcPps: List<ByteArray> = emptyList()
    private var audioConfig: ByteArray = ByteArray(0)
    private var hasAudioTrack = false
    private val pendingVideo = ArrayList<FragmentedMp4Writer.VideoSample>()
    private val pendingAudio = ArrayList<FragmentedMp4Writer.AudioSample>()

    fun start(): Surface? {
        return runCatching {
            val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val caps = runCatching {
                vCodec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
            }.getOrNull()
            var encW = width and 1.inv()
            var encH = height and 1.inv()
            if (caps != null && !caps.isSizeSupported(encW, encH)) {
                val maxW = caps.supportedWidths.upper
                val maxH = caps.supportedHeights.upper
                val scale = minOf(1f, maxW.toFloat() / encW, maxH.toFloat() / encH)
                val wAlign = caps.widthAlignment.coerceAtLeast(2)
                val hAlign = caps.heightAlignment.coerceAtLeast(2)
                encW = (((encW * scale).toInt() / wAlign) * wAlign).coerceIn(caps.supportedWidths.lower, maxW)
                encH = (((encH * scale).toInt() / hAlign) * hAlign).coerceIn(caps.supportedHeights.lower, maxH)
            }
            encodedWidth = encW
            encodedHeight = encH
            val encBitrate = if (bitrate > 0) {
                bitrate
            } else if (NetworkUtils.isHighBandwidthLan(context)) {
                ((encW.toLong() * encH) * 4L).coerceIn(4_000_000L, 35_000_000L).toInt()
            } else {
                ((encW.toLong() * encH) * 2L).coerceIn(3_000_000L, 12_000_000L).toInt()
            }
            val vFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, encBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                }
            }
            vCodec.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = vCodec.createInputSurface()
            vCodec.start()
            videoCodec = vCodec
            inputSurface = surface

            val audioReady = setupAudioIfPermitted()
            hasAudioTrack = audioReady
            running = true

            val vThread = Thread({ drainVideo(vCodec) }, "CasterLiveH264").apply { isDaemon = true; start() }
            workerThreads.add(vThread)
            if (audioReady) {
                workerThreads.add(Thread({ pumpAudio() }, "CasterLiveAacIn").apply { isDaemon = true; start() })
                workerThreads.add(Thread({ drainAudio() }, "CasterLiveAacOut").apply { isDaemon = true; start() })
            }
            surface
        }.onFailure {
            CrashLog.note(context, "H264LiveEncoder start failed: ${it.message}")
            stop()
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun setupAudioIfPermitted(): Boolean {
        val hasPerm = ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return false
        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return false

        val rec = runCatching {
            if (projectionForAudio != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cfg = AudioPlaybackCaptureConfiguration.Builder(projectionForAudio)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(cfg)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .build()
            } else if (captureMicAudio) {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2,
                )
            } else {
                null
            }
        }.getOrNull() ?: return false

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }

        return runCatching {
            val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aCodec.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aCodec.start()
            rec.startRecording()
            audioRecord = rec
            audioCodec = aCodec
            true
        }.onFailure {
            runCatching { rec.release() }
        }.getOrDefault(false)
    }

    private fun tryInitWriterLocked() {
        if (writer != null || avcSps.isEmpty() || avcPps.isEmpty()) return
        if (hasAudioTrack && audioConfig.isEmpty()) return
        writerOut.reset()
        writer = FragmentedMp4Writer(
            out = writerOut,
            width = encodedWidth,
            height = encodedHeight,
            avcSps = avcSps,
            avcPps = avcPps,
            hasAudio = hasAudioTrack,
            audioSampleRate = 44100,
            audioChannelCount = 1,
            audioSpecificConfig = audioConfig,
        ).also { w ->
            w.writeHeader()
            LiveMirrorServer.initMp4Header(writerOut.toByteArray())
        }
    }

    private fun flushFragmentLocked() {
        val w = writer ?: return
        if (pendingVideo.isEmpty() && pendingAudio.isEmpty()) return
        writerOut.reset()
        w.writeFragment(pendingVideo.toList(), pendingAudio.toList())
        val bytes = writerOut.toByteArray()
        if (bytes.isNotEmpty()) LiveMirrorServer.publishMp4Fragment(bytes)
        pendingVideo.clear()
        pendingAudio.clear()
    }

    private fun drainVideo(codec: MediaCodec) {
        val bufInfo = MediaCodec.BufferInfo()
        var lastPtsUs = -1L
        while (running && LiveMirrorServer.active.value) {
            val idx = try {
                codec.dequeueOutputBuffer(bufInfo, 50_000)
            } catch (_: Exception) {
                break
            }
            if (idx < 0) continue
            try {
                val ob = codec.getOutputBuffer(idx) ?: continue
                val data = ByteArray(bufInfo.size)
                ob.position(bufInfo.offset)
                ob.limit(bufInfo.offset + bufInfo.size)
                ob.get(data)

                if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    val (sps, pps) = extractAvcSpsPps(data)
                    if (sps.isNotEmpty() && pps.isNotEmpty()) {
                        synchronized(writerLock) {
                            avcSps = sps
                            avcPps = pps
                            tryInitWriterLocked()
                        }
                    }
                } else if (data.isNotEmpty()) {
                    val isSync = (bufInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                    val avcc = annexBToAvcc(data)
                    val durUs = if (lastPtsUs >= 0 && bufInfo.presentationTimeUs > lastPtsUs) {
                        (bufInfo.presentationTimeUs - lastPtsUs).coerceIn(1_000L, 200_000L)
                    } else {
                        (1_000_000L / fps).coerceAtLeast(16_666L)
                    }
                    lastPtsUs = bufInfo.presentationTimeUs
                    val ticks = ((durUs * 90_000L) / 1_000_000L).coerceAtLeast(1L)
                    synchronized(writerLock) {
                        tryInitWriterLocked()
                        if (writer != null) {
                            if (isSync && pendingVideo.isNotEmpty()) {
                                flushFragmentLocked()
                            }
                            pendingVideo.add(FragmentedMp4Writer.VideoSample(avcc, ticks, isSync))
                            if (pendingVideo.size >= 3 || !sentFirstFragment) {
                                flushFragmentLocked()
                                sentFirstFragment = true
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.releaseOutputBuffer(idx, false) }
            }
        }
    }

    private fun pumpAudio() {
        val rec = audioRecord ?: return
        val codec = audioCodec ?: return
        val pcm = ByteArray(4096)
        val startNs = System.nanoTime()
        while (running && LiveMirrorServer.active.value) {
            val read = rec.read(pcm, 0, pcm.size)
            if (read <= 0) continue
            val inIdx = try {
                codec.dequeueInputBuffer(20_000)
            } catch (_: Exception) {
                break
            }
            if (inIdx < 0) continue
            val buf = codec.getInputBuffer(inIdx) ?: continue
            buf.clear()
            val toWrite = minOf(read, buf.remaining())
            buf.put(pcm, 0, toWrite)
            val ptsUs = (System.nanoTime() - startNs) / 1000L
            runCatching { codec.queueInputBuffer(inIdx, 0, toWrite, ptsUs, 0) }
        }
    }

    private fun drainAudio() {
        val codec = audioCodec ?: return
        val bufInfo = MediaCodec.BufferInfo()
        while (running && LiveMirrorServer.active.value) {
            val idx = try {
                codec.dequeueOutputBuffer(bufInfo, 50_000)
            } catch (_: Exception) {
                break
            }
            if (idx < 0) continue
            try {
                val ob = codec.getOutputBuffer(idx) ?: continue
                val data = ByteArray(bufInfo.size)
                ob.position(bufInfo.offset)
                ob.limit(bufInfo.offset + bufInfo.size)
                ob.get(data)
                if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    if (data.isNotEmpty()) {
                        synchronized(writerLock) {
                            audioConfig = data
                            tryInitWriterLocked()
                        }
                    }
                } else if (data.isNotEmpty()) {
                    synchronized(writerLock) {
                        if (writer != null) {
                            pendingAudio.add(FragmentedMp4Writer.AudioSample(data, 1024L))
                        }
                    }
                }
            } finally {
                runCatching { codec.releaseOutputBuffer(idx, false) }
            }
        }
    }

    private val workerThreads = java.util.concurrent.CopyOnWriteArrayList<Thread>()

    fun stop() {
        running = false
        runCatching { audioRecord?.stop() }
        for (t in workerThreads) {
            runCatching { t.join(250) }
        }
        workerThreads.clear()
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { audioCodec?.stop() }
        runCatching { audioCodec?.release() }
        audioCodec = null
        runCatching { videoCodec?.stop() }
        runCatching { videoCodec?.release() }
        videoCodec = null
        runCatching { inputSurface?.release() }
        inputSurface = null
    }

    private fun extractAvcSpsPps(config: ByteArray): Pair<List<ByteArray>, List<ByteArray>> {
        val sps = ArrayList<ByteArray>()
        val pps = ArrayList<ByteArray>()
        var i = 0
        while (i < config.size) {
            val sc = startCodeLen(config, i)
            if (sc > 0) {
                val start = i + sc
                var end = start
                while (end < config.size && startCodeLen(config, end) == 0) end++
                if (end > start) {
                    val nal = config.copyOfRange(start, end)
                    when (nal[0].toInt() and 0x1F) {
                        7 -> sps.add(nal)
                        8 -> pps.add(nal)
                    }
                }
                i = end
            } else {
                i++
            }
        }
        return sps to pps
    }

    private fun annexBToAvcc(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size + 16)
        var i = 0
        while (i < data.size) {
            val sc = startCodeLen(data, i)
            if (sc > 0) {
                val start = i + sc
                var end = start
                while (end < data.size && startCodeLen(data, end) == 0) end++
                val len = end - start
                if (len > 0) {
                    out.write((len ushr 24) and 0xFF)
                    out.write((len ushr 16) and 0xFF)
                    out.write((len ushr 8) and 0xFF)
                    out.write(len and 0xFF)
                    out.write(data, start, len)
                }
                i = end
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    private fun startCodeLen(b: ByteArray, idx: Int): Int = when {
        idx + 3 < b.size && b[idx] == 0.toByte() && b[idx + 1] == 0.toByte() && b[idx + 2] == 0.toByte() && b[idx + 3] == 1.toByte() -> 4
        idx + 2 < b.size && b[idx] == 0.toByte() && b[idx + 1] == 0.toByte() && b[idx + 2] == 1.toByte() -> 3
        else -> 0
    }
}
