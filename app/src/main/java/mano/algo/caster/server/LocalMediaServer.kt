package mano.algo.caster.server

import android.content.ContentUris
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Log
import android.util.Size
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Embedded HTTP server for the phone's gallery.
 *
 *  GET  /                    the web UI (bundled asset `index.html`)
 *  GET  /api/ping            identifies the device (no auth)
 *  POST /api/pair/request    asks to connect -> {"id","code","expiresInMs"}; the phone owner approves it
 *  GET  /api/pair/status?id= -> {"status":"pending|approved|denied|expired","token"?}
 *  GET  /api/videos?t=       gallery listing                  (token)
 *  GET  /api/thumb/{id}?t=   JPEG thumbnail (Android 10+)     (token)
 *  GET  /api/info/{id}?t=    codecs and size of a video, so the page can warn about unsupported formats (token)
 *  GET  /video/{id}?t=       the video, with 206 range support (token)
 *  GET  /api/list?k=v|a|i    videos, music or photos (music and photos only when the owner enabled them) (token)
 *  GET  /api/sub/{id}?t=     WebVTT subtitles found next to the video file (token)
 *  GET  /api/remote?t=&...   page state in, queued phone-remote commands out (token)
 *
 * NanoHTTPD invokes [serve] on one worker thread per connection; this class holds no mutable state.
 */
class LocalMediaServer(
    context: Context,
    hostname: String,
    port: Int,
) : NanoHTTPD(hostname, port) {

    private val appContext = context.applicationContext

    init {
        // Reused worker threads instead of one new thread per connection: a TV opens many short requests.
        setAsyncRunner(PoolRunner())
        // Small writes (the answer's header, the last piece of a range) go out at once instead of waiting to be joined (Nagle),
        // so a player asking for many ranges is not held up. (The send buffer is left to the system: setting it by hand would
        // turn off its automatic sizing.)
        setServerSocketFactory {
            object : java.net.ServerSocket() {
                override fun accept(): java.net.Socket = super.accept().also { socket ->
                    runCatching {
                        socket.tcpNoDelay = true
                        socket.soTimeout = SOCKET_READ_TIMEOUT_MS
                    }
                }
            }
        }
    }
    private val indexHtml: String by lazy {
        appContext.assets.open("index.html").bufferedReader().use { it.readText() }
    }
    private val casterCss: String by lazy {
        appContext.assets.open("caster.css").bufferedReader().use { it.readText() }
    }
    private val casterJs: String by lazy {
        appContext.assets.open("caster.js").bufferedReader().use { it.readText() }
    }
    private val manifestJson: String by lazy {
        appContext.assets.open("manifest.webmanifest").bufferedReader().use { it.readText() }
    }
    private val swJs: String by lazy {
        appContext.assets.open("sw.js").bufferedReader().use { it.readText() }
    }

    override fun useGzipWhenAccepted(r: Response): Boolean =
        r.mimeType?.startsWith("text/event-stream") != true && super.useGzipWhenAccepted(r)

    override fun serve(session: IHTTPSession): Response = try {
        withCors(route(session))
    } catch (e: OutOfMemoryError) {
        // A request that needs more memory than is free must not take the whole app (and every stream) down with it.
        thumbCache.evictAll()
        infoCache.evictAll()
        Log.e(TAG, "Out of memory serving ${session.uri}", e)
        withCors(error(Response.Status.INTERNAL_ERROR, "out_of_memory"))
    } catch (e: Exception) {
        Log.e(TAG, "Request failed: ${session.uri}", e)
        withCors(error(Response.Status.INTERNAL_ERROR, "server_error"))
    }

    private fun route(session: IHTTPSession): Response {
        val path = session.uri
        val method = session.method

        if (method == Method.OPTIONS) {
            // 200 rather than 204: NanoHTTPD always adds Content-Length, which Chrome rejects on a 204.
            return newFixedLengthResponse(Response.Status.OK, MIME_PLAINTEXT, "").apply {
                addHeader("Access-Control-Allow-Methods", "GET, HEAD, POST, OPTIONS")
                addHeader("Access-Control-Allow-Headers", "Range, Content-Type, Authorization, X-Caster-Key")
                addHeader("Access-Control-Allow-Private-Network", "true")
                addHeader("Access-Control-Max-Age", "600")
            }
        }
        if (path == "/api/pair/request") {
            return if (method == Method.POST) pairRequest(session) else error(Response.Status.METHOD_NOT_ALLOWED, "method_not_allowed")
        }
        if (path == "/api/pair/disconnect") {
            return if (method == Method.POST) pairDisconnect(session) else error(Response.Status.METHOD_NOT_ALLOWED, "method_not_allowed")
        }
        if (path == "/upnp/control/cds") {
            if (method != Method.POST && method != Method.GET) return error(Response.Status.METHOD_NOT_ALLOWED, "method_not_allowed")
            if (method == Method.POST) {
                tooLargeUnauthenticatedBody(session)?.let { return it }
                runCatching { session.parseBody(HashMap()) }
            }
            return LocalMediaUpnpRoutes.controlContentDirectory(appContext, session)
        }
        if (path == "/upnp/control/cm") {
            if (method != Method.POST && method != Method.GET) return error(Response.Status.METHOD_NOT_ALLOWED, "method_not_allowed")
            if (method == Method.POST) {
                tooLargeUnauthenticatedBody(session)?.let { return it }
                runCatching { session.parseBody(HashMap()) }
            }
            return LocalMediaUpnpRoutes.controlConnectionManager()
        }
        val isPostRoute = path in POST_ROUTES
        if (method != Method.GET && method != Method.HEAD && !(method == Method.POST && isPostRoute)) {
            return error(Response.Status.METHOD_NOT_ALLOWED, "method_not_allowed")
        }

        when (path) {
            "/", "/index.html" -> return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", indexHtml)
            "/caster.css" -> return newFixedLengthResponse(Response.Status.OK, "text/css; charset=utf-8", casterCss)
            "/caster.js" -> return newFixedLengthResponse(Response.Status.OK, "application/javascript; charset=utf-8", casterJs)
            "/manifest.webmanifest" -> return newFixedLengthResponse(Response.Status.OK, "application/manifest+json; charset=utf-8", manifestJson)
            "/sw.js" -> return newFixedLengthResponse(Response.Status.OK, "application/javascript; charset=utf-8", swJs)
            "/favicon.ico" -> return error(Response.Status.NOT_FOUND, "not_found") // not behind the token, so no 401 noise
            "/api/ping" -> return json(
                JSONObject().put("app", "caster").put("name", Build.MODEL ?: "Android").put("id", ShareSettings.instanceId)
                    .put("pw", ShareSettings.state.value.password.isNotEmpty()),
            )
            "/api/pair/status" -> return pairStatus(session.parameters["id"]?.firstOrNull().orEmpty())
            "/api/pc-remote/ping" -> return json(
                JSONObject().put("app", "caster").put("name", Build.MODEL ?: "Android").put("pcRemote", true),
            )
            "/api/pc-remote/pair" -> return pcRemotePair(session)
            "/api/pc-remote/pair/status" -> return pcRemotePairStatus(session)
            "/api/pc-remote/pair/code" -> return pcRemotePairCode(session)
            "/api/speed" -> return speedChunk()
            "/upnp/desc.xml" -> return LocalMediaUpnpRoutes.deviceDescription()
            "/upnp/cds.xml" -> return LocalMediaUpnpRoutes.contentDirectoryScpd()
            "/upnp/cm.xml" -> return LocalMediaUpnpRoutes.connectionManagerScpd()
        }

        val isUpnpVideo = path.startsWith("/video/") && session.parameters["upnp"]?.firstOrNull() == "1"
        val pcKey = LocalMediaAuth.extractPcKey(session)
        val isPcRemote = path in PC_REMOTE_ROUTES &&
            mano.algo.caster.remote.PcWifiFileBridge.isValidKey(appContext, pcKey)
        val token = LocalMediaAuth.extractToken(session)
        if (!isUpnpVideo && !isPcRemote && !PairingManager.isValid(token)) {
            return error(Response.Status.UNAUTHORIZED, "unauthorized")
        }
        val kind = session.parameters["k"]?.firstOrNull() ?: "v"
        val query = session.parameters["q"]?.firstOrNull()
        val sort = session.parameters["sort"]?.firstOrNull()
        val bandwidthKbps = PairingManager.bandwidthLimitForToken(token)
        return when {
            path == "/api/videos" -> listMedia("v", token, query, sort)
            path == "/api/list" -> listMedia(kind, token, query, sort)
            path == "/api/remote" -> remote(session)
            path == "/api/remote/stream" -> remoteStream(session)
            path == "/api/pc-remote/events" -> pcRemoteEvents(session)
            path == "/api/pc-remote/audio" -> {
                val pcm = mano.algo.caster.remote.PcMicStreamer.drainPcm()
                newFixedLengthResponse(Response.Status.OK, "application/octet-stream", java.io.ByteArrayInputStream(pcm), pcm.size.toLong())
                    .apply { addHeader("Cache-Control", "no-store") }
            }
            path == "/api/pc-remote/screen" -> {
                if (session.method == Method.POST) {
                    val len = session.headers["content-length"]?.trim()?.toIntOrNull() ?: 0
                    if (len in 1..2_000_000) {
                        val buf = ByteArray(len)
                        var read = 0
                        while (read < len) {
                            val r = session.inputStream.read(buf, read, len - read)
                            if (r <= 0) break
                            read += r
                        }
                        if (read > 0) mano.algo.caster.remote.PcReverseStream.pushScreenJpeg(buf.copyOf(read))
                    }
                    jsonText("""{"active":${mano.algo.caster.remote.PcReverseStream.screenActive.value}}""")
                } else {
                    jsonText("""{"active":${mano.algo.caster.remote.PcReverseStream.screenActive.value}}""")
                }
            }
            path == "/api/pc-remote/pc-audio" -> {
                if (session.method == Method.POST) {
                    val len = session.headers["content-length"]?.trim()?.toIntOrNull() ?: 0
                    if (len in 1..256_000) {
                        val buf = ByteArray(len)
                        var read = 0
                        while (read < len) {
                            val r = session.inputStream.read(buf, read, len - read)
                            if (r <= 0) break
                            read += r
                        }
                        if (read > 0) mano.algo.caster.remote.PcReverseStream.pushPcPcm(buf.copyOf(read))
                    }
                }
                jsonText("""{"active":${mano.algo.caster.remote.PcReverseStream.audioActive.value}}""")
            }
            path == "/api/resume" -> resumeList(token)
            path == "/api/playlists" -> playlists(session)
            path == "/api/party" -> jsonText(WatchPartyManager.state.value.toJson().toString())
            path == "/api/party/sync" -> partySync(session, token)
            path == "/api/clipboard" -> handleClipboard(session, token)
            path == "/api/relay" -> handleRelay(session)
            path == "/api/mirror/status" -> jsonText("""{"active":${LiveMirrorServer.active.value}}""")
            path == "/mirror" -> serveMirrorPage(token)
            path == "/api/upload" -> handleUpload(session, token)
            path == "/api/zip" -> serveZip(session, token, kind)
            path == "/api/live.mp4" -> {
                if (!LiveMirrorServer.active.value) return error(Response.Status.NOT_FOUND, "mirror_off")
                val stream = LiveMirrorServer.openMp4Stream { PairingManager.isValid(token) && LiveMirrorServer.active.value }
                newChunkedResponse(Response.Status.OK, "video/mp4", stream)
                    .apply { addHeader("Cache-Control", "no-store") }
            }
            path == "/api/live.mjpeg" -> {
                if (!LiveMirrorServer.active.value) return error(Response.Status.NOT_FOUND, "mirror_off")
                val stream = LiveMirrorServer.openMjpegStream { PairingManager.isValid(token) && LiveMirrorServer.active.value }
                newChunkedResponse(Response.Status.OK, "multipart/x-mixed-replace; boundary=${LiveMirrorServer.BOUNDARY}", stream)
                    .apply { addHeader("Cache-Control", "no-store") }
            }
            path.startsWith("/api/thumb/") -> thumbnail(mediaUri(path.removePrefix("/api/thumb/"), kind, token), kind)
            path.startsWith("/api/info/") -> videoInfo(mediaUri(path.removePrefix("/api/info/"), "v", token))
            path.startsWith("/api/sub/") -> subtitles(mediaUri(path.removePrefix("/api/sub/"), "v", token), session.parameters["track"]?.firstOrNull()?.toIntOrNull())
            path.startsWith("/video/") -> {
                val id = path.removePrefix("/video/").substringBefore('/').toLongOrNull() ?: -1L
                val uri = if (isUpnpVideo) {
                    if (id < 0) return error(Response.Status.NOT_FOUND, "not_found")
                    if (!ShareSettings.isAllowed(id)) return error(Response.Status.FORBIDDEN, "not_allowed")
                    ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                } else {
                    mediaUri(path.removePrefix("/video/"), kind, token) ?: return error(Response.Status.NOT_FOUND, "not_found")
                }
                val isDownload = session.parameters["download"]?.firstOrNull() == "1"
                if (isDownload && !ShareSettings.state.value.allowDownload) {
                    return error(Response.Status.FORBIDDEN, "downloads_disabled")
                }
                val maxHeight = session.parameters["q"]?.firstOrNull()?.toIntOrNull() ?: 0
                val audioTrackIdx = session.parameters["audio"]?.firstOrNull()?.toIntOrNull() ?: -1
                val isTranscode = !isDownload && kind == "v" && (session.parameters["transcode"]?.firstOrNull() == "1" || maxHeight > 0 || audioTrackIdx >= 0)
                if (method == Method.GET && kind == "v") recordWatching(token, uri)
                val stillAllowed = {
                    if (isUpnpVideo) ShareSettings.isAllowed(id)
                    else PairingManager.isValid(token) && when (kind) {
                        "v" -> isWebVideoAllowed(token, id)
                        "i" -> isWebPhotoAllowed(token, id)
                        "a" -> isWebMusicAllowed(token, id)
                        else -> false
                    }
                }
                if (isTranscode) {
                    val startSec = session.parameters["start"]?.firstOrNull()?.toLongOrNull() ?: 0L
                    val sessionKey = (token ?: session.remoteIpAddress ?: "anon") + ":" + id
                    if (method == Method.HEAD) {
                        return newFixedLengthResponse(Response.Status.OK, "video/mp4", "")
                            .apply { addHeader("Cache-Control", "no-store") }
                    }
                    val rawStream = VideoTranscoder.openStream(appContext, uri, startSec, sessionKey, stillAllowed, maxHeight, audioTrackIdx)
                    val stream = if (bandwidthKbps > 0) ThrottledInputStream(rawStream, bandwidthKbps) else rawStream
                    return newChunkedResponse(Response.Status.OK, "video/mp4", stream)
                        .apply { addHeader("Cache-Control", "no-store") }
                }
                serveVideo(uri, session.headers["range"], head = method == Method.HEAD, isDownload = isDownload, bandwidthKbps = bandwidthKbps, stillAllowed = stillAllowed)
            }
            else -> error(Response.Status.NOT_FOUND, "not_found")
        }
    }

    // ---- pairing -------------------------------------------------------------------------------------

    /** Routes that need no token can be hit by anyone on the network: a big body is refused, never read (NanoHTTPD would spool it to disk). */
    private fun tooLargeUnauthenticatedBody(session: IHTTPSession): Response? {
        val declared = session.headers["content-length"]?.trim()?.toLongOrNull() ?: 0L
        return if (declared > MAX_UNAUTH_BODY) error(PAYLOAD_TOO_LARGE, "too_large").also { it.closeConnection(true) } else null
    }

    private fun serveMirrorPage(token: String?): Response {
        val safeToken = token.orEmpty()
        val html = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Caster Live Mirror</title>
<style>html,body{margin:0;height:100%;background:#07090e;color:#e5e7eb;font-family:system-ui,sans-serif;display:flex;align-items:center;justify-content:center;overflow:hidden}
img,video{max-width:100vw;max-height:100vh;object-fit:contain;display:block}
.msg{position:fixed;bottom:16px;left:50%;transform:translateX(-50%);background:rgba(15,23,42,.85);padding:8px 16px;border-radius:999px;font-size:13px;border:1px solid rgba(255,255,255,.12)}</style>
</head><body>
<video id="vid" autoplay playsinline hidden></video>
<img id="v" src="/api/live.mjpeg?t=${safeToken}" alt="Live Mirror"/>
<div id="s" class="msg">Live Mirror</div>
<script>
const vid=document.getElementById('vid'),img=document.getElementById('v'),s=document.getElementById('s');
vid.src='/api/live.mp4?t=${safeToken}';
vid.onplaying=()=>{img.hidden=true;vid.hidden=false;s.style.display='none'};
vid.onerror=()=>{vid.hidden=true;img.hidden=false};
img.onload=()=>{if(vid.hidden)s.style.display='none'};
img.onerror=()=>{if(vid.hidden){s.style.display='block';s.textContent='Waiting for Live Mirror…';setTimeout(()=>{img.src='/api/live.mjpeg?t=${safeToken}&r='+Date.now()},1500)}};
</script></body></html>"""
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
            .apply { addHeader("Cache-Control", "no-store") }
    }

    private fun handleClipboard(session: IHTTPSession, token: String?): Response {
        if (session.method == Method.POST) {
            val files = HashMap<String, String>()
            runCatching { session.parseBody(files) }
            val text = session.parameters["text"]?.firstOrNull()
                ?: files["postData"]?.let { runCatching { org.json.JSONObject(it).optString("text", "") }.getOrDefault("") }
                ?: ""
            if (text.isNotBlank()) {
                val source = if (PairingManager.isValid(token)) "Browser" else "PC App"
                ClipboardSync.push(text, source)
            }
            return jsonText("""{"ok":true}""")
        }
        val entry = ClipboardSync.latest.value
        val obj = org.json.JSONObject().apply {
            put("text", entry?.text ?: "")
            put("source", entry?.source ?: "")
            put("ts", entry?.timestampMs ?: 0L)
        }
        return jsonText(obj.toString())
    }

    private fun handleRelay(session: IHTTPSession): Response {
        val rawUrl = session.parameters["url"]?.firstOrNull()?.trim()
            ?: return error(Response.Status.BAD_REQUEST, "missing_url")
        if (!rawUrl.startsWith("http://", ignoreCase = true) && !rawUrl.startsWith("https://", ignoreCase = true)) {
            return error(Response.Status.BAD_REQUEST, "unsupported_scheme")
        }
        var conn: java.net.HttpURLConnection? = null
        return try {
            val c = (java.net.URL(rawUrl).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                session.headers["range"]?.let { setRequestProperty("Range", it) }
                session.parameters["auth"]?.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                    setRequestProperty("Authorization", it)
                }
            }
            conn = c
            val code = c.responseCode
            val status = when (code) {
                206 -> Response.Status.PARTIAL_CONTENT
                in 200..299 -> Response.Status.OK
                else -> {
                    c.disconnect()
                    return error(Response.Status.BAD_REQUEST, "upstream_$code")
                }
            }
            val mime = c.contentType?.substringBefore(';')?.trim()?.ifBlank { null } ?: "video/mp4"
            val len = c.contentLengthLong
            val stream = object : java.io.FilterInputStream(c.inputStream) {
                override fun close() {
                    try {
                        super.close()
                    } finally {
                        c.disconnect()
                    }
                }
            }
            val resp = if (len > 0) {
                newFixedLengthResponse(status, mime, stream, len)
            } else {
                newChunkedResponse(status, mime, stream)
            }
            c.getHeaderField("Content-Range")?.let { resp.addHeader("Content-Range", it) }
            resp.addHeader("Accept-Ranges", "bytes")
            resp
        } catch (e: Exception) {
            conn?.disconnect()
            error(Response.Status.INTERNAL_ERROR, e.message ?: "relay_failed")
        }
    }

    private fun pairRequest(session: IHTTPSession): Response {
        // This needs no token, so anyone on the network can send it: a big body is refused, never read.
        val declared = session.headers["content-length"]?.trim()?.toLongOrNull() ?: 0L
        if (declared > MAX_PAIR_BODY) return error(PAYLOAD_TOO_LARGE, "too_large").also { it.closeConnection(true) }
        runCatching { session.parseBody(HashMap()) } // drain any body so a kept-alive connection stays in sync
        // Check the sharing password before even creating a pairing request.
        val pw = ShareSettings.state.value.password
        if (pw.isNotEmpty() && session.parameters["pw"]?.firstOrNull().orEmpty() != pw) {
            return error(Response.Status.UNAUTHORIZED, "wrong_password")
        }
        // The page sends the random id it keeps for itself (letters and digits only), so screens with the same name stay apart.
        val clientId = session.parameters["cid"]?.firstOrNull()?.takeIf { CLIENT_ID_REGEX.matches(it) }.orEmpty()
        return when (val result = PairingManager.request(describeClient(session.headers["user-agent"]), session.remoteIpAddress.orEmpty(), clientId)) {
            is RequestResult.Created -> json(
                JSONObject()
                    .put("id", result.request.id)
                    .put("code", result.request.code)
                    .put("expiresInMs", result.ttlMs),
            )
            RequestResult.Busy -> error(TOO_MANY_REQUESTS, "busy")
        }
    }

    private fun pairStatus(id: String): Response {
        val body = JSONObject()
        var approvedToken: String? = null
        when (val status = PairingManager.status(id)) {
            PairStatus.Pending -> body.put("status", "pending")
            is PairStatus.Approved -> {
                approvedToken = status.token
                body.put("status", "approved").put("token", status.token)
                    .put("allow_download", ShareSettings.state.value.allowDownload)
            }
            PairStatus.Denied -> body.put("status", "denied")
            PairStatus.Expired -> body.put("status", "expired")
            PairStatus.Unknown -> return error(Response.Status.NOT_FOUND, "unknown_request")
        }
        return json(body).also { res ->
            if (approvedToken != null) {
                LocalMediaAuth.attachTokenCookie(res, approvedToken, secure = ShareSettings.state.value.useHttps)
            }
        }
    }

    private fun pairDisconnect(session: IHTTPSession): Response {
        val token = LocalMediaAuth.extractToken(session)
        if (token != null) {
            PairingManager.revokeByToken(token)
        }
        return json(JSONObject().put("status", "disconnected"))
    }

    /** A short human label for the approval prompt, e.g. "Fire TV" or "Windows PC (Chrome)". */
    private fun describeClient(userAgent: String?): String {
        val ua = userAgent.orEmpty()
        val device = when {
            "AFT" in ua || "Amazon" in ua -> "Fire TV"
            "SMART-TV" in ua || "Tizen" in ua || "Web0S" in ua -> "Smart TV"
            "Android" in ua -> "Android device"
            "iPhone" in ua || "iPad" in ua -> "iPhone/iPad"
            "Windows" in ua -> "Windows PC"
            "Macintosh" in ua -> "Mac"
            "Linux" in ua -> "Linux PC"
            else -> "A device"
        }
        val browser = when {
            "Edg/" in ua -> "Edge"
            "Firefox" in ua -> "Firefox"
            "Silk" in ua -> "Silk"
            "Chrome" in ua -> "Chrome"
            "Safari" in ua -> "Safari"
            else -> null
        }
        return if (browser != null) "$device ($browser)" else device
    }

    // ---- speed test ----------------------------------------------------------------------------------

    /** Serves 4 MB of zero bytes so the caller can measure the LAN throughput to this phone without holding a 4 MB buffer in RAM. */
    private fun speedChunk(): Response =
        newFixedLengthResponse(Response.Status.OK, "application/octet-stream", ZeroInputStream(SPEED_TEST_BYTES), SPEED_TEST_BYTES)
            .apply { addHeader("Cache-Control", "no-store") }

    private class ZeroInputStream(private var remaining: Long) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            remaining--
            return 0
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val count = minOf(len.toLong(), remaining).toInt()
            b.fill(0, off, off + count)
            remaining -= count
            return count
        }

        override fun available(): Int = remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    // ---- gallery -------------------------------------------------------------------------------------

    private fun tableFor(kind: String): Uri? = when (kind) {
        "v" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        "a" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        "i" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        else -> null
    }

    /** Lists videos ("v"), music ("a") or photos ("i"). */
    private fun listMedia(kind: String, token: String?, query: String? = null, sort: String? = null): Response {
        val table = tableFor(kind) ?: return error(Response.Status.NOT_FOUND, "not_found")
        if (kind != "v" && !extrasAllowed(token, kind)) return error(Response.Status.FORBIDDEN, "extras_off")
        val items = JSONArray()
        val limit = if (kind == "v") MAX_LISTED else MAX_LISTED * 3   // phones hold far more photos than videos
        var truncated = false // more than the limit exist: the page says so instead of silently missing the older ones
        val filterQuery = query?.trim()?.lowercase()?.ifEmpty { null }
        try {
            val folderColumn = when (kind) {
                "v" -> MediaStore.Video.Media.BUCKET_DISPLAY_NAME
                "i" -> MediaStore.Images.Media.BUCKET_DISPLAY_NAME
                "a" -> MediaStore.Audio.Media.ALBUM
                else -> null
            }
            val bucketColumnName = when (kind) {
                "v" -> MediaStore.Video.Media.BUCKET_ID
                "i" -> MediaStore.Images.Media.BUCKET_ID
                "a" -> MediaStore.Audio.Media.ALBUM_ID
                else -> null
            }
            val projection = listOfNotNull(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                if (kind == "i") null else MediaStore.Video.Media.DURATION, // same column name for music
                folderColumn,
                bucketColumnName,
            ).toTypedArray()
            val sortOrder = when (sort) {
                "name" -> "${MediaStore.MediaColumns.DISPLAY_NAME} COLLATE NOCASE ASC"
                "big" -> "${MediaStore.MediaColumns.SIZE} DESC"
                "long" -> if (kind != "i") "${MediaStore.Video.Media.DURATION} DESC" else "${MediaStore.MediaColumns.DATE_ADDED} DESC"
                else -> "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            }
            appContext.contentResolver.query(
                // Music means music: ringtones, alarms, voice notes and call recordings are in the same table.
                table, projection, if (kind == "a") "${MediaStore.Audio.Media.IS_MUSIC} != 0" else null, null,
                sortOrder,
            )?.use { c ->
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                val folderCol = folderColumn?.let { c.getColumnIndex(it) } ?: -1
                val bucketCol = bucketColumnName?.let { c.getColumnIndex(it) } ?: -1
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val bucket = if (bucketCol >= 0) c.getLong(bucketCol) else null
                    if (kind == "v" && !isWebVideoAllowed(token, id, bucket)) continue
                    if (kind == "i" && !isWebPhotoAllowed(token, id, bucket)) continue
                    if (kind == "a" && !isWebMusicAllowed(token, id, bucket)) continue
                    val itemName = c.getString(nameCol) ?: "item"
                    if (filterQuery != null && !itemName.lowercase().contains(filterQuery)) continue
                    if (items.length() >= limit) {
                        truncated = true
                        break
                    }
                    items.put(
                        JSONObject()
                            .put("id", id.toString())
                            .put("name", itemName)
                            .put("size", c.getLong(sizeCol))
                            .put("durationMs", if (durCol >= 0) c.getLong(durCol) else 0L)
                            .put("folder", if (folderCol >= 0) c.getString(folderCol) ?: "" else ""),
                    )
                }
            }
        } catch (e: SecurityException) {
            return error(Response.Status.FORBIDDEN, "storage_permission")
        }
        val scope = if (PairingManager.isLimited(token) || !PairingManager.isLocal(token) || ShareSettings.state.value.mode != ShareMode.ALL) "selected" else "all"
        return json(
            JSONObject().put("scope", scope).put("extras", ShareSettings.state.value.shareExtras)
                .put("allow_download", ShareSettings.state.value.allowDownload)
                .put("pc_app_win", ShareSettings.state.value.pcAppWindowsUrl)
                .put("pc_app_linux", ShareSettings.state.value.pcAppLinuxUrl)
                .put("kind", kind).put("videos", items).put("truncated", truncated),
        )
    }

    /**
     * Local casting sees whatever is shared under "Videos to share".
     * Web screens only see videos explicitly selected for that screen in "Limit" (and still shared).
     */
    private fun isWebVideoAllowed(token: String?, id: Long, bucketId: Long? = null): Boolean =
        if (PairingManager.isLocal(token)) ShareSettings.isAllowed(id, bucketId)
        else PairingManager.hasVideoLimit(token) && PairingManager.allows(token, id) && ShareSettings.isAllowed(id, bucketId)

    private fun extrasAllowed(token: String?, kind: String): Boolean {
        if (!ShareSettings.state.value.shareExtras) return false
        if (PairingManager.isLocal(token)) return true
        return when (kind) {
            "i" -> PairingManager.hasPhotoLimit(token) || !PairingManager.isLimited(token)
            "a" -> PairingManager.hasMusicLimit(token) || !PairingManager.isLimited(token)
            else -> !PairingManager.isLimited(token)
        }
    }

    private fun isWebPhotoAllowed(token: String?, id: Long, bucketId: Long? = null): Boolean {
        if (!ShareSettings.state.value.shareExtras) return false
        if (!ShareSettings.isPhotoAllowed(id, bucketId)) return false
        if (PairingManager.isLocal(token)) return true
        return if (PairingManager.hasPhotoLimit(token)) PairingManager.allowsPhoto(token, id)
        else !PairingManager.isLimited(token)
    }

    private fun isWebMusicAllowed(token: String?, id: Long, albumId: Long? = null): Boolean {
        if (!ShareSettings.state.value.shareExtras) return false
        if (!ShareSettings.isMusicAllowed(id, albumId)) return false
        if (PairingManager.isLocal(token)) return true
        return if (PairingManager.hasMusicLimit(token)) PairingManager.allowsMusic(token, id)
        else !PairingManager.isLimited(token)
    }

    /**
     * Only numeric MediaStore ids are accepted, so a client can never name an arbitrary file or Uri.
     * Videos must be inside the owner's current selection (or the screen's own limit), and music and photos need the owner's opt-in,
     * so guessing ids can't reveal anything that isn't shared.
     */
    private fun mediaUri(rawId: String, kind: String, token: String?): Uri? {
        val id = rawId.substringBefore('/').toLongOrNull() ?: return null
        val table = tableFor(kind) ?: return null
        val allowed = when (kind) {
            "v" -> isWebVideoAllowed(token, id)
            "i" -> isWebPhotoAllowed(token, id)
            "a" -> isWebMusicAllowed(token, id)
            else -> false
        }
        if (!allowed) return null
        return ContentUris.withAppendedId(table, id)
    }


    /** Reads the track codecs without decoding anything; unknown fields are simply missing, not an error. */
    private fun videoInfo(uri: Uri?): Response {
        if (uri == null) return error(Response.Status.NOT_FOUND, "not_found")
        val key = ContentUris.parseId(uri)
        infoCache.get(key)?.let { return jsonText(it) }
        val info = JSONObject().put("container", appContext.contentResolver.getType(uri) ?: JSONObject.NULL)
        val audios = JSONArray()
        val trackArr = JSONArray()
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(appContext, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val lang = format.getString(MediaFormat.KEY_LANGUAGE).orEmpty().ifBlank { "und" }
                when {
                    mime.startsWith("video/") && !info.has("video") -> {
                        info.put("video", mime)
                        if (format.containsKey(MediaFormat.KEY_WIDTH)) info.put("width", format.getInteger(MediaFormat.KEY_WIDTH))
                        if (format.containsKey(MediaFormat.KEY_HEIGHT)) info.put("height", format.getInteger(MediaFormat.KEY_HEIGHT))
                        if (format.containsKey(MediaFormat.KEY_DURATION)) info.put("durationMs", format.getLong(MediaFormat.KEY_DURATION) / 1000L)
                    }
                    mime.startsWith("audio/") -> {
                        audios.put(mime)
                        if (!info.has("audio") || mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                            info.put("audio", mime)
                        }
                        trackArr.put(JSONObject().put("index", i).put("type", "audio").put("mime", mime).put("language", lang))
                    }
                    mime.startsWith("text/") || mime == "application/x-subrip" -> {
                        trackArr.put(JSONObject().put("index", i).put("type", "subtitle").put("mime", mime).put("language", lang))
                    }
                }
            }
            if (audios.length() > 0) info.put("audios", audios)
            if (trackArr.length() > 0) info.put("tracks", trackArr)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read track info for $uri", e)
        } finally {
            extractor.release()
        }
        val text = info.toString()
        if (info.has("video")) infoCache.put(key, text)   // don't cache a failed read; it may succeed later
        return jsonText(text)
    }

    private fun recordWatching(token: String?, uri: Uri) {
        val (deviceId, label) = PairingManager.clientOf(token) ?: return
        ActivityTracker.touch(deviceId, label, ContentUris.parseId(uri)) { videoName(uri) }
    }

    private fun videoName(uri: Uri): String {
        val key = ContentUris.parseId(uri)
        nameCache.get(key)?.let { return it }
        val name = runCatching {
            appContext.contentResolver.query(uri, arrayOf(MediaStore.Video.Media.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: "a video"
        nameCache.put(key, name)
        return name
    }

    @Suppress("DEPRECATION")
    private fun legacyThumbnail(uri: Uri, kind: String): Bitmap? {
        val id = ContentUris.parseId(uri)
        val resolver = appContext.contentResolver
        return when (kind) {
            "v" -> MediaStore.Video.Thumbnails.getThumbnail(resolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
            "i" -> MediaStore.Images.Thumbnails.getThumbnail(resolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
            else -> null // music has no picture here
        }
    }

    private fun thumbnail(uri: Uri?, kind: String): Response {
        if (uri == null) return error(Response.Status.NOT_FOUND, "not_found")
        // Ids of videos, music and photos overlap, so each kind gets its own range of cache keys.
        val key = ContentUris.parseId(uri) + when (kind) { "a" -> 1L shl 60; "i" -> 1L shl 61; else -> 0L }
        // Decoding a frame is the slowest thing the server does, so each encoded thumbnail is made once.
        val bytes = thumbCache.get(key) ?: run {
            // A page full of thumbnails asks for dozens at once while a video is also playing; decoding them all
            // together is what exhausts memory and the media provider, so only a few run at a time.
            decodeGate.acquire()
            try {
                thumbCache.get(key) ?: run {
                    val bitmap = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            appContext.contentResolver.loadThumbnail(uri, Size(320, 180), null)
                        } else {
                            legacyThumbnail(uri, kind) // Android 9 and older have only the old thumbnail store
                        }
                    } catch (e: Exception) {
                        null
                    }
                    if (bitmap == null) {
                        thumbCache.put(key, ByteArray(0))
                        return error(Response.Status.NOT_FOUND, "not_found")
                    }
                    try {
                        ByteArrayOutputStream(24 * 1024).also { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }
                            .toByteArray().also { thumbCache.put(key, it) }
                    } finally {
                        bitmap.recycle()
                    }
                }
            } finally {
                decodeGate.release()
            }
        }
        if (bytes.isEmpty()) return error(Response.Status.NOT_FOUND, "not_found")
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(bytes), bytes.size.toLong())
            .apply { addHeader("Cache-Control", "private, max-age=86400") }
    }

    // ---- subtitles, conversion, remote ---------------------------------------------------------------

    /**
     * Looks for `name.srt` / `name.vtt` (also `name.en.srt`) beside the video. Best effort: newer Android
     * hides other apps' non-media files, so this works mainly on older phones and for files the app can read.
     */
    private fun subtitles(uri: Uri?, trackIndex: Int? = null): Response {
        if (uri == null) return error(Response.Status.NOT_FOUND, "not_found")
        val text = if (trackIndex != null) {
            SubtitleFinder.extractEmbeddedVtt(appContext, uri, trackIndex)
        } else {
            SubtitleFinder.vtt(appContext, uri)
        } ?: return error(Response.Status.NOT_FOUND, "no_subtitles")
        return newFixedLengthResponse(Response.Status.OK, "text/vtt; charset=utf-8", text)
            .apply { addHeader("Cache-Control", "private, max-age=3600") }
    }

    private fun playlists(session: IHTTPSession): Response {
        val p = session.parameters
        val action = p["action"]?.firstOrNull().orEmpty()
        when (action) {
            "create" -> PlaylistStore.create(p["name"]?.firstOrNull().orEmpty())
            "delete" -> p["id"]?.firstOrNull()?.let(PlaylistStore::delete)
            "add" -> {
                val pid = p["id"]?.firstOrNull()
                val mid = p["mid"]?.firstOrNull()?.toLongOrNull()
                val kind = p["mk"]?.firstOrNull() ?: "v"
                val name = p["mname"]?.firstOrNull().orEmpty()
                if (pid != null && mid != null) PlaylistStore.addItem(pid, PlaylistItem(mid, kind, name))
            }
            "remove" -> {
                val pid = p["id"]?.firstOrNull()
                val mid = p["mid"]?.firstOrNull()?.toLongOrNull()
                val kind = p["mk"]?.firstOrNull() ?: "v"
                if (pid != null && mid != null) PlaylistStore.removeItem(pid, mid, kind)
            }
        }
        return jsonText(JSONObject().put("playlists", PlaylistStore.toJsonArray()).toString())
    }

    private fun partySync(session: IHTTPSession, token: String?): Response {
        val p = session.parameters
        val action = p["action"]?.firstOrNull().orEmpty()
        val label = PairingManager.clientOf(token)?.second ?: "Guest"
        val allowed = when (action) {
            "stop" -> WatchPartyManager.stop(label)
            "lock" -> WatchPartyManager.setHostLocked(true, label)
            "unlock" -> WatchPartyManager.setHostLocked(false, label)
            "react" -> {
                val emoji = p["emoji"]?.firstOrNull().orEmpty()
                WatchPartyManager.react(emoji, label)
                true
            }
            "chat" -> {
                val msg = p["msg"]?.firstOrNull().orEmpty()
                WatchPartyManager.sendChat(msg, label)
                true
            }
            "start" -> {
                val mid = p["mid"]?.firstOrNull()?.toLongOrNull() ?: return error(Response.Status.BAD_REQUEST, "missing_id")
                val kind = p["mk"]?.firstOrNull() ?: "v"
                val name = p["mname"]?.firstOrNull().orEmpty()
                val pos = p["pos"]?.firstOrNull()?.toDoubleOrNull() ?: 0.0
                val locked = p["locked"]?.firstOrNull() == "1"
                WatchPartyManager.start(mid, kind, name, label, pos, locked)
                true
            }
            else -> {
                val pos = p["pos"]?.firstOrNull()?.toDoubleOrNull() ?: 0.0
                val playing = p["playing"]?.firstOrNull() == "1"
                val mid = p["mid"]?.firstOrNull()?.toLongOrNull()
                val kind = p["mk"]?.firstOrNull()
                val name = p["mname"]?.firstOrNull()
                WatchPartyManager.sync(pos, playing, mid, kind, name, label)
            }
        }
        if (!allowed) return error(Response.Status.FORBIDDEN, "host_locked")
        return jsonText(WatchPartyManager.state.value.toJson().toString())
    }

    private fun handleUpload(session: IHTTPSession, token: String?): Response {
        if (session.method != Method.POST) return error(Response.Status.METHOD_NOT_ALLOWED, "post_required")
        val name = session.parameters["name"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: "upload_${System.currentTimeMillis()}"
        val mime = session.headers["content-type"] ?: "application/octet-stream"
        val length = session.headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
        if (length > 2L * 1024 * 1024 * 1024) return error(PAYLOAD_TOO_LARGE, "too_large")
        val from = PairingManager.clientOf(token)?.second ?: "PC App"
        return try {
            val rec = FileDropManager.saveUpload(appContext, name, mime, from, session.inputStream, length)
            jsonText(JSONObject().apply {
                put("ok", true)
                put("id", rec.id)
                put("fileName", rec.fileName)
                put("sizeBytes", rec.sizeBytes)
                put("location", rec.savedLocation)
            }.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Upload failed", e)
            error(Response.Status.INTERNAL_ERROR, "upload_failed")
        }
    }

    private fun serveZip(session: IHTTPSession, token: String?, kind: String): Response {
        if (!ShareSettings.state.value.allowDownload) {
            return error(Response.Status.FORBIDDEN, "downloads_disabled")
        }
        val ids = ZipStreamHelper.parseIdList(session.parameters["ids"]?.firstOrNull())
        if (ids.isEmpty()) return error(Response.Status.BAD_REQUEST, "no_ids")
        val items = ids.mapNotNull { id ->
            val uri = mediaUri(id.toString(), kind, token) ?: return@mapNotNull null
            val displayName = nameCache.get(id) ?: runCatching {
                appContext.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()?.also { nameCache.put(id, it) }
            uri to (displayName ?: "item_$id")
        }
        if (items.isEmpty()) return error(Response.Status.NOT_FOUND, "not_found")
        val pipeIn = PipedInputStream(64 * 1024)
        val pipeOut = PipedOutputStream(pipeIn)
        val resolver = appContext.contentResolver
        Thread({
            try {
                ZipOutputStream(pipeOut).use { zos ->
                    zos.setLevel(1)
                    val used = HashSet<String>()
                    val buf = ByteArray(64 * 1024)
                    for ((uri, rawName) in items) {
                        if (!PairingManager.isValid(token)) break
                        val entryName = ZipStreamHelper.deduplicateEntryName(rawName, used)
                        val input = runCatching { resolver.openInputStream(uri) }.getOrNull() ?: continue
                        input.use { stream ->
                            zos.putNextEntry(ZipEntry(entryName))
                            while (true) {
                                val n = stream.read(buf)
                                if (n <= 0) break
                                zos.write(buf, 0, n)
                            }
                            zos.closeEntry()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Zip stream failed", e)
            } finally {
                runCatching { pipeOut.close() }
            }
        }, "caster-zip").apply { isDaemon = true }.start()
        return newChunkedResponse(Response.Status.OK, "application/zip", pipeIn).apply {
            addHeader("Content-Disposition", "attachment; filename=\"caster-media.zip\"")
            addHeader("Cache-Control", "no-store")
        }
    }

    /** The page reports what it is playing; the reply carries whatever the phone owner pressed since the last report. */
    private fun remote(session: IHTTPSession): Response {
        val p = session.parameters
        val token = p["t"]?.firstOrNull()
        val (deviceId, label) = PairingManager.clientOf(token) ?: return error(Response.Status.UNAUTHORIZED, "unauthorized")
        val stateParam = p["s"]?.firstOrNull()
        val kindParam = p["k"]?.firstOrNull() ?: "v"
        val posSec = p["p"]?.firstOrNull()?.toDoubleOrNull()?.toInt() ?: 0
        val durSec = p["d"]?.firstOrNull()?.toDoubleOrNull()?.toInt() ?: 0
        if (stateParam == "idle") {
            RemoteControl.idle(deviceId)
        } else {
            RemoteControl.report(
                RemoteState(
                    deviceId, label,
                    title = (p["n"]?.firstOrNull() ?: "").take(120),
                    playing = stateParam == "playing",
                    positionSec = posSec,
                    durationSec = durSec,
                    reportedAt = System.currentTimeMillis(),
                    volume = (p["vol"]?.firstOrNull()?.toIntOrNull() ?: -1).coerceIn(-1, 100),
                    kind = kindParam,
                ),
            )
        }
        val videoId = p["v"]?.firstOrNull()?.toLongOrNull()
        if (videoId != null && durSec > 0 && kindParam == "v" && stateParam != "idle" &&
            isWebVideoAllowed(token, videoId)
        ) {
            ResumeStore.record(videoId, posSec, durSec)
        }
        val cmds = JSONArray()
        val wait = p["wait"]?.firstOrNull() == "1" && stateParam != "idle"
        val list = if (wait) RemoteControl.drainOrWait(deviceId, 1_200L) else RemoteControl.drain(deviceId)
        list.forEach { cmds.put(it) }
        return json(JSONObject().put("cmds", cmds))
    }

    private fun pcRemotePair(session: IHTTPSession): Response {
        val name = session.parameters["name"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "PC App"
        val ip = session.remoteIpAddress?.takeIf { it.isNotBlank() }.orEmpty()
        val id = session.parameters["id"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "$ip|$name"
        val code = session.parameters["code"]?.firstOrNull().orEmpty()
        mano.algo.caster.remote.PcWifiFileBridge.requestPair(id, name, ip, code)
        return json(JSONObject().put("status", "pending").put("id", id))
    }

    private fun pcRemotePairStatus(session: IHTTPSession): Response {
        val id = session.parameters["id"]?.firstOrNull().orEmpty()
        return when (mano.algo.caster.remote.PcWifiFileBridge.pairStatus(id)) {
            mano.algo.caster.remote.PcWifiFileBridge.PairOutcome.APPROVED -> {
                val key = mano.algo.caster.remote.PcWifiFileBridge.authKey(appContext)
                json(JSONObject().put("status", "approved").put("key", key))
            }
            mano.algo.caster.remote.PcWifiFileBridge.PairOutcome.DENIED -> {
                json(JSONObject().put("status", "denied"))
            }
            mano.algo.caster.remote.PcWifiFileBridge.PairOutcome.PENDING -> {
                json(JSONObject().put("status", "pending"))
            }
        }
    }

    private fun pcRemotePairCode(session: IHTTPSession): Response {
        val code = session.parameters["code"]?.firstOrNull()
        if (!mano.algo.caster.remote.PcWifiFileBridge.verifyPairCode(appContext, code)) {
            return error(Response.Status.UNAUTHORIZED, "invalid_code")
        }
        val key = mano.algo.caster.remote.PcWifiFileBridge.authKey(appContext)
        return json(JSONObject().put("status", "approved").put("key", key))
    }

    private fun pcRemoteEvents(session: IHTTPSession): Response {
        val name = session.parameters["name"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "PC App"
        val ip = session.remoteIpAddress?.takeIf { it.isNotBlank() }.orEmpty()
        val pcId = session.parameters["id"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "$ip|$name"
        if (session.parameters["bye"]?.firstOrNull() == "1") {
            mano.algo.caster.remote.PcWifiFileBridge.markStopped(pcId)
            return json(JSONObject().put("commands", JSONArray()))
        }
        val os = session.parameters["os"]?.firstOrNull().orEmpty()
        mano.algo.caster.remote.PcWifiFileBridge.markAlive(pcId, name, ip, os)
        val cmds = mano.algo.caster.remote.PcWifiFileBridge.drainOrWait(pcId, 5_000L)
        val arr = JSONArray()
        cmds.forEach { arr.put(it) }
        return json(JSONObject().put("commands", arr))
    }

    /** Server-Sent Events stream for instant remote-control command delivery. */
    private fun remoteStream(session: IHTTPSession): Response {
        val token = session.parameters["t"]?.firstOrNull()
        if (!PairingManager.isValid(token)) return error(Response.Status.UNAUTHORIZED, "unauthorized")
        val (deviceId, _) = PairingManager.clientOf(token) ?: return error(Response.Status.UNAUTHORIZED, "unauthorized")
        return newChunkedResponse(Response.Status.OK, "text/event-stream; charset=utf-8", RemoteEventStream(deviceId, token)).apply {
            setGzipEncoding(false)
            addHeader("Cache-Control", "no-cache, no-store")
            addHeader("X-Accel-Buffering", "no")
        }
    }

    internal class RemoteEventStream(
        private val deviceId: String,
        private val token: String?,
        private val isAllowed: () -> Boolean = { PairingManager.isValid(token) },
    ) : InputStream() {
        private var pending = ": ok\n\n".toByteArray(Charsets.UTF_8)
        private var pos = 0

        init {
            // One live stream per screen: a reloaded page's older stream must not keep taking (and losing) commands.
            latest[deviceId] = this
            RemoteControl.wake(deviceId)
        }

        private fun current() = latest[deviceId] === this

        override fun close() {
            latest.remove(deviceId, this)
            super.close()
        }

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n <= 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= pending.size) {
                if (!isAllowed() || !current()) return -1
                val cmds = RemoteControl.drainOrWait(deviceId, 10_000L, ::current)
                if (!isAllowed() || !current()) return -1
                val payload = if (cmds.isEmpty()) ": ping\n\n"
                else cmds.joinToString("") { "data: ${it.replace('\n', ' ')}\n\n" }
                pending = payload.toByteArray(Charsets.UTF_8)
                pos = 0
            }
            val n = minOf(len, pending.size - pos)
            System.arraycopy(pending, pos, b, off, n)
            pos += n
            return n
        }

        private companion object {
            val latest = java.util.concurrent.ConcurrentHashMap<String, RemoteEventStream>()
        }
    }

    /** Where each video was stopped, for the pages to offer "continue". Only videos this screen may see. */
    private fun resumeList(token: String?): Response {
        val items = JSONArray()
        ResumeStore.all().filter { isWebVideoAllowed(token, it.id) }.take(60).forEach {
            items.put(JSONObject().put("id", it.id.toString()).put("pos", it.positionSec).put("dur", it.durationSec).put("at", it.updated))
        }
        return json(JSONObject().put("items", items))
    }

    // ---- streaming (RFC 7233 single range) -----------------------------------------------------------

    private fun serveVideo(
        uri: Uri,
        rangeHeader: String?,
        head: Boolean,
        isDownload: Boolean = false,
        bandwidthKbps: Int = 0,
        stillAllowed: () -> Boolean,
    ): Response {
        val afd = try {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")
        } catch (e: SecurityException) {
            return error(Response.Status.FORBIDDEN, "storage_permission")
        } catch (e: Exception) {
            null
        } ?: return error(Response.Status.NOT_FOUND, "not_found")

        val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull() ?: "video/mp4"
        val response = serveOpened(afd, mime, rangeHeader, head, bandwidthKbps, stillAllowed)
        if (isDownload) {
            response.addHeader("Content-Disposition", "attachment")
        }
        return response
    }

    /** Answers with [afd] (closing it): the whole file, or the one range asked for. */
    private fun serveOpened(afd: AssetFileDescriptor, mime: String, rangeHeader: String?, head: Boolean, bandwidthKbps: Int, stillAllowed: () -> Boolean): Response {
        val length = fileLength(afd)
        if (length < 0) {
            if (head) { afd.closeQuietly(); return mediaHeaders(newFixedLengthResponse(Response.Status.OK, mime, "")) }
            val raw = java.io.BufferedInputStream(afd.createInputStream(), 64 * 1024)
            val stream = if (bandwidthKbps > 0) ThrottledInputStream(raw, bandwidthKbps) else raw
            return mediaHeaders(newChunkedResponse(Response.Status.OK, mime, stream))
        }

        return when (val range = parseRange(rangeHeader, length)) {
            RangeResult.Unsatisfiable -> {
                afd.closeQuietly()
                mediaHeaders(error(Response.Status.RANGE_NOT_SATISFIABLE, "range_not_satisfiable"))
                    .apply { addHeader("Content-Range", "bytes */$length") }
            }
            RangeResult.Full -> buildBody(afd, mime, Response.Status.OK, 0, length - 1, length, head, bandwidthKbps, stillAllowed)
            is RangeResult.Partial -> buildBody(afd, mime, Response.Status.PARTIAL_CONTENT, range.start, range.end, length, head, bandwidthKbps, stillAllowed)
        }
    }

    private fun buildBody(
        afd: AssetFileDescriptor,
        mime: String,
        status: Response.IStatus,
        start: Long,
        end: Long,
        totalLength: Long,
        head: Boolean,
        bandwidthKbps: Int,
        stillAllowed: () -> Boolean,
    ): Response {
        val count = if (totalLength == 0L) 0 else end - start + 1
        val response = if (head) {
            afd.closeQuietly()
            newFixedLengthResponse(status, mime, "").apply { addHeader("Content-Length", count.toString()) }
        } else {
            val raw = RangeInputStream(afd, start, count, stillAllowed)
            val stream = if (bandwidthKbps > 0) ThrottledInputStream(raw, bandwidthKbps) else raw
            newFixedLengthResponse(status, mime, stream, count)
        }
        if (status == Response.Status.PARTIAL_CONTENT) {
            response.addHeader("Content-Range", "bytes $start-$end/$totalLength")
        }
        return mediaHeaders(response)
    }

    private fun mediaHeaders(response: Response): Response = response.apply {
        addHeader("Accept-Ranges", "bytes")
        addHeader("Cache-Control", "no-cache")
        addHeader("transferMode.dlna.org", "Streaming")
        addHeader("contentFeatures.dlna.org", "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000")
    }

    private fun withCors(response: Response): Response = response.apply {
        addHeader("Access-Control-Allow-Origin", "*")
        addHeader("Access-Control-Expose-Headers", "Content-Range, Content-Length, Accept-Ranges")
        addHeader("Referrer-Policy", "no-referrer")
        addHeader("X-Content-Type-Options", "nosniff")
    }

    private fun json(body: JSONObject): Response = jsonText(body.toString())

    private fun jsonText(text: String): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", text)
            .apply { addHeader("Cache-Control", "no-store") }

    private fun error(status: Response.IStatus, code: String): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", JSONObject().put("error", code).toString())

    private fun fileLength(afd: AssetFileDescriptor): Long {
        if (afd.length >= 0) return afd.length
        return runCatching { afd.parcelFileDescriptor.statSize }.getOrDefault(-1L)
    }

    private sealed interface RangeResult {
        data object Full : RangeResult
        data object Unsatisfiable : RangeResult
        data class Partial(val start: Long, val end: Long) : RangeResult
    }

    /** Parses the first range of `bytes=a-b`, `bytes=a-` or `bytes=-n`; malformed headers are ignored per RFC 7233. */
    private fun parseRange(header: String?, length: Long): RangeResult {
        if (header == null || !header.startsWith("bytes=")) return RangeResult.Full
        val spec = header.removePrefix("bytes=").substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return RangeResult.Full
        val first = spec.substring(0, dash).trim()
        val last = spec.substring(dash + 1).trim()

        val start: Long
        val end: Long
        if (first.isEmpty()) {
            val suffix = last.toLongOrNull() ?: return RangeResult.Full
            if (suffix <= 0) return RangeResult.Unsatisfiable
            start = maxOf(0L, length - suffix)
            end = length - 1
        } else {
            start = first.toLongOrNull() ?: return RangeResult.Full
            end = if (last.isEmpty()) length - 1 else minOf(last.toLongOrNull() ?: return RangeResult.Full, length - 1)
        }
        return if (start >= length || start > end) RangeResult.Unsatisfiable else RangeResult.Partial(start, end)
    }

    /** Reads exactly [remaining] bytes starting at [start]; closing it releases the file descriptor. */
    private class RangeInputStream(
        private val afd: AssetFileDescriptor,
        start: Long,
        private var remaining: Long,
        private val stillAllowed: () -> Boolean,
    ) : InputStream() {
        // Read from storage in big pieces (the HTTP layer asks for 16 KB at a time, which is too slow for a 4K file).
        private val input: InputStream = try {
            java.io.BufferedInputStream(afd.createInputStream(), minOf(remaining, READ_AHEAD_BYTES).toInt().coerceAtLeast(8 * 1024))
        } catch (e: IOException) {
            afd.closeQuietly()
            throw e
        }
        private var sinceCheck = 0L

        init {
            try {
                skipFully(start)
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        private fun skipFully(bytes: Long) {
            var left = bytes
            while (left > 0) {
                val skipped = input.skip(left)
                if (skipped > 0) {
                    left -= skipped
                } else {
                    if (input.read() == -1) throw IOException("Unexpected EOF while seeking")
                    left--
                }
            }
        }

        override fun read(): Int {
            if (remaining <= 0) return -1
            val b = input.read()
            if (b >= 0) remaining--
            return b
        }

        override fun read(buffer: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0) return -1
            val n = input.read(buffer, off, minOf(len.toLong(), remaining).toInt())
            if (n > 0) {
                remaining -= n
                // A long request (a whole film in one go) is checked now and then: revoking a device, or un-sharing the
                // video, ends it instead of letting it run to the end.
                sinceCheck += n
                if (sinceCheck >= CHECK_EVERY_BYTES) {
                    sinceCheck = 0
                    if (!stillAllowed()) {
                        close() // the file is let go now, not whenever the response happens to be cleaned up
                        throw IOException("No longer shared")
                    }
                }
            }
            return n
        }

        override fun available(): Int = minOf(input.available().toLong(), remaining).toInt()

        override fun close() {
            runCatching { input.close() }
            afd.closeQuietly()
        }
    }

    /** Hands each connection to a bounded thread pool and remembers them so [closeAll] can stop everything. */
    private class PoolRunner : NanoHTTPD.AsyncRunner {
        private val threadFactory = ThreadFactory { task ->
            Thread(task, "caster-http").apply { isDaemon = true }
        }
        private val pool = ThreadPoolExecutor(
            4,
            MAX_CONNECTIONS,
            30L,
            TimeUnit.SECONDS,
            SynchronousQueue(),
            threadFactory,
            ThreadPoolExecutor.AbortPolicy(),
        )
        private val running = ConcurrentHashMap.newKeySet<NanoHTTPD.ClientHandler>()

        override fun closeAll() {
            running.toList().forEach { it.close() }
            pool.shutdownNow()
        }

        override fun closed(clientHandler: NanoHTTPD.ClientHandler) {
            running.remove(clientHandler)
        }

        override fun exec(clientHandler: NanoHTTPD.ClientHandler) {
            synchronized(running) {
                if (running.size >= MAX_CONNECTIONS) { // more than any player needs: drop the extra instead of starting another thread
                    clientHandler.close()
                    return
                }
                running.add(clientHandler)
            }
            try {
                pool.execute(clientHandler)
            } catch (e: java.util.concurrent.RejectedExecutionException) {
                // Raced with stop() or pool saturated: drop cleanly instead of throwing on the accept thread.
                running.remove(clientHandler)
                clientHandler.close()
            }
        }
    }

    private companion object {
        const val TAG = "LocalMediaServer"
        const val MAX_LISTED = 1000
        const val MAX_PAIR_BODY = 1024L
        /** UPnP control requests are small SOAP envelopes. */
        const val MAX_UNAUTH_BODY = 16 * 1024L
        const val SPEED_TEST_BYTES = 4L * 1024 * 1024
        const val SOCKET_READ_TIMEOUT_MS = 30_000
        val CLIENT_ID_REGEX = Regex("[A-Za-z0-9]{8,40}")
        val PC_REMOTE_ROUTES = setOf(
            "/api/pc-remote/events",
            "/api/pc-remote/audio",
            "/api/pc-remote/screen",
            "/api/pc-remote/pc-audio",
            "/api/clipboard",
            "/api/upload",
        )
        val POST_ROUTES = setOf(
            "/api/pc-remote/screen",
            "/api/pc-remote/pc-audio",
            "/api/clipboard",
            "/api/upload",
        )
        const val MAX_CONNECTIONS = 128
        const val CHECK_EVERY_BYTES = 512L * 1024
        const val READ_AHEAD_BYTES = 256L * 1024

        val PAYLOAD_TOO_LARGE = object : Response.IStatus {
            override fun getRequestStatus() = 413
            override fun getDescription() = "413 Payload Too Large"
        }

        /** Encoded JPEG thumbnails, capped by bytes (about 6 MB, a few hundred videos' worth). */
        val thumbCache = object : LruCache<Long, ByteArray>(6 * 1024 * 1024) {
            override fun sizeOf(key: Long, value: ByteArray) = value.size
        }
        /** How many thumbnails may be decoded at the same time. */
        val decodeGate = java.util.concurrent.Semaphore(3)
        val infoCache = LruCache<Long, String>(512)
        val nameCache = LruCache<Long, String>(256)

        val TOO_MANY_REQUESTS = object : Response.IStatus {
            override fun getRequestStatus() = 429
            override fun getDescription() = "429 Too Many Requests"
        }

        fun AssetFileDescriptor.closeQuietly() {
            try { close() } catch (_: IOException) { }
        }
    }
}
