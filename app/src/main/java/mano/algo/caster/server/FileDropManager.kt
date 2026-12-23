package mano.algo.caster.server

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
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
    val contentUri: String? = null,
    val mimeType: String = "application/octet-stream",
)

/**
 * Receives files dropped/uploaded from paired browsers into the phone's Downloads/Caster folder.
 */
object FileDropManager {
    private const val MAX_RECENT = 30
    private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9._ -]")

    private val _recent = MutableStateFlow<List<UploadRecord>>(emptyList())
    val recent: StateFlow<List<UploadRecord>> = _recent.asStateFlow()

    @Volatile
    private var loaded = false

    @Volatile
    private var cleared = false

    suspend fun deleteUpload(context: Context, record: UploadRecord): Boolean {
        val deletedFromStorage = withContext(Dispatchers.IO) {
            runCatching {
                val uriStr = record.contentUri
                if (!uriStr.isNullOrBlank()) {
                    val uri = Uri.parse(uriStr)
                    when (uri.scheme) {
                        "content" -> context.contentResolver.delete(uri, null, null) > 0
                        "file" -> uri.path?.let { File(it).delete() } ?: false
                        else -> false
                    }
                } else {
                    File(record.savedLocation).let { !it.exists() || it.delete() }
                }
            }.getOrDefault(false)
        }
        _recent.value = _recent.value.filterNot { it.id == record.id }
        return deletedFromStorage
    }

    suspend fun ensureLoaded(context: Context, force: Boolean = false) {
        if (cleared || (loaded && !force)) return
        val scanned = withContext(Dispatchers.IO) { scanSavedUploads(context) }
        if (cleared) return
        loaded = true
        val existing = _recent.value
        val seen = HashSet<Pair<String, Long>>()
        val merged = ArrayList<UploadRecord>(existing.size + scanned.size)
        for (item in existing + scanned) {
            if (seen.add(item.fileName to item.sizeBytes)) {
                merged.add(item)
            }
        }
        _recent.value = merged.sortedByDescending { it.timestampMs }.take(MAX_RECENT)
    }

    private fun scanSavedUploads(context: Context): List<UploadRecord> {
        val out = ArrayList<UploadRecord>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uris = listOf(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            )
            for (table in uris) {
                runCatching { out.addAll(queryMediaStore(context, table)) }
            }
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Caster")
        runCatching {
            dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                out.add(
                    UploadRecord(
                        id = "fs_${file.name.hashCode()}",
                        fileName = file.name,
                        sizeBytes = file.length(),
                        fromDevice = "Saved upload",
                        savedLocation = file.absolutePath,
                        timestampMs = file.lastModified(),
                        contentUri = Uri.fromFile(file).toString(),
                        mimeType = guessMime(file.name),
                    ),
                )
            }
        }
        return out
    }

    private fun queryMediaStore(context: Context, table: Uri): List<UploadRecord> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.RELATIVE_PATH,
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("Download/Caster%", "Downloads/Caster%")
        val sort = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val results = ArrayList<UploadRecord>()
        context.contentResolver.query(table, projection, selection, args, sort)?.use { c ->
            val idIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mimeIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val modIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val pathIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            while (c.moveToNext() && results.size < MAX_RECENT) {
                val rowId = c.getLong(idIdx)
                val name = c.getString(nameIdx) ?: continue
                val size = c.getLong(sizeIdx)
                val mime = c.getString(mimeIdx)?.takeIf { it.isNotBlank() } ?: guessMime(name)
                val modSec = c.getLong(modIdx)
                val relPath = c.getString(pathIdx).orEmpty().trimEnd('/')
                results.add(
                    UploadRecord(
                        id = "ms_${rowId}",
                        fileName = name,
                        sizeBytes = size,
                        fromDevice = "Saved upload",
                        savedLocation = if (relPath.isNotEmpty()) "$relPath/$name" else "Downloads/Caster/$name",
                        timestampMs = modSec * 1000L,
                        contentUri = ContentUris.withAppendedId(table, rowId).toString(),
                        mimeType = mime,
                    ),
                )
            }
        }
        return results
    }

    private fun guessMime(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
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
        val normalizedMime = mimeType.ifBlank { "application/octet-stream" }
        var written = 0L
        val location: String
        val savedUri: String?

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, normalizedMime)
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
                savedUri = uri.toString()
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Caster")
            if (!dir.exists() && !dir.mkdirs()) throw IOException("Could not create Downloads/Caster")
            val dest = uniqueFile(dir, safeName)
            try {
                dest.outputStream().use { out ->
                    written = copyBounded(input, out, expectedBytes)
                }
            } catch (e: Throwable) {
                dest.delete()
                throw e
            }
            location = dest.absolutePath
            savedUri = android.net.Uri.fromFile(dest).toString()
        }

        val record = UploadRecord(
            id = UUID.randomUUID().toString().take(8),
            fileName = safeName,
            sizeBytes = written,
            fromDevice = fromDevice,
            savedLocation = location,
            contentUri = savedUri,
            mimeType = normalizedMime,
        )
        cleared = false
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
        if (expectedBytes > 0L && total < expectedBytes) throw IOException("Upload was cut off at $total of $expectedBytes bytes")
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
