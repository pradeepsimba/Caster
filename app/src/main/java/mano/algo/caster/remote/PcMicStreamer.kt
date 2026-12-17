package mano.algo.caster.remote

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Streams 16 kHz mono 16-bit PCM from the phone's microphone into an in-memory queue
 * so the paired PC Remote desktop app can fetch and play it via `/api/pc-remote/audio`.
 */
object PcMicStreamer {
    private const val SAMPLE_RATE = 16_000
    private const val MAX_CHUNKS = 40

    private val _streaming = MutableStateFlow(false)
    val streaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private val queue = ConcurrentLinkedQueue<ByteArray>()
    @Volatile private var recorder: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(context: Context): Boolean {
        if (_streaming.value) return true
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return false
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return false
        val rec = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        }.getOrNull() ?: return false
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        queue.clear()
        recorder = rec
        _streaming.value = true
        rec.startRecording()
        readerThread = Thread({
            val buf = ByteArray(3200) // ~100ms at 16kHz 16-bit mono
            while (_streaming.value) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    queue.offer(buf.copyOf(n))
                    while (queue.size > MAX_CHUNKS) queue.poll()
                }
            }
        }, "CasterPcMic").apply { isDaemon = true; start() }
        return true
    }

    @Volatile private var readerThread: Thread? = null

    fun stop() {
        _streaming.value = false
        val rec = recorder
        recorder = null
        val t = readerThread
        readerThread = null
        runCatching { rec?.stop() }
        runCatching { t?.join(250) }
        runCatching { rec?.release() }
        queue.clear()
    }

    fun drainPcm(): ByteArray {
        if (queue.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream(8192)
        while (true) {
            val chunk = queue.poll() ?: break
            out.write(chunk)
        }
        return out.toByteArray()
    }
}
