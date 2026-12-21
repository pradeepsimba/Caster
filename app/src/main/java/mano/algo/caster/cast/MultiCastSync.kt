package mano.algo.caster.cast

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class SyncSnapshot(
    val active: Boolean = false,
    val mediaTitle: String = "",
    val hostPositionMs: Long = 0L,
    val playing: Boolean = false,
    val updatedAtMs: Long = 0L,
    val targetCount: Int = 0,
)

/**
 * Coordinates playback timeline sync across Cast, DLNA, and browser Watch Party clients.
 */
object MultiCastSync {
    const val DRIFT_RESYNC_MS = 1_500L

    private val _state = MutableStateFlow(SyncSnapshot())
    val state: StateFlow<SyncSnapshot> = _state.asStateFlow()

    fun updateHost(mediaTitle: String, positionMs: Long, playing: Boolean, targetCount: Int) {
        _state.value = SyncSnapshot(
            active = true,
            mediaTitle = mediaTitle,
            hostPositionMs = positionMs.coerceAtLeast(0L),
            playing = playing,
            updatedAtMs = System.currentTimeMillis(),
            targetCount = targetCount.coerceAtLeast(0),
        )
    }

    fun stop() {
        _state.value = SyncSnapshot()
    }

    /** True when a follower device has drifted beyond [thresholdMs] from the host timeline. */
    fun needsResync(followerPositionMs: Long, hostPositionMs: Long, thresholdMs: Long = DRIFT_RESYNC_MS): Boolean =
        abs(followerPositionMs - hostPositionMs) > thresholdMs
}
