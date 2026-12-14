package mano.algo.caster.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Countdown sleep timer that pauses active casting/remote playback and optionally stops sharing when it expires.
 */
object SleepTimer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs.asStateFlow()

    private var tickerJob: Job? = null

    fun start(minutes: Int, onExpire: () -> Unit) {
        cancel()
        if (minutes <= 0) return
        val endAt = System.currentTimeMillis() + minutes * 60_000L
        _remainingMs.value = minutes * 60_000L
        tickerJob = scope.launch {
            while (true) {
                val left = endAt - System.currentTimeMillis()
                if (left <= 0L) {
                    _remainingMs.value = null
                    onExpire()
                    break
                }
                _remainingMs.value = left
                delay(1000L)
            }
        }
    }

    fun cancel() {
        tickerJob?.cancel()
        tickerJob = null
        _remainingMs.value = null
    }
}
