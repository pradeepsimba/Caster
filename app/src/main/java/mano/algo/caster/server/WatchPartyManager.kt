package mano.algo.caster.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class WatchPartyChatMessage(
    val id: Long,
    val sender: String,
    val text: String,
    val atMs: Long,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sender", sender)
        put("text", text)
        put("atMs", atMs)
    }
}

data class WatchPartyState(
    val active: Boolean = false,
    val mediaId: Long = 0L,
    val kind: String = "v",
    val mediaName: String = "",
    val positionSec: Double = 0.0,
    val playing: Boolean = false,
    val hostLabel: String = "",
    val hostLocked: Boolean = false,
    val lastReaction: String = "",
    val reactionBy: String = "",
    val reactionAtMs: Long = 0L,
    val chat: List<WatchPartyChatMessage> = emptyList(),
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
        put("hostLocked", hostLocked)
        put("lastReaction", lastReaction)
        put("reactionBy", reactionBy)
        put("reactionAtMs", reactionAtMs)
        put("chat", JSONArray().apply { chat.forEach { put(it.toJson()) } })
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

    private val updateLock = Object()
    @Volatile private var version = 0L

    private fun publish(next: WatchPartyState) {
        synchronized(updateLock) {
            _state.value = next
            version++
            updateLock.notifyAll()
        }
    }

    /** Blocks until the party state changes from [lastVersion] or [timeoutMs] elapses. */
    fun waitForUpdate(lastVersion: Long, timeoutMs: Long, stillOpen: () -> Boolean): Pair<Long, WatchPartyState> {
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(updateLock) {
            while (version == lastVersion && stillOpen()) {
                val remain = deadline - System.currentTimeMillis()
                if (remain <= 0L) break
                try {
                    updateLock.wait(minOf(remain, 1_000L))
                } catch (_: InterruptedException) {
                    break
                }
            }
            return version to _state.value
        }
    }

    fun start(mediaId: Long, kind: String, mediaName: String, hostLabel: String, positionSec: Double = 0.0, hostLocked: Boolean = false) {
        publish(
            WatchPartyState(
                active = true,
                mediaId = mediaId,
                kind = kind,
                mediaName = mediaName,
                positionSec = positionSec.coerceAtLeast(0.0),
                playing = true,
                hostLabel = hostLabel,
                hostLocked = hostLocked,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun canControl(current: WatchPartyState, callerLabel: String?): Boolean {
        if (!current.hostLocked) return true
        if (callerLabel.isNullOrBlank()) return false
        return callerLabel == current.hostLabel || callerLabel == "Phone"
    }

    fun setHostLocked(locked: Boolean, callerLabel: String): Boolean {
        val current = _state.value
        if (!current.active) return false
        if (current.hostLocked && !canControl(current, callerLabel)) return false
        publish(
            current.copy(
                hostLocked = locked,
                hostLabel = if (locked) callerLabel else current.hostLabel,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
        return true
    }

    fun sync(
        positionSec: Double,
        playing: Boolean,
        mediaId: Long? = null,
        kind: String? = null,
        mediaName: String? = null,
        hostLabel: String? = null,
    ): Boolean {
        val current = _state.value
        if (current.active && !canControl(current, hostLabel)) return false
        publish(
            current.copy(
                active = true,
                mediaId = mediaId ?: current.mediaId,
                kind = kind ?: current.kind,
                mediaName = mediaName ?: current.mediaName,
                positionSec = positionSec.coerceAtLeast(0.0),
                playing = playing,
                hostLabel = if (current.hostLocked) current.hostLabel else (hostLabel ?: current.hostLabel),
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
        return true
    }

    private var nextChatId = 1L

    fun react(emoji: String, byLabel: String): Boolean {
        val current = _state.value
        val clean = emoji.trim().take(8)
        if (!current.active || clean.isEmpty()) return false
        publish(
            current.copy(
                lastReaction = clean,
                reactionBy = byLabel,
                reactionAtMs = System.currentTimeMillis(),
            ),
        )
        return true
    }

    fun sendChat(text: String, byLabel: String): Boolean {
        val current = _state.value
        val clean = text.trim().take(240)
        if (!current.active || clean.isEmpty()) return false
        val msg = WatchPartyChatMessage(
            id = nextChatId++,
            sender = byLabel.ifBlank { "Guest" },
            text = clean,
            atMs = System.currentTimeMillis(),
        )
        val updated = (current.chat + msg).takeLast(50)
        publish(current.copy(chat = updated))
        return true
    }

    fun stop(callerLabel: String = "Phone"): Boolean {
        val current = _state.value
        if (current.active && !canControl(current, callerLabel)) return false
        publish(WatchPartyState())
        return true
    }
}
