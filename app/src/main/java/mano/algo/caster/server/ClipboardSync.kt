package mano.algo.caster.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Two-way clipboard sync buffer shared between the Android app, paired web browsers,
 * and active VNC/RDP/SSH sessions.
 */
object ClipboardSync {
    data class ClipEntry(
        val text: String,
        val source: String,
        val timestampMs: Long = System.currentTimeMillis(),
    )

    private val _latest = MutableStateFlow<ClipEntry?>(null)
    val latest: StateFlow<ClipEntry?> = _latest.asStateFlow()

    private val _history = MutableStateFlow<List<ClipEntry>>(emptyList())
    val history: StateFlow<List<ClipEntry>> = _history.asStateFlow()

    fun push(text: String, source: String) {
        if (text.isBlank()) return
        val trimmed = text.take(16_384)
        val entry = ClipEntry(trimmed, source)
        _latest.value = entry
        _history.value = (listOf(entry) + _history.value.filterNot { it.text == trimmed }).take(15)
    }

    fun clear() {
        _latest.value = null
        _history.value = emptyList()
    }
}
