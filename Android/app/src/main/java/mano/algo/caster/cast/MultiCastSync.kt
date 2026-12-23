package mano.algo.caster.cast

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import mano.algo.caster.server.WatchPartyManager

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
    private val _state = MutableStateFlow(SyncSnapshot())
    val state: StateFlow<SyncSnapshot> = _state.asStateFlow()

    @Volatile private var dlnaFollowers: List<DlnaRenderer> = emptyList()
    @Volatile private var lastPlaying: Boolean? = null

    /** Registers DLNA renderers that should follow Cast host seek/play/pause/stop events. */
    fun setDlnaFollowers(renderers: List<DlnaRenderer>) {
        dlnaFollowers = renderers.toList()
    }

    fun updateHost(mediaTitle: String, positionMs: Long, playing: Boolean, targetCount: Int) {
        val clampedMs = positionMs.coerceAtLeast(0L)
        val followers = dlnaFollowers
        val totalTargets = targetCount.coerceAtLeast(0) + followers.size
        val prevPlaying = lastPlaying
        lastPlaying = playing

        _state.value = SyncSnapshot(
            active = true,
            mediaTitle = mediaTitle,
            hostPositionMs = clampedMs,
            playing = playing,
            updatedAtMs = System.currentTimeMillis(),
            targetCount = totalTargets,
        )

        // Fan out to active Watch Party clients (if a party is running)
        if (WatchPartyManager.state.value.active) {
            WatchPartyManager.sync(
                positionSec = clampedMs / 1000.0,
                playing = playing,
                mediaName = mediaTitle.ifBlank { null },
                hostLabel = "Phone",
            )
        }

        // Fan out to any registered DLNA follower renderers
        for (renderer in followers) {
            DlnaRendererClient.seekTo(renderer, clampedMs)
            if (prevPlaying != playing) {
                if (playing) DlnaRendererClient.resume(renderer)
                else DlnaRendererClient.pause(renderer)
            }
        }
    }

    /** Stops the DLNA TVs that were following the cast; a running Watch Party is left alone. */
    fun stopFollowers() {
        dlnaFollowers.forEach { DlnaRendererClient.stop(it) }
    }

    fun stop() {
        lastPlaying = null
        val followers = dlnaFollowers
        _state.value = SyncSnapshot()
        if (WatchPartyManager.state.value.active) {
            WatchPartyManager.stop("Phone")
        }
        for (renderer in followers) {
            DlnaRendererClient.stop(renderer)
        }
    }
}
