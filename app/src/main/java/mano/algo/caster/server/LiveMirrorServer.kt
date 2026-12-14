package mano.algo.caster.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Holds the latest JPEG frame for Live Screen / Camera Mirroring and streams it as `multipart/x-mixed-replace`
 * MJPEG over HTTP at `/api/live.mjpeg`.
 */
object LiveMirrorServer {
    const val BOUNDARY = "casterframe"

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _screenActive = MutableStateFlow(false)
    val screenActive: StateFlow<Boolean> = _screenActive.asStateFlow()

    fun setScreenActive(enabled: Boolean) {
        _screenActive.value = enabled
        if (enabled) setActive(true)
        else if (!CameraMirrorController.running.value) setActive(false)
    }

    @Volatile private var latestJpeg: ByteArray? = null
    @Volatile private var frameSeq: Long = 0L
    private val frameLock = Object()

    fun setActive(enabled: Boolean) {
        _active.value = enabled
        if (!enabled) {
            synchronized(frameLock) {
                latestJpeg = null
                frameLock.notifyAll()
            }
        }
    }

    fun publishJpeg(jpeg: ByteArray) {
        if (!_active.value) return
        synchronized(frameLock) {
            latestJpeg = jpeg
            frameSeq++
            frameLock.notifyAll()
        }
    }

    /** Returns an MJPEG [InputStream] that emits frames until [stillAllowed] returns false or mirroring stops. */
    fun openMjpegStream(stillAllowed: () -> Boolean): InputStream {
        return object : InputStream() {
            private var buf: ByteArray = ByteArray(0)
            private var pos = 0
            private var lastSeq = -1L
            private val closed = AtomicBoolean(false)

            override fun read(): Int {
                val one = ByteArray(1)
                val n = read(one, 0, 1)
                return if (n < 0) -1 else one[0].toInt() and 0xFF
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (closed.get() || !_active.value || !stillAllowed()) return -1
                if (pos >= buf.size) {
                    val next = nextPart() ?: return -1
                    buf = next
                    pos = 0
                }
                val count = minOf(len, buf.size - pos)
                System.arraycopy(buf, pos, b, off, count)
                pos += count
                return count
            }

            private fun nextPart(): ByteArray? {
                val jpeg: ByteArray? = synchronized(frameLock) {
                    while (_active.value && !closed.get() && stillAllowed() && frameSeq == lastSeq) {
                        try {
                            frameLock.wait(500)
                        } catch (_: InterruptedException) {
                            return null
                        }
                    }
                    if (!_active.value || closed.get() || !stillAllowed()) return null
                    lastSeq = frameSeq
                    latestJpeg
                }
                val payload = jpeg ?: return ByteArray(0)
                val header = "--$BOUNDARY\r\nContent-Type: image/jpeg\r\nContent-Length: ${payload.size}\r\n\r\n"
                    .toByteArray(Charsets.US_ASCII)
                val out = ByteArrayOutputStream(header.size + payload.size + 2)
                try {
                    out.write(header)
                    out.write(payload)
                    out.write('\r'.code)
                    out.write('\n'.code)
                } catch (_: IOException) {
                    return null
                }
                return out.toByteArray()
            }

            override fun close() {
                closed.set(true)
                synchronized(frameLock) { frameLock.notifyAll() }
            }
        }
    }
}
