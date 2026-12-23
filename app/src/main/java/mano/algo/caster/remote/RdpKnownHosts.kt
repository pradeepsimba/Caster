package mano.algo.caster.remote

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Trust-On-First-Use (TOFU) TLS certificate fingerprint store for RDP hosts.
 *
 * Persists host certificate fingerprints in `filesDir/rdp_known_hosts.json` so unexpected
 * certificate changes on untrusted networks are flagged instead of silently accepted.
 */
object RdpKnownHosts {
    private const val FILE_NAME = "rdp_known_hosts.json"

    enum class Status { TRUSTED, FIRST_USE, CHANGED }

    data class Mismatch(
        val host: String,
        val port: Int,
        val oldFingerprint: String,
        val newFingerprint: String,
        val subject: String,
    )

    @Volatile
    var lastMismatch: Mismatch? = null
        private set

    fun clearMismatch() {
        lastMismatch = null
    }

    fun hostKeyId(host: String, port: Int): String = if (port == 3389) host else "[$host]:$port"

    @Synchronized
    fun verify(context: Context, host: String, port: Int, fingerprint: String, subject: String): Status {
        if (fingerprint.isBlank()) return Status.FIRST_USE
        val entries = loadEntries(context)
        val id = hostKeyId(host, port)
        val stored = entries[id]
        if (stored == null) {
            entries[id] = fingerprint
            saveEntries(context, entries)
            lastMismatch = null
            return Status.FIRST_USE
        }
        if (stored.equals(fingerprint, ignoreCase = true)) {
            lastMismatch = null
            return Status.TRUSTED
        }
        lastMismatch = Mismatch(host, port, stored, fingerprint, subject)
        return Status.CHANGED
    }

    @Synchronized
    fun trustHost(context: Context, host: String, port: Int, fingerprint: String) {
        if (fingerprint.isBlank()) return
        val entries = loadEntries(context)
        entries[hostKeyId(host, port)] = fingerprint
        saveEntries(context, entries)
        lastMismatch = null
    }

    @Synchronized
    fun removeHost(context: Context, host: String, port: Int) {
        val entries = loadEntries(context)
        val id = hostKeyId(host, port)
        if (entries.remove(id) != null || entries.remove(host) != null) {
            saveEntries(context, entries)
        }
        lastMismatch = null
    }

    @Synchronized
    private fun loadEntries(context: Context): MutableMap<String, String> {
        val file = File(context.filesDir, FILE_NAME)
        val out = mutableMapOf<String, String>()
        if (!file.exists()) return out
        runCatching {
            val json = JSONObject(file.readText())
            for (k in json.keys()) {
                val fp = json.optString(k)
                if (fp.isNotBlank()) out[k] = fp
            }
        }
        return out
    }

    @Synchronized
    private fun saveEntries(context: Context, entries: Map<String, String>) {
        val json = JSONObject()
        for ((k, v) in entries) json.put(k, v)
        File(context.filesDir, FILE_NAME).writeText(json.toString())
    }
}
