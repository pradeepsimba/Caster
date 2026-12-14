package mano.algo.caster.server

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PlaylistItem(
    val id: Long,
    val kind: String = "v",
    val name: String,
)

data class Playlist(
    val id: String,
    val name: String,
    val items: List<PlaylistItem> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Custom user playlists persisted in SharedPreferences (`caster_playlists`) and exposed as a [StateFlow]
 * for both the Android UI and the web player API.
 */
object PlaylistStore {
    internal const val PREFS = "caster_playlists"
    private const val KEY_DATA = "playlists_json"

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    @Volatile private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            _playlists.value = parseList(p.getString(KEY_DATA, null).orEmpty())
        }
    }

    fun create(name: String, initialItems: List<PlaylistItem> = emptyList()): Playlist {
        val clean = name.trim().ifEmpty { "Playlist" }.take(60)
        val created = Playlist(
            id = UUID.randomUUID().toString().take(8),
            name = clean,
            items = initialItems,
        )
        update { list -> list + created }
        return created
    }

    fun rename(id: String, newName: String) {
        val clean = newName.trim().take(60)
        if (clean.isEmpty()) return
        update { list -> list.map { if (it.id == id) it.copy(name = clean) else it } }
    }

    fun delete(id: String) {
        update { list -> list.filterNot { it.id == id } }
    }

    fun addItem(playlistId: String, item: PlaylistItem) {
        update { list ->
            list.map { pl ->
                if (pl.id != playlistId) pl
                else if (pl.items.any { it.id == item.id && it.kind == item.kind }) pl
                else pl.copy(items = pl.items + item)
            }
        }
    }

    fun removeItem(playlistId: String, mediaId: Long, kind: String) {
        update { list ->
            list.map { pl ->
                if (pl.id != playlistId) pl
                else pl.copy(items = pl.items.filterNot { it.id == mediaId && it.kind == kind })
            }
        }
    }

    fun moveItem(playlistId: String, fromIndex: Int, toIndex: Int) {
        update { list ->
            list.map { pl ->
                if (pl.id != playlistId) pl
                else if (fromIndex !in pl.items.indices || toIndex !in pl.items.indices || fromIndex == toIndex) pl
                else {
                    val mutable = pl.items.toMutableList()
                    val moved = mutable.removeAt(fromIndex)
                    mutable.add(toIndex, moved)
                    pl.copy(items = mutable)
                }
            }
        }
    }

    fun toJsonArray(list: List<Playlist> = _playlists.value): JSONArray = JSONArray().apply {
        list.forEach { pl ->
            put(JSONObject().apply {
                put("id", pl.id)
                put("name", pl.name)
                put("createdAt", pl.createdAt)
                put("items", JSONArray().apply {
                    pl.items.forEach { item ->
                        put(JSONObject().apply {
                            put("id", item.id)
                            put("kind", item.kind)
                            put("name", item.name)
                        })
                    }
                })
            })
        }
    }

    internal fun parseList(raw: String): List<Playlist> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name", "Playlist")
                    val createdAt = obj.optLong("createdAt", 0L)
                    val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                    val items = buildList(itemsArr.length()) {
                        for (j in 0 until itemsArr.length()) {
                            val it = itemsArr.optJSONObject(j) ?: continue
                            val mid = it.optLong("id", -1L)
                            if (mid < 0L) continue
                            add(PlaylistItem(mid, it.optString("kind", "v"), it.optString("name", "")))
                        }
                    }
                    add(Playlist(id, name, items, createdAt))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun update(transform: (List<Playlist>) -> List<Playlist>) {
        synchronized(this) {
            val next = transform(_playlists.value)
            _playlists.value = next
            prefs?.edit()?.putString(KEY_DATA, toJsonArray(next).toString())?.apply()
        }
    }
}
