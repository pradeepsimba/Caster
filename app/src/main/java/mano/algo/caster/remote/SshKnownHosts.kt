package mano.algo.caster.remote

import android.content.Context
import android.util.Base64
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.UserInfo
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Trust-On-First-Use (TOFU) SSH host key store.
 *
 * Persists host key fingerprints in `appContext.filesDir/ssh_known_hosts.json` so MITM key changes
 * on untrusted Wi-Fi networks are detected and rejected rather than silently accepted.
 */
object SshKnownHosts {

    private const val FILE_NAME = "ssh_known_hosts.json"

    data class VerificationResult(
        val status: Int,
        val host: String,
        val keyType: String,
        val sha256Fingerprint: String,
        val previousFingerprint: String? = null,
    )

    @Volatile
    var lastMismatch: VerificationResult? = null
        private set

    fun clearMismatch() {
        lastMismatch = null
    }

    fun sha256Fingerprint(key: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key)
        return "SHA256:" + digest.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun loadEntries(context: Context): MutableMap<String, Pair<String, String>> {
        val file = File(context.filesDir, FILE_NAME)
        val out = mutableMapOf<String, Pair<String, String>>()
        if (!file.exists()) return out
        runCatching {
            val json = JSONObject(file.readText())
            for (k in json.keys()) {
                val obj = json.optJSONObject(k) ?: continue
                val type = obj.optString("type")
                val b64 = obj.optString("key")
                if (type.isNotEmpty() && b64.isNotEmpty()) {
                    out[k] = type to b64
                }
            }
        }
        return out
    }

    @Synchronized
    fun saveEntries(context: Context, entries: Map<String, Pair<String, String>>) {
        val json = JSONObject()
        for ((host, pair) in entries) {
            json.put(host, JSONObject().put("type", pair.first).put("key", pair.second))
        }
        File(context.filesDir, FILE_NAME).writeText(json.toString())
    }

    @Synchronized
    fun removeHost(context: Context, host: String, port: Int) {
        val entries = loadEntries(context)
        val key = hostKeyId(host, port)
        if (entries.remove(key) != null || entries.remove(host) != null) {
            saveEntries(context, entries)
        }
        lastMismatch = null
    }

    fun hostKeyId(host: String, port: Int): String = if (port == 22) host else "[$host]:$port"

    fun repository(context: Context): HostKeyRepository = TofuHostKeyRepository(context.applicationContext)

    private class TofuHostKeyRepository(private val context: Context) : HostKeyRepository {
        override fun check(host: String, key: ByteArray): Int {
            val entries = loadEntries(context)
            val b64 = Base64.encodeToString(key, Base64.NO_WRAP)
            val existing = entries[host]
            if (existing == null) {
                // Trust On First Use: record the key on first connection
                entries[host] = "ssh" to b64
                saveEntries(context, entries)
                lastMismatch = null
                return HostKeyRepository.OK
            }
            if (existing.second == b64) {
                lastMismatch = null
                return HostKeyRepository.OK
            }
            val oldBytes = runCatching { Base64.decode(existing.second, Base64.NO_WRAP) }.getOrNull()
            lastMismatch = VerificationResult(
                status = HostKeyRepository.CHANGED,
                host = host,
                keyType = existing.first,
                sha256Fingerprint = sha256Fingerprint(key),
                previousFingerprint = oldBytes?.let { sha256Fingerprint(it) },
            )
            return HostKeyRepository.CHANGED
        }

        override fun add(hostkey: HostKey, ui: UserInfo?) {
            val entries = loadEntries(context)
            val b64 = hostkey.key
            entries[hostkey.host] = hostkey.type to b64
            saveEntries(context, entries)
        }

        override fun remove(host: String, type: String?) {
            val entries = loadEntries(context)
            if (entries.remove(host) != null) saveEntries(context, entries)
        }

        override fun remove(host: String, type: String?, key: ByteArray?) = remove(host, type)

        override fun getKnownHostsRepositoryID(): String = "caster-tofu"

        override fun getHostKey(): Array<HostKey> = emptyArray()

        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }
}
