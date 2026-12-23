package mano.algo.caster.security

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Trust-On-First-Use (TOFU) certificate pinning for local LAN devices
 * (Chromecast direct TLS, Fire TV) whose certificates are self-signed.
 *
 * Call [init] once at app startup to persist pins across restarts.
 * Without [init], pins remain in memory for the current process (useful in tests).
 */
object LocalTlsPin {
    const val FILE_NAME = "local_tls_pins.properties"

    private val pinnedFingerprints = ConcurrentHashMap<String, String>()
    @Volatile
    private var storeFile: File? = null

    /** Configures persistent storage and loads any previously saved pins. */
    @Synchronized
    fun init(file: File) {
        storeFile = file
        pinnedFingerprints.clear()
        if (!file.exists()) return
        runCatching {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            for (name in props.stringPropertyNames()) {
                val fp = props.getProperty(name)?.trim().orEmpty()
                if (fp.isNotEmpty()) pinnedFingerprints[name] = fp
            }
        }
    }

    fun sha256Hex(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    /**
     * Checks [fingerprint] against the pinned value for [pinKey].
     * Pins and persists on first use; returns `false` if a different fingerprint is already pinned.
     */
    @Synchronized
    fun verifyPin(pinKey: String, fingerprint: String): Boolean {
        if (fingerprint.isBlank()) return false
        val existing = pinnedFingerprints[pinKey]
        if (existing == null) {
            pinnedFingerprints[pinKey] = fingerprint
            persistLocked()
            return true
        }
        return existing.equals(fingerprint, ignoreCase = true)
    }

    fun getPin(pinKey: String): String? = pinnedFingerprints[pinKey]

    /** Creates an [SSLContext] that pins the first certificate seen for [pinKey] and rejects changes. */
    fun sslContextFor(pinKey: String): SSLContext {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                val leaf = chain.firstOrNull() ?: throw CertificateException("Empty certificate chain")
                val fp = sha256Hex(leaf)
                if (!verifyPin(pinKey, fp)) {
                    throw CertificateException("TLS certificate changed for $pinKey")
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        return SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(tm), SecureRandom())
        }
    }

    @Synchronized
    fun clear(pinKey: String) {
        if (pinnedFingerprints.remove(pinKey) != null) {
            persistLocked()
        }
    }

    @Synchronized
    fun clearAll() {
        pinnedFingerprints.clear()
        storeFile = null
    }

    private fun persistLocked() {
        val target = storeFile ?: return
        runCatching {
            val props = Properties()
            for ((k, v) in pinnedFingerprints) props.setProperty(k, v)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.outputStream().use { props.store(it, "Caster LAN TOFU TLS certificate pins") }
            if (!tmp.renameTo(target)) {
                target.outputStream().use { props.store(it, "Caster LAN TOFU TLS certificate pins") }
                tmp.delete()
            }
        }
    }
}
