package mano.algo.caster.server

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

/** Looks for `name.srt` / `name.vtt` beside a video or extracts embedded subtitle tracks via [MediaExtractor]. */
object SubtitleFinder {
    private val EXTENSIONS = setOf("srt", "vtt")
    private const val MAX_BYTES = 2L * 1024 * 1024
    private val SRT_TIMESTAMP = Regex("""(\d{2}:\d{2}:\d{2}),(\d{3})""")

    /** Best effort: newer Android hides other apps' non-media files, so this works mainly on older phones and for files the app can read. */
    fun find(context: Context, video: Uri): File? = runCatching {
        val path = context.contentResolver.query(video, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: return@runCatching null
        val file = File(path)
        val base = file.nameWithoutExtension
        file.parentFile?.listFiles()
            ?.filter { it.isFile && it.name.startsWith("$base.") && it.extension.lowercase() in EXTENSIONS && it.length() < MAX_BYTES }
            ?.minByOrNull { it.name.length }
    }.getOrNull()

    fun toVtt(raw: String): String {
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n")
        return if (text.trimStart().startsWith("WEBVTT")) text else "WEBVTT\n\n" + SRT_TIMESTAMP.replace(text, "$1.$2")
    }

    fun vtt(context: Context, video: Uri): String? = find(context, video)?.let { runCatching { toVtt(it.readText()) }.getOrNull() }

    /** Fast check for whether [video] has an embedded text/SRT/WebVTT subtitle track (reads headers only). */
    fun hasEmbeddedSubtitle(context: Context, video: Uri): Boolean = runCatching {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, video, null)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("text/") || mime == "application/x-subrip") return@runCatching true
            }
            false
        } finally {
            runCatching { extractor.release() }
        }
    }.getOrDefault(false)

    /** Finds and extracts the first embedded subtitle track in [video], if any. */
    fun firstEmbeddedVtt(context: Context, video: Uri): String? = runCatching {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, video, null)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("text/") || mime == "application/x-subrip") {
                    return@runCatching extractEmbeddedVtt(context, video, i)
                }
            }
            null
        } finally {
            runCatching { extractor.release() }
        }
    }.getOrNull()

    /** Extracts an embedded text/SRT/WebVTT track at [trackIndex] into WebVTT format. */
    fun extractEmbeddedVtt(context: Context, video: Uri, trackIndex: Int): String? = runCatching {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, video, null)
            if (trackIndex !in 0 until extractor.trackCount) return@runCatching null
            val fmt = extractor.getTrackFormat(trackIndex)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return@runCatching null
            if (!mime.startsWith("text/") && mime != "application/x-subrip") return@runCatching null
            extractor.selectTrack(trackIndex)
            val maxInput = runCatching { fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
            val buf = ByteBuffer.allocate(maxOf(64 * 1024, maxInput))
            val sb = StringBuilder("WEBVTT\n\n")
            var cueCount = 0
            while (cueCount < 10_000) {
                buf.clear()
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) break
                val startUs = extractor.sampleTime.coerceAtLeast(0L)
                val endUs = startUs + 2_500_000L
                val bytes = ByteArray(size)
                buf.get(bytes)
                val text = String(bytes, Charsets.UTF_8).trim()
                if (text.isNotEmpty()) {
                    sb.append(formatVttTime(startUs)).append(" --> ").append(formatVttTime(endUs)).append('\n')
                    sb.append(text).append("\n\n")
                    cueCount++
                }
                extractor.advance()
            }
            if (cueCount > 0) sb.toString() else null
        } finally {
            runCatching { extractor.release() }
        }
    }.getOrNull()

    private fun formatVttTime(us: Long): String {
        val totalMs = us / 1000L
        val ms = totalMs % 1000L
        val s = (totalMs / 1000L) % 60L
        val m = (totalMs / 60_000L) % 60L
        val h = totalMs / 3_600_000L
        return "%02d:%02d:%02d.%03d".format(h, m, s, ms)
    }
}
