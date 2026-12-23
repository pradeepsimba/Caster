package mano.algo.caster.server

import io.ktor.http.HttpStatusCode
import mano.algo.caster.security.SelfSignedCert
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

class MediaHttpServerTest {
    private fun exercise(secure: Boolean) {
        val server = object : MediaHttpServer("127.0.0.1", 0) {
            override fun serve(session: MediaRequest): Response {
                if (session.method == Method.Post) session.parseBody(mutableMapOf())
                val value = session.parameters["q"]?.firstOrNull().orEmpty()
                return newFixedLengthResponse(HttpStatusCode.OK, "text/plain", value)
            }
        }
        server.start(secure)
        try {
            val scheme = if (secure) "https" else "http"
            for (method in listOf("GET", "HEAD", "POST")) {
                val query = if (method == "POST") "" else "?q=a%20b"
                val conn = URL("$scheme://127.0.0.1:${server.listeningPort}/test$query").openConnection() as HttpURLConnection
                conn.readTimeout = 5000
                if (conn is HttpsURLConnection) {
                    val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                    trust.init(SelfSignedCert.keyStore())
                    conn.sslSocketFactory = SSLContext.getInstance("TLS").apply {
                        init(null, trust.trustManagers, null)
                    }.socketFactory
                    conn.setHostnameVerifier { name, _ -> name == "127.0.0.1" }
                }
                conn.requestMethod = method
                if (method == "POST") {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    conn.outputStream.use { it.write("q=a+b".toByteArray()) }
                }
                assertEquals(200, conn.responseCode)
                assertEquals(3, conn.contentLength)
                assertEquals(if (method == "HEAD") "" else "a b", conn.inputStream.bufferedReader().use { it.readText() })
                conn.disconnect()
            }
        } finally {
            server.stop()
        }
    }

    @Test fun http() = exercise(false)
    @Test fun https() = exercise(true)

    @Test
    fun pcSocketPushesCommandsAndRejectsUnknownKeys() {
        val server = object : MediaHttpServer("127.0.0.1", 0) {
            override fun serve(session: MediaRequest) = newFixedLengthResponse(HttpStatusCode.OK, "text/plain", "ok")
            override fun pcSocketAllowed(request: MediaRequest) = request.headers["x-caster-key"] == "good"
            override suspend fun pcSocket(request: MediaRequest, send: suspend (String) -> Unit, isOpen: () -> Boolean) {
                send("""{"commands":["m:1,2"]}""")
                while (isOpen()) kotlinx.coroutines.delay(50)
            }
        }
        server.start(false)
        val client = okhttp3.OkHttpClient()
        try {
            val got = java.util.concurrent.LinkedBlockingQueue<String>()
            val listener = object : okhttp3.WebSocketListener() {
                override fun onMessage(webSocket: okhttp3.WebSocket, text: String) { got.offer(text) }
                override fun onClosing(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                    got.offer("closed:$code")
                    webSocket.close(code, null)
                }
                override fun onFailure(webSocket: okhttp3.WebSocket, t: Throwable, response: okhttp3.Response?) { got.offer("failed") }
            }
            val url = "http://127.0.0.1:${server.listeningPort}/api/pc-remote/ws"
            val ok = client.newWebSocket(okhttp3.Request.Builder().url(url).header("X-Caster-Key", "good").build(), listener)
            assertEquals("""{"commands":["m:1,2"]}""", got.poll(5, java.util.concurrent.TimeUnit.SECONDS))
            ok.close(1000, null)
            assertEquals("closed:1000", got.poll(5, java.util.concurrent.TimeUnit.SECONDS))
            client.newWebSocket(okhttp3.Request.Builder().url(url).header("X-Caster-Key", "bad").build(), listener)
            val result = got.poll(5, java.util.concurrent.TimeUnit.SECONDS)
            org.junit.Assert.assertTrue(result, result == "closed:1008" || result == "failed")
        } finally {
            client.dispatcher.executorService.shutdown()
            server.stop()
        }
    }
}
