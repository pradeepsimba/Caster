package mano.algo.caster.tv

import java.io.Closeable
import java.io.EOFException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import javax.net.ssl.X509TrustManager
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager

/** The TV was reached, but turned this phone down (it wasn't allowed, or the answer to "Allow?" was No or too late). */
class TvRefusedException(message: String) : IOException(message)

/** The TV asked its owner to allow this phone and got no answer in time. (Unlike a TV that is slow, trying another port won't help.) */
class OwnerWaitTimeout : SocketTimeoutException("The TV wasn't answered in time")

/** Base64 without the platform classes (they need a newer Android, or aren't there in a plain unit test). */
internal object Base64Lite {
    private const val TABLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(data: ByteArray): String {
        val out = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            out.append(TABLE[b0 shr 2])
            out.append(TABLE[((b0 and 3) shl 4) or (b1 shr 4)])
            out.append(if (i + 1 < data.size) TABLE[((b1 and 15) shl 2) or (b2 shr 6)] else '=')
            out.append(if (i + 2 < data.size) TABLE[b2 and 63] else '=')
            i += 3
        }
        return out.toString()
    }

    fun encode(text: String): String = encode(text.toByteArray(Charsets.UTF_8))
}

/** Binds every socket OkHttp opens to the home network, so a TV is reached even while mobile data is the default route. */
private object LanSocketFactory : SocketFactory() {
    private val plain = getDefault()
    private fun bound(s: Socket) = s.also { LanNetwork.bind(it) }
    override fun createSocket(): Socket = bound(plain.createSocket())
    override fun createSocket(host: String?, port: Int): Socket = bound(plain.createSocket()).also { it.connect(InetSocketAddress(host, port)) }
    override fun createSocket(host: String?, port: Int, local: InetAddress?, localPort: Int): Socket =
        bound(plain.createSocket()).also { it.bind(InetSocketAddress(local, localPort)); it.connect(InetSocketAddress(host, port)) }
    override fun createSocket(host: InetAddress?, port: Int): Socket = bound(plain.createSocket()).also { it.connect(InetSocketAddress(host, port)) }
    override fun createSocket(address: InetAddress?, port: Int, local: InetAddress?, localPort: Int): Socket =
        bound(plain.createSocket()).also { it.bind(InetSocketAddress(local, localPort)); it.connect(InetSocketAddress(address, port)) }
}

/**
 * A blocking WebSocket client for the Samsung and LG TV remotes, built on OkHttp (RFC 6455 framing, masking, ping/pong and
 * close handling come from the library). Messages arrive through a queue, so the TV code reads them one at a time.
 */
internal class WebSocketClient private constructor(
    private val socket: WebSocket,
    private val events: LinkedBlockingQueue<Any>,
    private val client: OkHttpClient,
    /** The fingerprint of the TV's certificate on a secure connection (what to remember about a paired TV), else null. */
    val serverFingerprint: String?,
) : Closeable {
    private object Closed
    private class Failed(val error: Throwable)

    @Volatile private var ended: Throwable? = null

    /** Sends one text message. */
    fun sendText(text: String) {
        ended?.let { throw IOException(it.message ?: "The TV closed the connection", it) }
        if (!socket.send(text)) throw IOException("The TV closed the connection")
    }

    /** The next text message. Waits at most [timeoutMs] for the TV to send anything; throws [SocketTimeoutException] after that. */
    fun readText(timeoutMs: Int): String = next(timeoutMs.toLong())

    /**
     * The next text message, for a connection that sits idle between button presses. OkHttp pings the TV on its own; a TV
     * that stops answering ends the connection, which shows up here as an exception. Waits for as long as it takes.
     */
    @Suppress("UNUSED_PARAMETER")
    fun readTextKeepingAlive(pingMs: Int): String = next(Long.MAX_VALUE)

    private fun next(timeoutMs: Long): String {
        ended?.let { throw it.asIo() }
        val event = if (timeoutMs == Long.MAX_VALUE) events.take() else events.poll(timeoutMs, TimeUnit.MILLISECONDS)
            ?: throw SocketTimeoutException("The TV didn't answer in time")
        return when (event) {
            is String -> event
            is Failed -> throw event.error.asIo().also { ended = it; events.offer(event) }
            else -> throw EOFException("The TV closed the connection").also { ended = it; events.offer(Closed) }
        }
    }

    private fun Throwable.asIo(): IOException = this as? IOException ?: IOException(message ?: "The TV closed the connection", this)

    override fun close() {
        runCatching { socket.cancel() }
        runCatching { client.dispatcher.executorService.shutdown() }
        runCatching { client.connectionPool.evictAll() }
    }

    companion object {
        /**
         * Opens a WebSocket to [host]:[port] at [path]. A [secure] connection accepts the TV's self-signed certificate, or
         * only the one with the [pinned] fingerprint. [onSocket] gets a handle as soon as the attempt exists, so a Cancel
         * can stop it while the TV is still being waited for. The caller makes sure [host] is a home-network address.
         */
        fun connect(
            host: String,
            port: Int,
            path: String,
            secure: Boolean,
            pinned: String?,
            onSocket: (Closeable) -> Unit = {},
            connectMs: Int = 4_000,
            handshakeMs: Int = 10_000,
            sendOrigin: Boolean = true,
            pingMs: Int = 20_000,
        ): WebSocketClient {
            var fingerprint: String? = null
            val builder = OkHttpClient.Builder()
                .socketFactory(LanSocketFactory)
                .connectTimeout(connectMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(handshakeMs.toLong(), TimeUnit.MILLISECONDS)
                .pingInterval(pingMs.toLong(), TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
            if (secure) {
                val pin = PinnedTrust(pinned)
                val trust = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) = Unit
                    override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {
                        pin.checkServerTrusted(chain, authType)
                        fingerprint = AndroidTvCommands.fingerprint(chain[0].encoded)
                    }
                    override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
                }
                val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(trust), SecureRandom()) }
                builder.sslSocketFactory(context.socketFactory, trust).hostnameVerifier { _, _ -> true }
            }
            val client = builder.build()
            val scheme = if (secure) "https" else "http"
            val request = Request.Builder().url("$scheme://${hostForUrl(host)}:$port$path").apply {
                if (sendOrigin) header("Origin", "$scheme://$host:$port") else removeHeader("Origin")
            }.build()

            val events = LinkedBlockingQueue<Any>()
            val opened = java.util.concurrent.CountDownLatch(1)
            var failure: Throwable? = null
            var webSocket: WebSocket? = null
            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened.countDown()
                }
                override fun onMessage(webSocket: WebSocket, text: String) { events.offer(text) }
                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, null)
                    events.offer(Closed)
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { events.offer(Closed) }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (opened.count > 0) {
                        failure = if (response != null) IOException("The TV didn't accept the connection (${response.code})", t) else t
                        opened.countDown()
                    } else {
                        events.offer(Failed(t))
                    }
                }
            }
            val ws = client.newWebSocket(request, listener)
            webSocket = ws
            onSocket(Closeable { ws.cancel() })
            try {
                if (!opened.await((connectMs + handshakeMs).toLong(), TimeUnit.MILLISECONDS)) throw SocketTimeoutException("The TV didn't answer in time")
                failure?.let { throw it as? IOException ?: IOException(it.message, it) }
                return WebSocketClient(ws, events, client, fingerprint)
            } catch (e: Throwable) {
                runCatching { ws.cancel() }
                runCatching { client.dispatcher.executorService.shutdown() }
                throw e
            }
        }

        private fun hostForUrl(host: String) = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
    }
}
