package mano.algo.caster.server

import java.io.FilterInputStream
import java.io.InputStream

/**
 * Token-bucket throttled [InputStream] that caps read throughput to [kbps] kilobits/second.
 * When [kbps] <= 0, no throttling is applied.
 */
class ThrottledInputStream(
    input: InputStream,
    private val kbps: Int,
) : FilterInputStream(input) {
    private val bytesPerMs: Double = if (kbps > 0) (kbps * 1000.0 / 8.0) / 1000.0 else 0.0
    private var windowStartMs = System.currentTimeMillis()
    private var bytesInWindow = 0L

    override fun read(): Int {
        throttle(1)
        val b = super.read()
        if (b >= 0) bytesInWindow++
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (bytesPerMs <= 0.0) return super.read(b, off, len)
        val chunk = minOf(len, maxOf(1024, (bytesPerMs * 100).toInt()))
        throttle(chunk)
        val n = super.read(b, off, chunk)
        if (n > 0) bytesInWindow += n
        return n
    }

    private fun throttle(requestedBytes: Int) {
        if (bytesPerMs <= 0.0) return
        val now = System.currentTimeMillis()
        val elapsed = (now - windowStartMs).coerceAtLeast(1L)
        if (elapsed >= 1000L) {
            windowStartMs = now
            bytesInWindow = 0L
            return
        }
        val expectedMs = ((bytesInWindow + requestedBytes) / bytesPerMs).toLong()
        val sleepMs = expectedMs - elapsed
        if (sleepMs in 1L..1000L) {
            try {
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }
}
