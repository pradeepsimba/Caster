package mano.algo.caster.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

internal object ToolsHelpers {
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
