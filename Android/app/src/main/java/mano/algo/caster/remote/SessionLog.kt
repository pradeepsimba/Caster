package mano.algo.caster.remote

import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded in-memory transcript recorder for SSH/Telnet sessions so users can
 * export logs without unbounded memory growth.
 */
object SessionLog {
    private const val MAX_CHARS = 250_000
    private val buffers = ConcurrentHashMap<String, StringBuilder>()

    fun append(sessionId: String, text: String) {
        if (text.isEmpty()) return
        val sb = buffers.getOrPut(sessionId) { StringBuilder() }
        synchronized(sb) {
            sb.append(text)
            if (sb.length > MAX_CHARS) {
                sb.delete(0, sb.length - MAX_CHARS)
            }
        }
    }

    fun read(sessionId: String): String {
        val sb = buffers[sessionId] ?: return ""
        return synchronized(sb) { sb.toString() }
    }

    fun clear(sessionId: String) {
        buffers.remove(sessionId)
    }
}
