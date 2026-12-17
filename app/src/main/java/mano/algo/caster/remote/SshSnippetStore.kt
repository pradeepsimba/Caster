package mano.algo.caster.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class SshSnippet(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val command: String,
)

internal object SshSnippetCodec {
    private const val RECORD_SEP = '\u001E'
    private const val FIELD_SEP = '\u001F'

    fun encode(items: List<SshSnippet>): String =
        items.joinToString(RECORD_SEP.toString()) { item ->
            listOf(escape(item.id), escape(item.label), escape(item.command)).joinToString(FIELD_SEP.toString())
        }

    fun decode(raw: String): List<SshSnippet> {
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { rec ->
            val parts = rec.split(FIELD_SEP)
            if (parts.size < 3) return@mapNotNull null
            val label = unescape(parts[1])
            val cmd = unescape(parts[2])
            if (label.isBlank() || cmd.isBlank()) return@mapNotNull null
            SshSnippet(id = unescape(parts[0]).ifBlank { UUID.randomUUID().toString() }, label = label, command = cmd)
        }
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\")
            .replace(RECORD_SEP.toString(), "\\r")
            .replace(FIELD_SEP.toString(), "\\f")

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> sb.append('\\')
                    'r' -> sb.append(RECORD_SEP)
                    'f' -> sb.append(FIELD_SEP)
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

/**
 * Persists reusable SSH command snippets for quick 1-tap execution from [SshTerminalScreen].
 */
object SshSnippetStore {
    private const val PREFS = "caster_ssh_snippets"
    private const val KEY_LIST = "snippets"

    val defaultSnippets = listOf(
        SshSnippet(id = "builtin-disk", label = "Disk Usage", command = "df -h"),
        SshSnippet(id = "builtin-ports", label = "Open Ports", command = "ss -tulpn"),
        SshSnippet(id = "builtin-docker", label = "Docker Containers", command = "docker ps --format 'table {{.Names}}\\t{{.Status}}'"),
        SshSnippet(id = "builtin-sys", label = "System Load", command = "uptime && free -h"),
        SshSnippet(id = "builtin-logs", label = "Recent Logs", command = "journalctl -n 40 --no-pager"),
    )

    private val _snippets = MutableStateFlow(defaultSnippets)
    val snippets: StateFlow<List<SshSnippet>> = _snippets.asStateFlow()

    @Volatile private var loaded = false

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null)
        _snippets.value = if (raw == null) defaultSnippets else SshSnippetCodec.decode(raw)
        loaded = true
    }

    fun add(context: Context, label: String, command: String) {
        ensureLoaded(context)
        val cleanLabel = label.trim()
        val cleanCmd = command.trim()
        if (cleanLabel.isEmpty() || cleanCmd.isEmpty()) return
        val updated = listOf(SshSnippet(label = cleanLabel, command = cleanCmd)) + _snippets.value
        persist(context, updated)
    }

    fun remove(context: Context, id: String) {
        ensureLoaded(context)
        persist(context, _snippets.value.filterNot { it.id == id })
    }

    private fun persist(context: Context, list: List<SshSnippet>) {
        _snippets.value = list
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, SshSnippetCodec.encode(list))
            .apply()
    }
}
