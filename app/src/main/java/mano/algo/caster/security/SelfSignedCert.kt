package mano.algo.caster.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocketFactory

/**
 * Generates an in-memory self-signed RSA-2048 X.509 v3 certificate and [SSLServerSocketFactory]
 * using pure Java crypto (no BouncyCastle or private Sun APIs), for optional local HTTPS mode.
 */
object SelfSignedCert {
    @Volatile private var cachedFactory: SSLServerSocketFactory? = null

    @Synchronized
    fun sslServerSocketFactory(): SSLServerSocketFactory {
        cachedFactory?.let { return it }
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }
        val kp = kpg.generateKeyPair()
        val cert = buildSelfSignedX509(kp.public.encoded, kp.private)
        val pass = "caster".toCharArray()
        val ks = KeyStore.getInstance("PKCS12").apply {
            load(null, pass)
            setKeyEntry("caster", kp.private, pass, arrayOf(cert))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, pass)
        }
        val ssl = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, SecureRandom())
        }
        return ssl.serverSocketFactory.also { cachedFactory = it }
    }

    internal fun buildSelfSignedX509(spkiBytes: ByteArray, privateKey: PrivateKey): X509Certificate {
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 3650L * 86_400_000L)
        val serial = BigInteger(63, SecureRandom()).abs().max(BigInteger.ONE)

        val dn = derSeq(
            derSet(derSeq(derOid(intArrayOf(2, 5, 4, 3)), derUtf8("caster.local"))),
        )
        val sha256WithRsaAlgId = derSeq(
            derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)),
            byteArrayOf(0x05, 0x00),
        )
        val validity = derSeq(derUtcTime(notBefore), derUtcTime(notAfter))
        val tbs = derSeq(
            derExplicit(0, derInteger(BigInteger.valueOf(2))), // v3
            derInteger(serial),
            sha256WithRsaAlgId,
            dn,
            validity,
            dn,
            spkiBytes,
        )
        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(privateKey)
            update(tbs)
        }.sign()
        val certDer = derSeq(tbs, sha256WithRsaAlgId, derBitString(sig))
        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len < 256 -> { out.write(0x81); out.write(len) }
            else -> { out.write(0x82); out.write((len ushr 8) and 0xFF); out.write(len and 0xFF) }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun derSeq(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTag(0x30, body.toByteArray())
    }

    private fun derSet(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTag(0x31, body.toByteArray())
    }

    private fun derExplicit(tagNum: Int, inner: ByteArray) = derTag(0xA0 or tagNum, inner)
    private fun derInteger(v: BigInteger) = derTag(0x02, v.toByteArray())
    private fun derUtf8(s: String) = derTag(0x0C, s.toByteArray(Charsets.UTF_8))

    private fun derBitString(bytes: ByteArray): ByteArray {
        val out = ByteArray(bytes.size + 1)
        out[0] = 0
        System.arraycopy(bytes, 0, out, 1, bytes.size)
        return derTag(0x03, out)
    }

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTag(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derOid(parts: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(parts[0] * 40 + parts[1])
        for (i in 2 until parts.size) {
            var v = parts[i]
            val buf = ArrayList<Int>()
            buf.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                buf.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            for (j in buf.indices.reversed()) out.write(buf[j])
        }
        return derTag(0x06, out.toByteArray())
    }
}
