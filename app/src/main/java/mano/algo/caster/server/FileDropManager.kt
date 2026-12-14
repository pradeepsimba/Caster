package mano.algo.caster.server

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

data class UploadRecord(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val fromDevice: String,
    val savedLocation: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Receives files dropped/uploaded from paired browsers into the phone's Downloads/Caster folder.
 */
object FileDropManager {
    private const val MAX_RECENT = 30
    private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9._ -]")

    private val _recent = MutableStateFlow<List<UploadRecord>>(emptyList())
    val recent: StateFlow<List<UploadRecord>> = _recent.asStateFlow()

    fun clearRecent() {
        _recent.value = emptyList()
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = UNSAFE_CHARS.replace(base, "_").trim('.')
        return cleaned.ifEmpty { "upload_${System.currentTimeMillis()}" }.take(120)
    }

    @Throws(IOException::class)
    fun saveUpload(
        context: Context,
        rawFileName: String,
        mimeType: String,
        fromDevice: String,
        input: InputStream,
        expectedBytes: Long,
    ): UploadRecord {
        val safeName = sanitizeFileName(rawFileName)
        var written = 0L
        val location: String

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Caster")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create destination in Downloads/Caster")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    written = copyBounded(input, out, expectedBytes)
                } ?: throw IOException("Could not open output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                location = "Downloads/Caster/$safeName"
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Caster")
            if (!dir.exists() && !dir.mkdirs()) throw IOException("Could not create Downloads/Caster")
            val dest = uniqueFile(dir, safeName)
            dest.outputStream().use { out ->
                written = copyBounded(input, out, expectedBytes)
            }
            location = dest.absolutePath
        }

        val record = UploadRecord(
            id = UUID.randomUUID().toString().take(8),
            fileName = safeName,
            sizeBytes = written,
            fromDevice = fromDevice,
            savedLocation = location,
        )
        _recent.value = (listOf(record) + _recent.value).take(MAX_RECENT)
        return record
    }

    private fun copyBounded(input: InputStream, out: java.io.OutputStream, expectedBytes: Long): Long {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val maxRead = if (expectedBytes > 0L) minOf(buf.size.toLong(), expectedBytes - total).toInt() else buf.size
            if (maxRead <= 0) break
            val n = input.read(buf, 0, maxRead)
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return total
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$i$ext")
            i++
        }
        return candidate
    }
}
