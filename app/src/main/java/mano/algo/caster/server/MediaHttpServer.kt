package mano.algo.caster.server

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import io.ktor.utils.io.*
import io.ktor.utils.io.jvm.javaio.*
import kotlinx.coroutines.*
import mano.algo.caster.security.SelfSignedCert
import java.io.IOException
import java.io.InputStream

typealias Method = HttpMethod

class MediaRequest(call: ApplicationCall) {
    val uri = call.request.path().decodeURLPart()
    val method = call.request.httpMethod
    val headers = call.request.headers.entries().associate { it.key.lowercase() to it.value.first() }
    val parameters = call.request.queryParameters.entries().associate { it.key to it.value }.toMutableMap()
    val remoteIpAddress = call.request.local.remoteAddress
    val inputStream by lazy { runBlocking { call.receiveChannel() }.toInputStream() }

    fun parseBody(files: MutableMap<String, String>) {
        val size = headers["content-length"]?.toIntOrNull() ?: return
        require(size in 0..1048576)
        val bytes = ByteArray(size)
        java.io.DataInputStream(inputStream).readFully(bytes)
        val body = bytes.decodeToString()
        if (headers["content-type"]?.startsWith("application/x-www-form-urlencoded") == true) {
            parseQueryString(body).entries().forEach { parameters.putIfAbsent(it.key, it.value) }
        } else files["postData"] = body
    }
}

class Response(val status: HttpStatusCode, val mime: String, val stream: InputStream, var length: Long?) {
    val headers = mutableMapOf<String, String>()
    fun addHeader(name: String, value: String) {
        if (name.equals("Content-Length", true)) length = value.toLong()
        else headers[name] = value
    }
    fun closeConnection(close: Boolean) {
        if (close) addHeader("Connection", "close")
    }
}

fun newFixedLengthResponse(status: HttpStatusCode, mime: String, text: String): Response {
    val bytes = text.encodeToByteArray()
    return Response(status, mime, bytes.inputStream(), bytes.size.toLong())
}

fun newFixedLengthResponse(status: HttpStatusCode, mime: String, stream: InputStream, length: Long) =
    Response(status, mime, stream, length)

fun newChunkedResponse(status: HttpStatusCode, mime: String, stream: InputStream) =
    Response(status, mime, stream, null)

abstract class MediaHttpServer(private val hostname: String, private val requestedPort: Int) {
    private var shutdown: (() -> Unit)? = null
    val isAlive get() = shutdown != null
    var listeningPort = -1
        private set

    abstract fun serve(session: MediaRequest): Response

    /** True when this request may open the PC-commands WebSocket (the PC app's key is valid). */
    open fun pcSocketAllowed(request: MediaRequest): Boolean = false

    /** Runs one PC-commands WebSocket. [send] pushes a text frame; [isOpen] turns false once the PC hung up. Returns to close it. */
    open suspend fun pcSocket(request: MediaRequest, send: suspend (String) -> Unit, isOpen: () -> Boolean) {}

    /** Handles an incoming text frame from the PC WebSocket (e.g. `webrtc_answer` / `webrtc_error`). */
    open fun onPcSocketMessage(request: MediaRequest, text: String) {}

    fun start(https: Boolean = false) {
        check(!isAlive)
        try {
            val server = embeddedServer(Netty, configure = {
                requestReadTimeoutSeconds = 30
                if (https) {
                    sslConnector(SelfSignedCert.keyStore(), "caster", { "caster".toCharArray() }, { "caster".toCharArray() }) {
                        host = hostname
                        port = requestedPort
                    }
                } else connector {
                    host = hostname
                    port = requestedPort
                }
            }) {
                install(WebSockets) {
                    pingPeriodMillis = 15_000
                    timeoutMillis = 30_000
                    maxFrameSize = 1L shl 20
                }
                routing {
                    route(PC_SOCKET_PATH) {
                        // Refused before the upgrade, so a client without the PC key gets a plain 401, not an open socket.
                        intercept(ApplicationCallPipeline.Plugins) {
                            if (!pcSocketAllowed(MediaRequest(call))) {
                                call.respond(HttpStatusCode.Unauthorized)
                                finish()
                            }
                        }
                        webSocket {
                            val request = MediaRequest(call)
                            val reader = launch { try { for (frame in incoming) Unit } catch (_: Exception) { } }
                            try {
                                pcSocket(request, { send(Frame.Text(it)) }, { isActive && !outgoing.isClosedForSend })
                            } finally {
                                reader.cancel()
                            }
                        }
                    }
                }
                intercept(ApplicationCallPipeline.Call) {
                    dispatch(call)
                }
            }
            shutdown = { server.stop(0, 1000) }
            server.start(wait = false)
            listeningPort = runBlocking { server.engine.resolvedConnectors().single().port }
        } catch (e: Exception) {
            runCatching { stop() }
            throw IOException("Cannot start media server", e)
        }
    }

    fun stop() {
        shutdown?.invoke()
        shutdown = null
    }

    private suspend fun dispatch(call: ApplicationCall) {
        if (call.request.path() == PC_SOCKET_PATH && call.isHandled) return
        val request = MediaRequest(call)
        var result = withContext(Dispatchers.IO) { serve(request) }
        if (request.method != HttpMethod.Head && wantsGzip(request, result)) {
            result = withContext(Dispatchers.Default) { gzipped(result) }
        }
        result.stream.use { source ->
            result.headers.forEach { (key, value) -> call.response.header(key, value) }
            if (request.method == HttpMethod.Head) {
                call.respond(object : io.ktor.http.content.OutgoingContent.NoContent() {
                    override val status = result.status
                    override val contentType = ContentType.parse(result.mime)
                    override val contentLength = result.length
                })
                return
            }
            call.respondBytesWriter(ContentType.parse(result.mime), result.status, result.length) {
                val buffer = ByteArray(STREAM_BUFFER)
                var remaining = result.length ?: Long.MAX_VALUE
                while (remaining > 0) {
                    val count = runInterruptible(Dispatchers.IO) {
                        source.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                    }
                    if (count < 0) break
                    writeFully(buffer, 0, count)
                    if (result.length == null) flush()
                    remaining -= count
                }
            }
        }
    }

    /** Text answers (the page, its script and style, JSON lists) of a useful size shrink a lot; media and event streams don't. */
    private fun wantsGzip(request: MediaRequest, r: Response): Boolean {
        val length = r.length ?: return false
        if (length < 1024 || length > 8L shl 20 || r.headers.keys.any { it.equals("Content-Encoding", true) }) return false
        if (request.headers["accept-encoding"]?.contains("gzip", true) != true) return false
        val mime = r.mime.lowercase()
        return mime.startsWith("text/html") || mime.startsWith("text/css") || mime.startsWith("application/javascript") ||
            mime.startsWith("application/json") || mime.startsWith("application/manifest+json")
    }

    private fun gzipped(r: Response): Response {
        val raw = r.stream.use { it.readBytes() }
        val out = java.io.ByteArrayOutputStream(raw.size / 3 + 64)
        java.util.zip.GZIPOutputStream(out).use { it.write(raw) }
        val bytes = out.toByteArray()
        return Response(r.status, r.mime, bytes.inputStream(), bytes.size.toLong()).also {
            it.headers.putAll(r.headers)
            it.headers["Content-Encoding"] = "gzip"
            it.headers["Vary"] = "Accept-Encoding"
        }
    }

    companion object {
        private const val STREAM_BUFFER = 256 * 1024
        const val PC_SOCKET_PATH = "/api/pc-remote/ws"
    }
}
