package mano.algo.caster.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Files the owner chose to send to the paired PC. The phone is the server, so it can't push: the PC app asks for this
 * list, downloads each file and reports it done. Held in memory only, as the read permission on a picked file ends with
 * the app's process.
 */
object PcOutbox {
    private class Item(val id: String, val name: String, val size: Long, val uri: Uri)

    private const val MAX_WAITING = 100
    private val items = mutableListOf<Item>()

    /** Queues [uris] and returns how many were added. */
    fun add(context: Context, uris: List<Uri>): Int {
        val added = uris.map { uri -> describe(context, uri) }
        return synchronized(items) {
            val room = added.take((MAX_WAITING - items.size).coerceAtLeast(0))
            items.addAll(room)
            room.size
        }
    }

    fun uriOf(id: String): Uri? = synchronized(items) { items.firstOrNull { it.id == id }?.uri }

    fun remove(id: String): Boolean = synchronized(items) { items.removeAll { it.id == id } }

    fun json(): String = synchronized(items) {
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("size", it.size)) }
        JSONObject().put("files", array).toString()
    }

    private fun describe(context: Context, uri: Uri): Item {
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    it.getString(0)?.let { shown -> name = shown }
                    if (!it.isNull(1)) size = it.getLong(1)
                }
            }
        }
        return Item(UUID.randomUUID().toString(), name, size, uri)
    }
}
