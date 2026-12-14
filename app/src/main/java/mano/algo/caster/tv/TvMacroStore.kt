package mano.algo.caster.tv

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TvMacro(
    val id: String,
    val name: String,
    val keys: List<Int>,
)

/**
 * Custom multi-step remote macro buttons persisted in `caster_macros`.
 */
object TvMacroStore {
    internal const val PREFS = "caster_macros"
    private const val KEY_MACROS = "macros_json"

    private val DEFAULT_MACROS = listOf(
        TvMacro("default_home_ok", "Home & Select", listOf(TvKey.HOME, TvKey.OK)),
        TvMacro("default_mute_pause", "Mute & Pause", listOf(TvKey.MUTE, TvKey.PLAY_PAUSE)),
        TvMacro("default_vol_up3", "Vol +3", listOf(TvKey.VOLUME_UP, TvKey.VOLUME_UP, TvKey.VOLUME_UP)),
    )

    private val _macros = MutableStateFlow(DEFAULT_MACROS)
    val macros: StateFlow<List<TvMacro>> = _macros.asStateFlow()

    @Volatile private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            val raw = p.getString(KEY_MACROS, null)
            if (raw != null) {
                _macros.value = parse(raw)
            }
        }
    }

    fun add(name: String, keys: List<Int>) {
        if (keys.isEmpty()) return
        val clean = name.trim().ifEmpty { "Macro" }.take(30)
        val macro = TvMacro(UUID.randomUUID().toString().take(8), clean, keys)
        save(_macros.value + macro)
    }

    fun delete(id: String) {
        save(_macros.value.filterNot { it.id == id })
    }

    private fun save(list: List<TvMacro>) {
        _macros.value = list
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("keys", JSONArray(m.keys))
            })
        }
        prefs?.edit()?.putString(KEY_MACROS, arr.toString())?.apply()
    }

    internal fun parse(raw: String): List<TvMacro> = runCatching {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = o.optString("name", "Macro")
                val keysArr = o.optJSONArray("keys") ?: JSONArray()
                val keys = buildList(keysArr.length()) {
                    for (j in 0 until keysArr.length()) add(keysArr.optInt(j))
                }
                if (keys.isNotEmpty()) add(TvMacro(id, name, keys))
            }
        }
    }.getOrDefault(DEFAULT_MACROS)
}
