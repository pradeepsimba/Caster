package mano.algo.caster.security

import android.content.Context
import mano.algo.caster.remote.ConnectionCodec
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.SshSnippetCodec
import mano.algo.caster.remote.SshSnippetStore
import mano.algo.caster.server.AutomationCodec
import mano.algo.caster.server.AutomationStore
import mano.algo.caster.tv.TvMacroStore
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSummary(
    val connections: Int,
    val snippets: Int,
    val automations: Int,
    val tvMacros: Int,
)

/**
 * Passphrase-encrypted export and import of Caster's saved connections, SSH snippets,
 * automation scenes, and TV macros using PBKDF2-HMAC-SHA256 + AES-256-GCM.
 */
object BackupManager {
    private const val HEADER = "CASTER_BACKUP_V1"
    private const val KDF_ALGO = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun encryptPayload(plaintext: String, passphrase: String): String {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return listOf(
            HEADER,
            toHex(salt),
            toHex(iv),
            toHex(ct),
        ).joinToString(":")
    }

    fun decryptPayload(bundle: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty." }
        val parts = bundle.trim().split(':')
        require(parts.size == 4 && parts[0] == HEADER) { "Unrecognized backup format." }
        val salt = fromHex(parts[1])
        val iv = fromHex(parts[2])
        val ct = fromHex(parts[3])
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES && ct.isNotEmpty()) {
            "Corrupted backup header."
        }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private fun fromHex(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Invalid hex encoding." }
        return ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, KDF_ITERATIONS, KEY_BITS)
        val bytes = SecretKeyFactory.getInstance(KDF_ALGO).generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun exportBundle(context: Context, passphrase: String): String {
        val app = context.applicationContext
        ConnectionStore.init(app)
        SshSnippetStore.ensureLoaded(app)
        AutomationStore.ensureLoaded(app)
        TvMacroStore.init(app)

        val tvMacrosRaw = app.getSharedPreferences(TvMacroStore.PREFS, Context.MODE_PRIVATE)
            .getString("macros_json", "")
            .orEmpty()

        val root = JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("connections", ConnectionCodec.encode(ConnectionStore.profiles.value))
            put("snippets", SshSnippetCodec.encode(SshSnippetStore.snippets.value))
            put("automations", AutomationCodec.encode(AutomationStore.scenes.value))
            put("tvMacros", tvMacrosRaw)
        }
        return encryptPayload(root.toString(), passphrase)
    }

    fun importBundle(context: Context, bundle: String, passphrase: String): BackupSummary {
        val app = context.applicationContext
        val json = decryptPayload(bundle, passphrase)
        val root = JSONObject(json)

        ConnectionStore.init(app)
        SshSnippetStore.ensureLoaded(app)
        AutomationStore.ensureLoaded(app)
        TvMacroStore.init(app)

        val importedConnections = ConnectionCodec.decode(root.optString("connections", ""))
        importedConnections.forEach { ConnectionStore.save(it) }

        val existingSnippets = SshSnippetStore.snippets.value.map { it.label to it.command }.toSet()
        val importedSnippets = SshSnippetCodec.decode(root.optString("snippets", ""))
        var addedSnippets = 0
        importedSnippets.forEach { s ->
            if ((s.label to s.command) !in existingSnippets) {
                SshSnippetStore.add(app, s.label, s.command)
                addedSnippets++
            }
        }

        val importedScenes = AutomationCodec.decode(root.optString("automations", ""))
        importedScenes.forEach { AutomationStore.add(app, it) }

        val existingMacros = TvMacroStore.macros.value.map { it.name }.toSet()
        val importedMacros = TvMacroStore.parse(root.optString("tvMacros", ""))
        var addedMacros = 0
        importedMacros.forEach { m ->
            if (m.name !in existingMacros) {
                TvMacroStore.add(m.name, m.keys)
                addedMacros++
            }
        }

        return BackupSummary(
            connections = importedConnections.size,
            snippets = addedSnippets,
            automations = importedScenes.size,
            tvMacros = addedMacros,
        )
    }
}
