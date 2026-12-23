package mano.algo.caster.server

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.Surface
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Streams any Android-decodable video (HEVC, VP9, AV1, MPEG-4, MKV, etc.) as a
 * progressive Fragmented MP4 (`video/mp4`, H.264 + AAC) over an [InputStream].
 *
 * Uses hardware-accelerated Surface-to-Surface transcoding when the video codec is
 * not H.264, or zero-copy passthrough when video is already H.264 / audio is already AAC.
 */
object VideoTranscoder {
    private const val TAG = "VideoTranscoder"
    private const val COPY_REORDER_WINDOW = 8
    private const val COPY_REORDER_SHIFT_TICKS = 22_500L // 250 ms at the 90 kHz video timescale
    private const val FRAGMENT_MIN_TICKS = 90_000L // ~1s fragments for fast startup
    private const val FRAGMENT_MAX_TICKS = 270_000L // ~3s max if keyframes are sparse

    private val activeSessions = ConcurrentHashMap<String, FastBytePipe>()

    /**
     * Starts a background transcode/remux session for [uri] starting at [startSec] seconds,
     * returning an [InputStream] of `video/mp4` (fMP4) bytes.
     *
     * Any previous transcode for the same [sessionKey] is cancelled immediately so rapid
     * seeking does not pile up hardware codecs.
     */
    fun openStream(
        context: Context,
        uri: Uri,
        startSec: Long,
        sessionKey: String,
        stillAllowed: () -> Boolean,
        maxHeight: Int = 0,
        audioTrackIndex: Int = -1,
    ): InputStream {
        val cancelled = AtomicBoolean(false)
        val pipe = FastBytePipe(maxBufferedBytes = 4 * 1024 * 1024, cancelled = cancelled)
        activeSessions.put(sessionKey, pipe)?.cancel()

        val worker = Thread({
            try {
                runTranscode(
                    context = context.applicationContext,
                    uri = uri,
                    startSec = startSec.coerceAtLeast(0L),
                    cancelled = cancelled,
                    stillAllowed = stillAllowed,
                    out = pipe.outputStream,
                    maxHeight = maxHeight,
                    audioTrackIndex = audioTrackIndex,
                )
            } catch (e: IOException) {
                Log.d(TAG, "Stream closed for $uri: ${e.message}")
            } catch (e: Exception) {
                Log.e(TAG, "Transcode failed for $uri", e)
            } finally {
                activeSessions.remove(sessionKey, pipe)
                pipe.closeWrite()
            }
        }, "caster-transcode")
        worker.isDaemon = true
        worker.start()

        return pipe.inputStream
    }

    /** True when this phone has a decoder for [format] (some phones have none for AC-3, DTS or TrueHD). */
    private fun canDecode(format: MediaFormat): Boolean =
        runCatching { android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) != null }
            .getOrDefault(true)

    private fun runTranscode(
        context: Context,
        uri: Uri,
        startSec: Long,
        cancelled: AtomicBoolean,
        stillAllowed: () -> Boolean,
        out: OutputStream,
        maxHeight: Int = 0,
        audioTrackIndex: Int = -1,
    ) {
        val extractor = MediaExtractor()
        var videoDecoder: MediaCodec? = null
        var videoEncoder: MediaCodec? = null
        var encoderSurface: Surface? = null
        var glBridge: GlSurfaceBridge? = null
        var audioDecoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)

            var videoTrack = -1
            var videoFormat: MediaFormat? = null
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            var audioRank = -1

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i
                    videoFormat = fmt
                } else if (mime.startsWith("audio/")) {
                    if (audioTrackIndex >= 0 && i == audioTrackIndex) {
                        audioTrack = i
                        audioFormat = fmt
                    } else if (audioTrackIndex < 0) {
                        // Without a choice: AAC (copied as is) first, then any track this phone can decode. A first track the
                        // phone cannot decode (AC-3, DTS, TrueHD are often missing) would otherwise leave the video silent.
                        val rank = when {
                            mime == MediaFormat.MIMETYPE_AUDIO_AAC -> 2
                            canDecode(fmt) -> 1
                            else -> 0
                        }
                        if (audioTrack < 0 || rank > audioRank) {
                            audioTrack = i
                            audioFormat = fmt
                            audioRank = rank
                        }
                    }
                }
            }

            if (videoTrack < 0 || videoFormat == null) {
                throw IOException("No video track found")
            }

            extractor.selectTrack(videoTrack)
            if (audioTrack >= 0) extractor.selectTrack(audioTrack)

            val startUs = startSec * 1_000_000L
            val totalDurationUs = if (videoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                videoFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val remainingDurationMs = if (totalDurationUs > startUs) (totalDurationUs - startUs) / 1000L else 0L
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val videoMime = videoFormat.getString(MediaFormat.KEY_MIME) ?: ""
            val srcWidth = videoFormat.getInteger(MediaFormat.KEY_WIDTH)
            val srcHeight = videoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val (outWidth, outHeight) = fitDimensions(srcWidth, srcHeight, maxHeight)
            val needsDownscale = maxHeight > 0 && srcHeight > maxHeight
            val videoPassthrough = videoMime == MediaFormat.MIMETYPE_VIDEO_AVC && !needsDownscale

            var avcSps: List<ByteArray> = emptyList()
            var avcPps: List<ByteArray> = emptyList()
            if (videoPassthrough) {
                val (sps, pps) = FragmentedMp4Writer.extractSpsPps(
                    videoFormat.getByteBuffer("csd-0"),
                    videoFormat.getByteBuffer("csd-1"),
                )
                avcSps = sps
                avcPps = pps
            } else {
                val fps = if (videoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    videoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(15, 60)
                } else 30
                val highBandwidth = NetworkUtils.isHighBandwidthLan(context)
                val bitsPerPixelScale = when {
                    highBandwidth && fps > 30 -> 8L
                    highBandwidth -> 6L
                    fps > 30 -> 5L
                    else -> 4L
                }
                val maxBandBitrate = if (highBandwidth) 45_000_000L else 16_000_000L
                val srcBitrate = if (videoFormat.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    videoFormat.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
                } else 0L
                var targetBitrate = ((outWidth.toLong() * outHeight) * bitsPerPixelScale)
                    .coerceIn(1_500_000L, maxBandBitrate)
                if (srcBitrate > 0L && !needsDownscale) {
                    // H.264 needs roughly 2x the bits of HEVC/VP9 for the same picture, so never go below 3x the source.
                    targetBitrate = minOf(targetBitrate, (srcBitrate * 3L).coerceAtLeast(3_000_000L))
                }
                val bitrate = targetBitrate.toInt()
                val baseFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                    }
                }
                val highFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                    setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                    }
                }
                videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                    try {
                        configure(highFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    } catch (_: Exception) {
                        configure(baseFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    }
                }
                encoderSurface = videoEncoder.createInputSurface()
                videoEncoder.start()
                glBridge = GlSurfaceBridge(encoderSurface, outWidth, outHeight)

                videoDecoder = MediaCodec.createDecoderByType(videoMime).apply {
                    configure(videoFormat, glBridge.decoderSurface, null, 0)
                    start()
                }
            }

            // Setup audio
            var hasAudio = audioTrack >= 0 && audioFormat != null
            var audioPassthrough = false
            var audioSampleRate = 44100
            var audioChannels = 2
            var decodedAudioChannels = 2
            var decodedPcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var audioSpecConfig = ByteArray(0)
            var loggedAudioFmt = false
            var loggedFirstPcm = false
            var audioRateCheckBytes = 0L
            var audioRateFirstPtsUs = -1L
            var audioRateLastPtsUs = -1L
            var autoDetectedFloat = false

            if (hasAudio && audioFormat != null) {
                val audioMime = audioFormat.getString(MediaFormat.KEY_MIME) ?: ""
                audioSampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else 44100
                val srcChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else 2
                decodedAudioChannels = srcChannels
                audioChannels = srcChannels.coerceIn(1, 2)

                if (audioMime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                    val csd0 = audioFormat.getByteBuffer("csd-0")
                    if (csd0 != null && csd0.remaining() >= 2) {
                        audioPassthrough = true
                        audioChannels = srcChannels
                        audioSpecConfig = ByteArray(csd0.remaining()).also { csd0.duplicate().get(it) }
                    }
                }

                if (!audioPassthrough) {
                    try {
                        audioDecoder = MediaCodec.createDecoderByType(audioMime).apply {
                            configure(audioFormat, null, null, 0)
                            start()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Audio decode unavailable for $audioMime; continuing video-only", e)
                        runCatching { audioDecoder?.release() }
                        audioDecoder = null
                        hasAudio = false
                    }
                }
            }

            fun ensureAudioEncoder(): Boolean {
                if (audioEncoder != null) return true
                if (!hasAudio || audioPassthrough) return false
                return try {
                    val aEncFmt = MediaFormat.createAudioFormat(
                        MediaFormat.MIMETYPE_AUDIO_AAC,
                        audioSampleRate,
                        audioChannels,
                    ).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                    }
                    audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                        configure(aEncFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        start()
                    }
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "Audio encode unavailable; continuing video-only", e)
                    runCatching { audioEncoder?.release() }
                    runCatching { audioDecoder?.stop(); audioDecoder?.release() }
                    audioEncoder = null
                    audioDecoder = null
                    hasAudio = false
                    false
                }
            }

            var writer: FragmentedMp4Writer? = null
            val pendingVideo = ArrayList<FragmentedMp4Writer.VideoSample>()
            val pendingAudio = ArrayList<FragmentedMp4Writer.AudioSample>()
            var pendingVideoTicks = 0L

            var extractorDone = false
            var videoDecoderDone = videoPassthrough
            var videoEncoderDone = videoPassthrough
            var audioDecoderDone = !hasAudio || audioPassthrough
            var audioEncoderDone = !hasAudio || audioPassthrough

            // Timestamp tracking (zero-drift cumulative ticks)
            var firstVideoPtsUs = -1L
            var firstAudioPtsUs = -1L
            var totalVideoTicks = 0L
            var totalAudioTicks = 0L
            data class PcmChunk(val data: ByteArray, val ptsUs: Long)
            val pcmQueue = ArrayDeque<PcmChunk>()
            var pcmOffset = 0
            var audioEosPending = false

            val readBuf = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            fun flushFragmentIfReady(force: Boolean) {
                val readyHeader = avcSps.isNotEmpty() && avcPps.isNotEmpty() && (!hasAudio || audioSpecConfig.isNotEmpty())
                if (!readyHeader) return
                if (writer == null) {
                    val vGapUs = if (hasAudio && firstVideoPtsUs > firstAudioPtsUs && firstAudioPtsUs >= 0) {
                        (firstVideoPtsUs - firstAudioPtsUs).coerceAtMost(2_000_000L)
                    } else 0L
                    val aGapUs = if (hasAudio && firstAudioPtsUs > firstVideoPtsUs && firstVideoPtsUs >= 0) {
                        (firstAudioPtsUs - firstVideoPtsUs).coerceAtMost(2_000_000L)
                    } else 0L
                    val vOff = vGapUs * FragmentedMp4Writer.VIDEO_TIMESCALE / 1_000_000L
                    // Copied video is presented COPY_REORDER_SHIFT_TICKS later (room for B-frame reordering); audio follows.
                    val copyShift = if (videoPassthrough) COPY_REORDER_SHIFT_TICKS * audioSampleRate / FragmentedMp4Writer.VIDEO_TIMESCALE else 0L
                    val aOff = aGapUs * audioSampleRate / 1_000_000L + copyShift
                    writer = FragmentedMp4Writer(
                        out = out,
                        width = if (videoPassthrough) srcWidth else outWidth,
                        height = if (videoPassthrough) srcHeight else outHeight,
                        avcSps = avcSps,
                        avcPps = avcPps,
                        hasAudio = hasAudio,
                        audioSampleRate = audioSampleRate,
                        audioChannelCount = audioChannels,
                        audioSpecificConfig = audioSpecConfig,
                        initialVideoDecodeTime = vOff,
                        initialAudioDecodeTime = aOff,
                        durationMs = remainingDurationMs,
                    ).also { it.writeHeader() }
                }
                val shouldFlush = force || pendingVideoTicks >= FRAGMENT_MAX_TICKS
                if (shouldFlush && (pendingVideo.isNotEmpty() || pendingAudio.isNotEmpty())) {
                    writer!!.writeFragment(pendingVideo.toList(), pendingAudio.toList())
                    pendingVideo.clear()
                    pendingAudio.clear()
                    pendingVideoTicks = 0L
                }
            }

            fun addVideoSample(avcc: ByteArray, durTicks: Long, isSync: Boolean, cts: Int) {
                // Flush previous fragment right before a sync frame so each fragment starts with an IDR frame
                if (isSync && pendingVideoTicks >= FRAGMENT_MIN_TICKS) {
                    flushFragmentIfReady(force = true)
                }
                pendingVideo.add(FragmentedMp4Writer.VideoSample(avcc, durTicks, isSync, cts))
                pendingVideoTicks += durTicks
                totalVideoTicks += durTicks
            }

            fun pushVideoSample(avcc: ByteArray, ptsUs: Long, isSync: Boolean) {
                if (firstVideoPtsUs < 0) firstVideoPtsUs = ptsUs
                val targetTicks = ((ptsUs - firstVideoPtsUs) * FragmentedMp4Writer.VIDEO_TIMESCALE / 1_000_000L)
                    .coerceAtLeast(totalVideoTicks + 300L)
                val durTicks = if (pendingVideo.isEmpty() && totalVideoTicks == 0L) {
                    3000L // ~30fps initial frame estimate; subsequent frames self-correct against ptsUs
                } else {
                    (targetTicks - totalVideoTicks).coerceIn(300L, 30_000L)
                }
                addVideoSample(avcc, durTicks, isSync, 0)
            }

            // Source video that is copied as-is (H.264) keeps its B-frames. MediaExtractor hands the frames over in decode
            // order with presentation times, so the decode times are rebuilt from those times (the i-th decoded frame gets
            // the i-th smallest presentation time) and each frame carries its composition offset. Treating presentation
            // times as decode times (what this did before) made frame pacing uneven, which looked like lag.
            val reorderQueue = java.util.ArrayDeque<Triple<ByteArray, Long, Boolean>>()
            val reorderTimes = java.util.PriorityQueue<Long>()
            var prevCopy: Triple<ByteArray, Long, Boolean>? = null
            var prevCopyDts = 0L
            var prevCopyCts = 0
            var lastCopyDur = 3750L
            fun emitCopied() {
                val sample = reorderQueue.removeFirst()
                var dts = reorderTimes.poll() ?: sample.second
                val before = prevCopy
                if (before != null) {
                    if (dts <= prevCopyDts) dts = prevCopyDts + 1
                    val dur = (dts - prevCopyDts).coerceIn(1L, 90_000L)
                    lastCopyDur = dur
                    addVideoSample(before.first, dur, before.third, prevCopyCts)
                }
                prevCopy = sample
                prevCopyDts = dts
                prevCopyCts = (sample.second + COPY_REORDER_SHIFT_TICKS - dts).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            }
            fun pushCopiedSample(avcc: ByteArray, ptsUs: Long, isSync: Boolean) {
                if (firstVideoPtsUs < 0) firstVideoPtsUs = ptsUs
                val ticks = ((ptsUs - firstVideoPtsUs) * FragmentedMp4Writer.VIDEO_TIMESCALE / 1_000_000L).coerceAtLeast(0L)
                reorderQueue.addLast(Triple(avcc, ticks, isSync))
                reorderTimes.add(ticks)
                if (reorderQueue.size > COPY_REORDER_WINDOW) emitCopied()
            }
            fun finishCopiedSamples() {
                while (reorderQueue.isNotEmpty()) emitCopied()
                prevCopy?.let { addVideoSample(it.first, lastCopyDur, it.third, prevCopyCts) }
                prevCopy = null
            }

            fun pushAudioSample(raw: ByteArray, ptsUs: Long) {
                val payload = if (audioPassthrough) stripAdtsIfPresent(raw) else raw
                if (payload.isEmpty()) return
                if (firstAudioPtsUs < 0) firstAudioPtsUs = ptsUs
                val durTicks = if (audioPassthrough && isSbrAac(audioSpecConfig)) 2048L else 1024L
                pendingAudio.add(FragmentedMp4Writer.AudioSample(payload, durTicks))
                totalAudioTicks += durTicks
            }

            while (!cancelled.get() && !Thread.currentThread().isInterrupted && stillAllowed()) {
                val allDone = extractorDone && videoDecoderDone && videoEncoderDone && audioDecoderDone && audioEncoderDone
                if (allDone) break

                var progress = false

                // 1. Feed extractor into decoders (or passthrough lists) - drain up to 8 samples per loop
                for (step in 0 until 8) {
                    if (extractorDone) break
                    val track = extractor.sampleTrackIndex
                    if (track < 0) {
                        var eosSent = true
                        if (!videoPassthrough && videoDecoder != null) {
                            val idx = videoDecoder.dequeueInputBuffer(0)
                            if (idx >= 0) {
                                videoDecoder.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                progress = true
                            } else {
                                eosSent = false
                            }
                        } else {
                            videoDecoderDone = true
                            videoEncoderDone = true
                        }
                        val aDec = audioDecoder
                        if (hasAudio && !audioPassthrough && aDec != null) {
                            val idx = aDec.dequeueInputBuffer(0)
                            if (idx >= 0) {
                                aDec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                progress = true
                            } else {
                                eosSent = false
                            }
                        } else {
                            audioDecoderDone = true
                            audioEncoderDone = true
                        }
                        if (eosSent) extractorDone = true
                        break
                    } else if (track == videoTrack) {
                        val pts = extractor.sampleTime.coerceAtLeast(0L)
                        if (videoPassthrough) {
                            readBuf.clear()
                            val size = extractor.readSampleData(readBuf, 0)
                            if (size > 0) {
                                val raw = ByteArray(size)
                                readBuf.get(raw)
                                val avcc = FragmentedMp4Writer.annexBToAvcc(raw)
                                val isSync = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                                pushCopiedSample(avcc, pts, isSync)
                            }
                            extractor.advance()
                            progress = true
                        } else if (videoDecoder != null) {
                            val idx = videoDecoder.dequeueInputBuffer(0)
                            if (idx >= 0) {
                                val buf = videoDecoder.getInputBuffer(idx)!!
                                val size = extractor.readSampleData(buf, 0)
                                if (size >= 0) {
                                    videoDecoder.queueInputBuffer(idx, 0, size, pts, extractor.sampleFlags)
                                }
                                extractor.advance()
                                progress = true
                            } else {
                                break
                            }
                        }
                    } else if (hasAudio && track == audioTrack) {
                        val pts = extractor.sampleTime.coerceAtLeast(0L)
                        if (audioPassthrough) {
                            readBuf.clear()
                            val size = extractor.readSampleData(readBuf, 0)
                            if (size > 0) {
                                val raw = ByteArray(size)
                                readBuf.get(raw)
                                pushAudioSample(raw, pts)
                            }
                            extractor.advance()
                            progress = true
                        } else {
                            val aDec = audioDecoder
                            if (aDec != null) {
                                val idx = aDec.dequeueInputBuffer(0)
                                if (idx >= 0) {
                                    val buf = aDec.getInputBuffer(idx)!!
                                    val size = extractor.readSampleData(buf, 0)
                                    if (size >= 0) {
                                        aDec.queueInputBuffer(idx, 0, size, pts, extractor.sampleFlags)
                                    }
                                    extractor.advance()
                                    progress = true
                                } else {
                                    break
                                }
                            }
                        }
                    } else {
                        extractor.advance()
                        progress = true
                    }
                }

                // 2. Drain video decoder -> encoder surface
                if (!videoPassthrough && videoDecoder != null && !videoDecoderDone) {
                    while (true) {
                        val outIdx = videoDecoder.dequeueOutputBuffer(info, 0)
                        if (outIdx >= 0) {
                            val doRender = info.size > 0
                            videoDecoder.releaseOutputBuffer(outIdx, doRender)
                            if (doRender) {
                                glBridge?.awaitAndDrawFrame(info.presentationTimeUs * 1000L)
                            }
                            progress = true
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                videoDecoderDone = true
                                videoEncoder?.signalEndOfInputStream()
                                break
                            }
                        } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            progress = true
                        } else {
                            break
                        }
                    }
                }

                // 3. Drain video encoder -> pendingVideo
                if (!videoPassthrough && videoEncoder != null && !videoEncoderDone) {
                    while (true) {
                        val outIdx = videoEncoder.dequeueOutputBuffer(info, 0)
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val fmt = videoEncoder.outputFormat
                            val (sps, pps) = FragmentedMp4Writer.extractSpsPps(
                                fmt.getByteBuffer("csd-0"),
                                fmt.getByteBuffer("csd-1"),
                            )
                            if (sps.isNotEmpty()) avcSps = sps
                            if (pps.isNotEmpty()) avcPps = pps
                            Log.i(TAG, "ENC_FORMAT_CHANGED sps=${avcSps.size} pps=${avcPps.size} fmt=$fmt")
                            progress = true
                        } else if (outIdx >= 0) {
                            val buf = videoEncoder.getOutputBuffer(outIdx)!!
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0 && info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                // This is the H.264 SPS/PPS, never the audio config.
                                if (avcSps.isEmpty() || avcPps.isEmpty()) {
                                    val (sps, pps) = FragmentedMp4Writer.extractSpsPps(buf.slice(), null)
                                    if (sps.isNotEmpty()) avcSps = sps
                                    if (pps.isNotEmpty()) avcPps = pps
                                }
                            } else if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val raw = ByteArray(info.size)
                                buf.get(raw)
                                val avcc = FragmentedMp4Writer.annexBToAvcc(raw)
                                val isSync = (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                                pushVideoSample(avcc, info.presentationTimeUs, isSync)
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            progress = true
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                videoEncoderDone = true
                                break
                            }
                        } else {
                            break
                        }
                    }
                }

                // 4. Drain audio decoder -> pcmQueue -> audio encoder (with 5.1->stereo downmix if needed)
                val dec = audioDecoder
                if (hasAudio && !audioPassthrough && dec != null) {
                    if (!audioDecoderDone) {
                        while (pcmQueue.size < 16) {
                            val outIdx = dec.dequeueOutputBuffer(info, 0)
                            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                                val fmt = dec.outputFormat
                                if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    audioSampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                }
                                if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    decodedAudioChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                    audioChannels = decodedAudioChannels.coerceIn(1, 2)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    decodedPcmEncoding = fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                }
                                if (!loggedAudioFmt) {
                                    loggedAudioFmt = true
                                    Log.i(TAG, "AUD_DEC_FORMAT sr=$audioSampleRate srcCh=$decodedAudioChannels dstCh=$audioChannels pcmEnc=$decodedPcmEncoding fmt=$fmt")
                                }
                                ensureAudioEncoder()
                                progress = true
                            } else if (outIdx >= 0) {
                                val decBuf = dec.getOutputBuffer(outIdx)!!
                                if (info.size > 0 && ensureAudioEncoder()) {
                                    decBuf.position(info.offset)
                                    decBuf.limit(info.offset + info.size)
                                    val rawPcm = ByteArray(info.size)
                                    decBuf.get(rawPcm)
                                    val ptsUs = info.presentationTimeUs.coerceAtLeast(0L)
                                    if (!loggedFirstPcm) {
                                        loggedFirstPcm = true
                                        val hex = rawPcm.take(16).joinToString("") { "%02x".format(it) }
                                        Log.i(TAG, "AUD_FIRST_PCM size=${rawPcm.size} ptsUs=$ptsUs pcmEnc=$decodedPcmEncoding srcCh=$decodedAudioChannels hex=$hex")
                                    }
                                    if (decodedPcmEncoding != AudioFormat.ENCODING_PCM_FLOAT && !autoDetectedFloat) {
                                        if (audioRateFirstPtsUs < 0L) {
                                            audioRateFirstPtsUs = ptsUs
                                            audioRateLastPtsUs = ptsUs
                                        } else if (ptsUs > audioRateLastPtsUs) {
                                            audioRateLastPtsUs = ptsUs
                                        }
                                        audioRateCheckBytes += rawPcm.size
                                        val elapsedUs = audioRateLastPtsUs - audioRateFirstPtsUs
                                        if (elapsedUs >= 200_000L && audioSampleRate > 0 && decodedAudioChannels > 0) {
                                            val expected16 = audioSampleRate.toDouble() * 2.0 * decodedAudioChannels * (elapsedUs / 1_000_000.0)
                                            if (audioRateCheckBytes > expected16 * 1.75) {
                                                autoDetectedFloat = true
                                                Log.w(TAG, "AUD_FLOAT_DETECTED bytes=$audioRateCheckBytes expected16=${expected16.toLong()} elapsedUs=$elapsedUs — treating PCM as 32-bit float")
                                            }
                                        }
                                    }
                                    val isFloat = decodedPcmEncoding == AudioFormat.ENCODING_PCM_FLOAT || autoDetectedFloat
                                    val pcm = when {
                                        isFloat -> floatPcmToPcm16(rawPcm, decodedAudioChannels, audioChannels)
                                        decodedAudioChannels > audioChannels -> downmixPcm16(rawPcm, decodedAudioChannels, audioChannels)
                                        else -> rawPcm
                                    }
                                    if (pcm.isNotEmpty()) {
                                        pcmQueue.addLast(PcmChunk(pcm, ptsUs))
                                    }
                                }
                                dec.releaseOutputBuffer(outIdx, false)
                                progress = true
                                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    audioDecoderDone = true
                                    audioEosPending = true
                                    if (audioEncoder == null) audioEncoderDone = true
                                    break
                                }
                            } else {
                                break
                            }
                        }
                    }

                    // Feed pcmQueue into audioEncoder without dropping any bytes
                    val enc = audioEncoder
                    while (enc != null && (pcmQueue.isNotEmpty() || audioEosPending)) {
                        val inIdx = enc.dequeueInputBuffer(0)
                        if (inIdx < 0) break
                        if (pcmQueue.isNotEmpty()) {
                            val encBuf = enc.getInputBuffer(inIdx)!!
                            encBuf.clear()
                            val head = pcmQueue.first()
                            val avail = head.data.size - pcmOffset
                            val frameBytes = (2 * audioChannels).coerceAtLeast(2)
                            val rawCopy = minOf(avail, encBuf.remaining())
                            val toCopy = if (rawCopy >= frameBytes) rawCopy - (rawCopy % frameBytes) else rawCopy
                            val bytesPerSec = (audioSampleRate.toLong() * 2L * audioChannels.toLong()).coerceAtLeast(1L)
                            val chunkPtsUs = head.ptsUs + (pcmOffset.toLong() * 1_000_000L) / bytesPerSec
                            encBuf.put(head.data, pcmOffset, toCopy)
                            pcmOffset += toCopy
                            if (pcmOffset >= head.data.size) {
                                pcmQueue.removeFirst()
                                pcmOffset = 0
                            }
                            enc.queueInputBuffer(inIdx, 0, toCopy, chunkPtsUs, 0)
                            progress = true
                        } else if (audioEosPending) {
                            audioEosPending = false
                            enc.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            progress = true
                            break
                        }
                    }
                }

                // 5. Drain audio encoder -> pendingAudio
                val encOut = audioEncoder
                if (hasAudio && !audioPassthrough && encOut != null && !audioEncoderDone) {
                    while (true) {
                        val outIdx = encOut.dequeueOutputBuffer(info, 0)
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val csd0 = encOut.outputFormat.getByteBuffer("csd-0")
                            if (csd0 != null && csd0.remaining() >= 2) {
                                audioSpecConfig = ByteArray(csd0.remaining()).also { csd0.duplicate().get(it) }
                            }
                            progress = true
                        } else if (outIdx >= 0) {
                            val buf = encOut.getOutputBuffer(outIdx)!!
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0 && info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                if (info.size >= 2) {
                                    audioSpecConfig = ByteArray(info.size).also { buf.get(it) }
                                }
                            } else if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val raw = ByteArray(info.size)
                                buf.get(raw)
                                pushAudioSample(raw, info.presentationTimeUs)
                            }
                            encOut.releaseOutputBuffer(outIdx, false)
                            progress = true
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                audioEncoderDone = true
                                break
                            }
                        } else {
                            break
                        }
                    }
                }

                // Fallback AudioSpecificConfig if audioEncoder hasn't emitted csd-0 yet
                if (hasAudio && audioSpecConfig.isEmpty() && pendingVideo.size > 60) {
                    audioSpecConfig = defaultAacConfig(audioSampleRate, audioChannels)
                }

                flushFragmentIfReady(force = false)

                if (!progress) {
                    Thread.sleep(2)
                }
            }

                Log.i(TAG, "Transcode finished: videoTicks=$totalVideoTicks audioTicks=$totalAudioTicks sps=${avcSps.size} pps=${avcPps.size} hasAudio=$hasAudio aacCfg=${audioSpecConfig.size} writer=${writer != null}")
            finishCopiedSamples()
            flushFragmentIfReady(force = true)
        } finally {
            runCatching { videoDecoder?.stop() }
            runCatching { videoDecoder?.release() }
            runCatching { glBridge?.release() }
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { encoderSurface?.release() }
            runCatching { audioDecoder?.stop() }
            runCatching { audioDecoder?.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Smooth soft limiter preserving quiet dialogue loudness while preventing harsh digital clipping
     * when summing 5.1/7.1 channels. Linear up to ~0.75, then smoothly approaches ±1.0.
     */
    private fun softLimit(x: Float): Float {
        if (x in -0.75f..0.75f) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = (kotlin.math.abs(x) - 0.75f) / 0.25f
        return sign * (0.75f + 0.25f * (excess / (1f + excess))).coerceAtMost(1f)
    }

    /** Converts interleaved 32-bit LE float PCM from [srcCh] to 16-bit LE PCM [dstCh] (1 or 2) with ITU-R downmix. */
    private fun floatPcmToPcm16(pcm: ByteArray, srcCh: Int, dstCh: Int): ByteArray {
        val sampleCount = pcm.size / (4 * srcCh)
        if (sampleCount <= 0) return ByteArray(0)
        val inBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteArray(sampleCount * 2 * dstCh)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        val norm = when {
            srcCh >= 5 -> 0.85f
            srcCh >= 3 -> 0.90f
            else -> 1.0f
        }
        for (i in 0 until sampleCount) {
            val fl = inBuf.getFloat()
            val fr = if (srcCh >= 2) inBuf.getFloat() else fl
            val c = if (srcCh >= 3) inBuf.getFloat() else 0f
            val lfe = if (srcCh >= 4) inBuf.getFloat() else 0f
            val ls = if (srcCh >= 5) inBuf.getFloat() else 0f
            val rs = if (srcCh >= 6) inBuf.getFloat() else 0f
            for (ch in 6 until srcCh) inBuf.getFloat()
            if (dstCh == 1) {
                val mono = softLimit(((fl + fr) * 0.5f + c * 0.707f + (ls + rs) * 0.35f + lfe * 0.1f) * norm)
                outBuf.putShort((mono * 32767f).toInt().toShort())
            } else {
                val l = softLimit((fl + c * 0.707f + ls * 0.707f) * norm)
                val r = softLimit((fr + c * 0.707f + rs * 0.707f) * norm)
                outBuf.putShort((l * 32767f).toInt().toShort())
                outBuf.putShort((r * 32767f).toInt().toShort())
            }
        }
        return out
    }

    /** Downmixes interleaved 16-bit LE PCM from [srcCh] (e.g. 5.1) to [dstCh] (1 or 2) with ITU-R downmix. */
    private fun downmixPcm16(pcm: ByteArray, srcCh: Int, dstCh: Int): ByteArray {
        val sampleCount = pcm.size / (2 * srcCh)
        if (sampleCount <= 0) return ByteArray(0)
        val inBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteArray(sampleCount * 2 * dstCh)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        val norm = when {
            srcCh >= 5 -> 0.85f
            srcCh >= 3 -> 0.90f
            else -> 1.0f
        }
        for (i in 0 until sampleCount) {
            val fl = inBuf.getShort().toFloat() / 32768f
            val fr = if (srcCh >= 2) inBuf.getShort().toFloat() / 32768f else fl
            val c = if (srcCh >= 3) inBuf.getShort().toFloat() / 32768f else 0f
            val lfe = if (srcCh >= 4) inBuf.getShort().toFloat() / 32768f else 0f
            val ls = if (srcCh >= 5) inBuf.getShort().toFloat() / 32768f else 0f
            val rs = if (srcCh >= 6) inBuf.getShort().toFloat() / 32768f else 0f
            for (ch in 6 until srcCh) inBuf.getShort()
            if (dstCh == 1) {
                val mono = softLimit(((fl + fr) * 0.5f + c * 0.707f + (ls + rs) * 0.35f + lfe * 0.1f) * norm)
                outBuf.putShort((mono * 32767f).toInt().toShort())
            } else {
                val l = softLimit((fl + c * 0.707f + ls * 0.707f) * norm)
                val r = softLimit((fr + c * 0.707f + rs * 0.707f) * norm)
                outBuf.putShort((l * 32767f).toInt().toShort())
                outBuf.putShort((r * 32767f).toInt().toShort())
            }
        }
        return out
    }

    private fun stripAdtsIfPresent(packet: ByteArray): ByteArray {
        if (packet.size > 7 && (packet[0].toInt() and 0xFF) == 0xFF && (packet[1].toInt() and 0xF0) == 0xF0) {
            val headerLen = if ((packet[1].toInt() and 0x01) == 0) 9 else 7
            if (packet.size > headerLen) return packet.copyOfRange(headerLen, packet.size)
        }
        return packet
    }

    private fun isSbrAac(asc: ByteArray): Boolean {
        if (asc.isEmpty()) return false
        val objType = (asc[0].toInt() ushr 3) and 0x1F
        return objType == 5 || objType == 29
    }

    private fun defaultAacConfig(sampleRate: Int, channels: Int): ByteArray {
        val freqIdx = when (sampleRate) {
            96000 -> 0; 88200 -> 1; 64000 -> 2; 48000 -> 3; 44100 -> 4; 32000 -> 5
            24000 -> 6; 22050 -> 7; 16000 -> 8; 12000 -> 9; 11025 -> 10; 8000 -> 11
            else -> 4
        }
        val b0 = ((2 shl 3) or (freqIdx shr 1)).toByte() // AAC-LC (2)
        val b1 = (((freqIdx and 1) shl 7) or ((channels and 0x0F) shl 3)).toByte()
        return byteArrayOf(b0, b1)
    }

    /** Caps resolution to [maxHeightCap] (when > 0) preserving aspect ratio and rounding to even numbers, or keeps original dimensions when <= 0. */
    private fun fitDimensions(w: Int, h: Int, maxHeightCap: Int = 0): Pair<Int, Int> {
        var ow = w.coerceAtLeast(16)
        var oh = h.coerceAtLeast(16)
        if (maxHeightCap > 0 && oh > maxHeightCap) {
            val scale = maxHeightCap.toFloat() / oh
            ow = (ow * scale).toInt().coerceAtLeast(16)
            oh = maxHeightCap
        }
        return (ow and 1.inv()) to (oh and 1.inv())
    }

    /**
     * Lock-free-style bounded byte queue connecting the transcode thread to the HTTP response
     * without `PipedInputStream`'s 1-second polling stalls.
     */
    private class FastBytePipe(
        private val maxBufferedBytes: Int,
        private val cancelled: AtomicBoolean,
    ) {
        private val lock = ReentrantLock()
        private val notEmpty = lock.newCondition()
        private val notFull = lock.newCondition()
        private val chunks = ArrayDeque<ByteArray>()
        private var headOffset = 0
        private var bufferedBytes = 0
        private var writeClosed = false
        private var readClosed = false

        val outputStream: OutputStream = object : OutputStream() {
            private val buf = ByteArrayOutputStream(64 * 1024)

            override fun write(b: Int) {
                buf.write(b)
                if (buf.size() >= 64 * 1024) flush()
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (len <= 0) return
                buf.write(b, off, len)
                if (buf.size() >= 64 * 1024) flush()
            }

            override fun flush() {
                if (buf.size() == 0) return
                val data = buf.toByteArray()
                buf.reset()
                enqueue(data)
            }

            override fun close() {
                runCatching { flush() }
                closeWrite()
            }
        }

        val inputStream: InputStream = object : InputStream() {
            override fun read(): Int {
                val one = ByteArray(1)
                val n = read(one, 0, 1)
                return if (n <= 0) -1 else (one[0].toInt() and 0xFF)
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                lock.withLock {
                    while (chunks.isEmpty() && !writeClosed && !readClosed && !cancelled.get()) {
                        notEmpty.await()
                    }
                    if (readClosed || cancelled.get()) return -1
                    if (chunks.isEmpty()) return -1
                    val head = chunks.first()
                    val avail = head.size - headOffset
                    val n = minOf(len, avail)
                    System.arraycopy(head, headOffset, b, off, n)
                    headOffset += n
                    bufferedBytes -= n
                    if (headOffset >= head.size) {
                        chunks.removeFirst()
                        headOffset = 0
                    }
                    notFull.signalAll()
                    return n
                }
            }

            override fun available(): Int = lock.withLock { bufferedBytes }

            override fun close() {
                cancel()
            }
        }

        fun cancel() {
            cancelled.set(true)
            lock.withLock {
                readClosed = true
                chunks.clear()
                bufferedBytes = 0
                notFull.signalAll()
                notEmpty.signalAll()
            }
        }

        private fun enqueue(data: ByteArray) {
            lock.withLock {
                while (bufferedBytes >= maxBufferedBytes && !readClosed && !cancelled.get()) {
                    notFull.await()
                }
                if (readClosed || cancelled.get()) throw IOException("Reader closed")
                chunks.addLast(data)
                bufferedBytes += data.size
                notEmpty.signalAll()
            }
        }

        fun closeWrite() {
            lock.withLock {
                writeClosed = true
                notEmpty.signalAll()
            }
        }
    }
}
