package mano.algo.caster.remote

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mano.algo.caster.tv.LanNetwork
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Unified file entry for WebDAV and FTP browsers. */
data class RemoteFileEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val sizeBytes: Long,
)

/**
 * Pure-Kotlin WebDAV client supporting PROPFIND directory listing, GET, and PUT.
 */
object WebDavClient {
    private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8" ?>
<D:propfind xmlns:D="DAV:">
  <D:prop>
    <D:displayname/>
    <D:resourcetype/>
    <D:getcontentlength/>
  </D:prop>
</D:propfind>"""

    fun baseUrl(profile: ConnectionProfile): String {
        val scheme = if (profile.useHttps) "https" else "http"
        val host = profile.host.trim()
        return "$scheme://$host:${profile.port}"
    }

    fun authHeader(profile: ConnectionProfile): String? {
        if (profile.username.isBlank() && profile.password.isBlank()) return null
        val creds = "${profile.username}:${profile.password}".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.encodeToString(creds, Base64.NO_WRAP)
    }

    private fun encodePath(path: String): String {
        val norm = if (path.startsWith("/")) path else "/$path"
        val trailing = norm.endsWith("/") && norm.length > 1
        val encoded = norm.split('/').filter { it.isNotEmpty() }.joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return if (encoded.isEmpty()) "/" else if (trailing) "/$encoded/" else "/$encoded"
    }

    suspend fun list(profile: ConnectionProfile, path: String): Result<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val normPath = if (path.startsWith("/")) path else "/$path"
            val url = URL(baseUrl(profile) + encodePath(normPath))
            val conn = (LanNetwork.open(url) as HttpURLConnection).apply {
                requestMethod = "PROPFIND"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Depth", "1")
                setRequestProperty("Content-Type", "application/xml; charset=utf-8")
                authHeader(profile)?.let { setRequestProperty("Authorization", it) }
                doOutput = true
            }
            try {
                conn.outputStream.use { it.write(PROPFIND_BODY.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    runCatching { conn.errorStream?.close() }
                    error("WebDAV PROPFIND failed: HTTP $code")
                }
                val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parsePropfind(xml, normPath)
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadText(profile: ConnectionProfile, path: String): Result<String> =
        downloadBytes(profile, path).map { String(it, Charsets.UTF_8) }

    suspend fun downloadBytes(profile: ConnectionProfile, path: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(baseUrl(profile) + encodePath(path))
            val conn = (LanNetwork.open(url) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 12_000
                authHeader(profile)?.let { setRequestProperty("Authorization", it) }
            }
            try {
                if (conn.responseCode !in 200..299) {
                    runCatching { conn.errorStream?.close() }
                    error("HTTP ${conn.responseCode}")
                }
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun uploadText(profile: ConnectionProfile, path: String, content: String): Result<Unit> =
        uploadBytes(profile, path, content.toByteArray(Charsets.UTF_8))

    suspend fun delete(profile: ConnectionProfile, path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(baseUrl(profile) + encodePath(path))
            val conn = (LanNetwork.open(url) as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 8_000
                readTimeout = 10_000
                authHeader(profile)?.let { setRequestProperty("Authorization", it) }
            }
            try {
                if (conn.responseCode !in 200..299) {
                    runCatching { conn.errorStream?.close() }
                    error("HTTP ${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun uploadBytes(profile: ConnectionProfile, path: String, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(baseUrl(profile) + encodePath(path))
            val conn = (LanNetwork.open(url) as HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 8_000
                readTimeout = 12_000
                doOutput = true
                authHeader(profile)?.let { setRequestProperty("Authorization", it) }
            }
            try {
                conn.outputStream.use { it.write(bytes) }
                if (conn.responseCode !in 200..299) {
                    runCatching { conn.errorStream?.close() }
                    error("HTTP ${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun parsePropfind(xml: String, currentPath: String): List<RemoteFileEntry> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val entries = mutableListOf<RemoteFileEntry>()
        var inResponse = false
        var href = ""
        var displayName = ""
        var isDir = false
        var size = 0L
        var currentTag = ""

        val cleanCurrent = currentPath.trimEnd('/')
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase()
                    currentTag = name
                    if (name == "response") {
                        inResponse = true
                        href = ""
                        displayName = ""
                        isDir = false
                        size = 0L
                    } else if (inResponse && name == "collection") {
                        isDir = true
                    }
                }
                XmlPullParser.TEXT -> if (inResponse) {
                    val txt = parser.text.orEmpty().trim()
                    if (txt.isNotEmpty()) {
                        when (currentTag) {
                            "href" -> href = txt
                            "displayname" -> displayName = txt
                            "getcontentlength" -> size = txt.toLongOrNull() ?: 0L
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.lowercase() == "response" && inResponse) {
                        inResponse = false
                        val decodedPath = runCatching {
                            java.net.URI(href).path ?: href
                        }.getOrDefault(href).trimEnd('/')
                        if (decodedPath.isNotEmpty() && decodedPath != cleanCurrent) {
                            val name = displayName.ifBlank { decodedPath.substringAfterLast('/') }
                            if (name.isNotBlank()) {
                                entries.add(
                                    RemoteFileEntry(
                                        name = name,
                                        path = if (isDir) "$decodedPath/" else decodedPath,
                                        isDir = isDir,
                                        sizeBytes = size,
                                    ),
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return entries.sortedWith(compareByDescending<RemoteFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }
}
