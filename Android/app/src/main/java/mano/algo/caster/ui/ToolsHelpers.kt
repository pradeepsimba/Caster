package mano.algo.caster.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal enum class QrContentType { URL, TEXT }

internal data class QrScanResult(
    val raw: String,
    val type: QrContentType,
    val urlToOpen: String? = null,
)

internal object ToolsHelpers {
    internal const val PREFS_NAME = "caster_tools"
    internal const val KEY_AUTO_OPEN_QR_LINKS = "auto_open_qr_links"

    fun parseQrData(raw: String): QrScanResult {
        val trimmed = raw.trim()
        val url = normalizeSafeWebUrl(trimmed)
        return if (url != null) {
            QrScanResult(raw = trimmed, type = QrContentType.URL, urlToOpen = url)
        } else {
            QrScanResult(raw = trimmed, type = QrContentType.TEXT, urlToOpen = null)
        }
    }

    /**
     * Returns a normalized http/https URL if [text] is a web link safe to auto-open in a browser,
     * or null for plain text, Wi-Fi configs, or non-web schemes (javascript:, file:, intent:, etc.).
     */
    fun normalizeSafeWebUrl(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) ->
                "https://" + trimmed.substring(8)
            trimmed.startsWith("http://", ignoreCase = true) ->
                "http://" + trimmed.substring(7)
            trimmed.startsWith("www.", ignoreCase = true) && trimmed.indexOf('.', 4) > 4 ->
                "https://$trimmed"
            else -> return null
        }
        return runCatching {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host
            if ((scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains('.')) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun measureLanSpeedMbps(baseUrl: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(baseUrl.trimEnd('/') + "/api/speed")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 6_000
            }
            val t0 = System.nanoTime()
            var totalBytes = 0L
            val buf = ByteArray(16_384)
            conn.inputStream.use { inp ->
                while (true) {
                    val r = inp.read(buf)
                    if (r <= 0) break
                    totalBytes += r
                }
            }
            val elapsedSec = ((System.nanoTime() - t0).coerceAtLeast(1L)) / 1_000_000_000.0
            conn.disconnect()
            val mbps = (totalBytes * 8.0) / elapsedSec / 1_000_000.0
            String.format(java.util.Locale.US, "%.1f Mbps (%.1f MB)", mbps, totalBytes / 1_048_576.0)
        }.getOrElse { it.message ?: "Speed test failed" }
    }
}
