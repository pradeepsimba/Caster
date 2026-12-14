package mano.algo.caster.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class WatchPartyState(
    val active: Boolean = false,
    val mediaId: Long = 0L,
    val kind: String = "v",
    val mediaName: String = "",
    val positionSec: Double = 0.0,
    val playing: Boolean = false,
    val hostLabel: String = "",
    val updatedAtMs: Long = 0L,
) {
    /** Estimated playback position at [nowMs] accounting for elapsed wall-clock time while playing. */
    fun estimatedPositionSec(nowMs: Long = System.currentTimeMillis()): Double {
        if (!playing || updatedAtMs <= 0L) return positionSec
        val elapsedSec = ((nowMs - updatedAtMs).coerceAtLeast(0L)) / 1000.0
        return positionSec + elapsedSec
    }

    fun toJson(nowMs: Long = System.currentTimeMillis()): JSONObject = JSONObject().apply {
        put("active", active)
        put("mediaId", mediaId)
        put("kind", kind)
        put("mediaName", mediaName)
        put("positionSec", estimatedPositionSec(nowMs))
        put("playing", playing)
        put("hostLabel", hostLabel)
        put("updatedAtMs", updatedAtMs)
        put("serverTimeMs", nowMs)
    }
}

/**
 * Coordinates synced "Watch Party" playback across multiple paired browsers/TVs.
 */
object WatchPartyManager {
    private val _state = MutableStateFlow(WatchPartyState())
    val state: StateFlow<WatchPartyState> = _state.asStateFlow()

    fun start(mediaId: Long, kind: String, mediaName: String, hostLabel: String, positionSec: Double = 0.0) {
        _state.value = WatchPartyState(
            active = true,
            mediaId = mediaId,
            kind = kind,
            mediaName = mediaName,
            positionSec = positionSec.coerceAtLeast(0.0),
            playing = true,
            hostLabel = hostLabel,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    fun sync(positionSec: Double, playing: Boolean, mediaId: Long? = null, kind: String? = null, mediaName: String? = null, hostLabel: String? = null) {
        val current = _state.value
        _state.value = current.copy(
            active = true,
            mediaId = mediaId ?: current.mediaId,
            kind = kind ?: current.kind,
            mediaName = mediaName ?: current.mediaName,
            positionSec = positionSec.coerceAtLeast(0.0),
            playing = playing,
            hostLabel = hostLabel ?: current.hostLabel,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    fun stop() {
        _state.value = WatchPartyState()
    }
}
