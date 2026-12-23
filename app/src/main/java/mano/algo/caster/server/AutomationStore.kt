package mano.algo.caster.server

import kotlinx.coroutines.flow.first
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import mano.algo.caster.tv.TvApp
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.tv.WakeOnLan
import java.util.UUID

data class AutomationScene(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val wolMac: String = "",
    val startMediaServer: Boolean = true,
    val tvIp: String = "",
    val tvApp: String = "",
    val webhookUrl: String = "",
)

internal object AutomationCodec {
    private const val RECORD_SEP = '\u001E'
    private const val FIELD_SEP = '\u001F'

    fun encode(items: List<AutomationScene>): String =
        items.joinToString(RECORD_SEP.toString()) { s ->
            listOf(
                escape(s.id),
                escape(s.name),
                escape(s.wolMac),
                if (s.startMediaServer) "1" else "0",
                escape(s.tvIp),
                escape(s.tvApp),
                escape(s.webhookUrl),
            ).joinToString(FIELD_SEP.toString())
        }

    fun decode(raw: String): List<AutomationScene> {
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { rec ->
            val p = rec.split(FIELD_SEP)
            if (p.size < 6) return@mapNotNull null
            val name = unescape(p[1])
            if (name.isBlank()) return@mapNotNull null
            AutomationScene(
                id = unescape(p[0]).ifBlank { UUID.randomUUID().toString() },
                name = name,
                wolMac = unescape(p[2]),
                startMediaServer = p[3] == "1",
                tvIp = unescape(p[4]),
                tvApp = unescape(p[5]),
                webhookUrl = p.getOrNull(6)?.let(::unescape).orEmpty(),
            )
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
 * Stores 1-tap "Movie Night" style automation scenes combining WoL, Media Server start, and TV Remote actions.
 */
object AutomationStore {
    private const val PREFS = "caster_automation"
    private const val KEY_SCENES = "scenes"

    val defaultScenes = listOf(
        AutomationScene(
            id = "builtin-movie-night",
            name = "Movie Night (Start Sharing)",
            startMediaServer = true,
        ),
    )

    private val _scenes = MutableStateFlow(defaultScenes)
    val scenes: StateFlow<List<AutomationScene>> = _scenes.asStateFlow()

    @Volatile private var loaded = false

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SCENES, null)
        _scenes.value = if (raw == null) defaultScenes else AutomationCodec.decode(raw)
        loaded = true
    }

    fun add(context: Context, scene: AutomationScene) {
        ensureLoaded(context)
        if (scene.name.isBlank()) return
        persist(context, listOf(scene) + _scenes.value.filterNot { it.id == scene.id })
    }

    fun remove(context: Context, id: String) {
        ensureLoaded(context)
        persist(context, _scenes.value.filterNot { it.id == id })
    }

    suspend fun run(context: Context, scene: AutomationScene): String {
        val actions = ArrayList<String>()
        if (scene.wolMac.isNotBlank()) {
            val targetHost = scene.tvIp.trim().ifBlank { "255.255.255.255" }
            val sent = runCatching { WakeOnLan.send(scene.wolMac.trim(), targetHost) }.isSuccess
            actions += if (sent) "WoL sent" else "WoL failed"
        }
        if (scene.startMediaServer) {
            MediaServerService.start(context)
            actions += "Sharing started"
        }
        if (scene.tvIp.isNotBlank()) {
            TvRemote.connect(context, scene.tvIp.trim())
            actions += "TV connecting"
        }
        if (scene.tvApp.isNotBlank()) {
            val app = TvApp.entries.firstOrNull { it.name.equals(scene.tvApp, ignoreCase = true) }
            if (app != null) {
                // connect() returns at once; an app can only be launched after the TV has answered.
                val settled = kotlinx.coroutines.withTimeoutOrNull(10_000) {
                    TvRemote.state.first { it !is TvRemote.State.Connecting }
                }
                if (scene.tvIp.isBlank() || settled is TvRemote.State.Connected) {
                    TvRemote.launchApp(app)
                    actions += "Launched ${app.name}"
                } else {
                    actions += "TV not ready, ${app.name} not launched"
                }
            }
        }
        if (scene.webhookUrl.isNotBlank()) {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val conn = (java.net.URL(scene.webhookUrl.trim()).openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = 3_000
                        readTimeout = 3_000
                        setRequestProperty("Content-Type", "application/json")
                    }
                    try {
                        val body = """{"scene":"${scene.name.replace("\"", "\\\"")}"}""".toByteArray(Charsets.UTF_8)
                        conn.outputStream.use { it.write(body) }
                        val code = conn.responseCode
                        if (code !in 200..299) runCatching { conn.errorStream?.close() }
                        code in 200..299
                    } finally {
                        conn.disconnect()
                    }
                }.getOrDefault(false)
            }
            actions += if (ok) "Webhook sent" else "Webhook failed"
        }
        return actions.joinToString(" · ").ifEmpty { "Done" }
    }

    private fun persist(context: Context, list: List<AutomationScene>) {
        _scenes.value = list
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCENES, AutomationCodec.encode(list))
            .apply()
    }
}
