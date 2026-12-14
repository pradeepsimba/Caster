package mano.algo.caster.remote

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Supported remote connection protocols. */
enum class RemoteProtocol(val label: String, val defaultPort: Int) {
    SSH("SSH / SFTP", 22),
    RDP("RDP (Desktop)", 3389),
    VNC("VNC (Desktop)", 5900),
    TELNET("Telnet / Raw", 23),
    WEBDAV("WebDAV", 8080),
    FTP("FTP (Files)", 21),
}

/** Authentication mechanism for a remote profile. */
enum class AuthMethod(val label: String) {
    PASSWORD("Password"),
    PRIVATE_KEY("Private Key (.pem)"),
}

/**
 * Saved remote server or desktop connection profile.
 * Sensitive fields ([password], [privateKeyPem], [passphrase]) are encrypted at rest via [SecretBox].
 */
data class ConnectionProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: RemoteProtocol,
    val host: String,
    val port: Int = protocol.defaultPort,
    val username: String,
    val authMethod: AuthMethod = AuthMethod.PASSWORD,
    val password: String = "",
    val privateKeyPem: String = "",
    val passphrase: String = "",
    val rdpDomain: String = "",
    val rdpWidth: Int = 1920,
    val rdpHeight: Int = 1080,
    val lastConnectedMs: Long = 0L,
    val macAddress: String = "",
    val sshTunnels: String = "",
    val useHttps: Boolean = false,
) {
    fun displayTitle(): String = name.ifBlank { "$username@$host" }

    fun summarySubtitle(): String = buildString {
        append(protocol.name)
        append(" · ")
        if (username.isNotBlank()) {
            append(username)
            append('@')
        }
        append(host)
        if (port != protocol.defaultPort) {
            append(':')
            append(port)
        }
    }
}

/**
 * Pure-Kotlin line-based codec for [ConnectionProfile] lists so serialization is testable on the JVM
 * without Android `org.json` stubs.
 */
internal object ConnectionCodec {
    private const val RECORD_SEP = '\u001E'
    private const val FIELD_SEP = '\u001F'

    fun encode(profiles: List<ConnectionProfile>): String =
        profiles.joinToString(RECORD_SEP.toString()) { p ->
            listOf(
                p.id,
                escape(p.name),
                p.protocol.name,
                escape(p.host),
                p.port.toString(),
                escape(p.username),
                p.authMethod.name,
                escape(p.password),
                escape(p.privateKeyPem),
                escape(p.passphrase),
                escape(p.rdpDomain),
                p.rdpWidth.toString(),
                p.rdpHeight.toString(),
                p.lastConnectedMs.toString(),
                escape(p.macAddress),
                escape(p.sshTunnels),
                p.useHttps.toString(),
            ).joinToString(FIELD_SEP.toString())
        }

    fun decode(raw: String): List<ConnectionProfile> {
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { record ->
            if (record.isBlank()) return@mapNotNull null
            val parts = record.split(FIELD_SEP)
            if (parts.size < 14) return@mapNotNull null
            val protocol = runCatching { RemoteProtocol.valueOf(parts[2]) }.getOrElse { RemoteProtocol.SSH }
            val auth = runCatching { AuthMethod.valueOf(parts[6]) }.getOrElse { AuthMethod.PASSWORD }
            ConnectionProfile(
                id = parts[0].ifBlank { UUID.randomUUID().toString() },
                name = unescape(parts[1]),
                protocol = protocol,
                host = unescape(parts[3]),
                port = parts[4].toIntOrNull()?.takeIf { it in 1..65535 } ?: protocol.defaultPort,
                username = unescape(parts[5]),
                authMethod = auth,
                password = unescape(parts[7]),
                privateKeyPem = unescape(parts[8]),
                passphrase = unescape(parts[9]),
                rdpDomain = unescape(parts[10]),
                rdpWidth = parts[11].toIntOrNull()?.coerceIn(640, 3840) ?: 1920,
                rdpHeight = parts[12].toIntOrNull()?.coerceIn(480, 2160) ?: 1080,
                lastConnectedMs = parts[13].toLongOrNull() ?: 0L,
                macAddress = if (parts.size > 14) unescape(parts[14]) else "",
                sshTunnels = if (parts.size > 15) unescape(parts[15]) else "",
                useHttps = if (parts.size > 16) parts[16].toBooleanStrictOrNull() ?: false else false,
            )
        }
    }

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace(RECORD_SEP.toString(), "\\r")
        .replace(FIELD_SEP.toString(), "\\f")

    private fun unescape(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> sb.append('\\')
                    'r' -> sb.append(RECORD_SEP)
                    'f' -> sb.append(FIELD_SEP)
                    else -> sb.append(value[i + 1])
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
 * Encrypts and decrypts profile payloads using a non-exportable AES-256-GCM key in Android Keystore.
 */
internal object SecretBox {
    private const val KEY_ALIAS = "caster_remote_profiles_key"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun encrypt(plaintext: String): String {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= IV_BYTES) return ""
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}

/**
 * Process-wide store for saved SSH and RDP connection profiles.
 */
object ConnectionStore {
    private const val PREFS_NAME = "caster_remote"
    private const val KEY_PROFILES_ENC = "profiles_enc"

    private var prefs: SharedPreferences? = null
    internal var appContext: Context? = null
        private set
    private val _profiles = MutableStateFlow<List<ConnectionProfile>>(emptyList())
    val profiles: StateFlow<List<ConnectionProfile>> = _profiles.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        appContext = app
        val p = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        val encrypted = p.getString(KEY_PROFILES_ENC, null)
        if (!encrypted.isNullOrBlank()) {
            val decoded = runCatching {
                ConnectionCodec.decode(SecretBox.decrypt(encrypted))
            }.getOrDefault(emptyList())
            _profiles.value = decoded.sortedByDescending { it.lastConnectedMs }
        }
    }

    @Synchronized
    fun save(profile: ConnectionProfile) {
        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id }
        if (idx >= 0) current[idx] = profile else current.add(0, profile)
        persist(current)
    }

    @Synchronized
    fun delete(id: String) {
        val updated = _profiles.value.filterNot { it.id == id }
        persist(updated)
    }

    @Synchronized
    fun markConnected(id: String, nowMs: Long = System.currentTimeMillis()) {
        val updated = _profiles.value.map {
            if (it.id == id) it.copy(lastConnectedMs = nowMs) else it
        }.sortedByDescending { it.lastConnectedMs }
        persist(updated)
    }

    private fun persist(list: List<ConnectionProfile>) {
        _profiles.value = list
        val p = prefs ?: return
        val encoded = ConnectionCodec.encode(list)
        val encrypted = runCatching { SecretBox.encrypt(encoded) }.getOrNull() ?: return
        p.edit().putString(KEY_PROFILES_ENC, encrypted).apply()
    }
}
