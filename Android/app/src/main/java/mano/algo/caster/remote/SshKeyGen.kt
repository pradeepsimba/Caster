package mano.algo.caster.remote

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream

/**
 * Generates RSA-2048 OpenSSH keypairs and extracts OpenSSH public keys using JSch.
 */
object SshKeyGen {
    data class GeneratedKeyPair(
        val privateKeyPem: String,
        val publicKeyOpenSsh: String,
    )

    fun generateRsa2048(comment: String = "caster@android"): GeneratedKeyPair {
        val jsch = JSch()
        val kpair = KeyPair.genKeyPair(jsch, KeyPair.RSA, 2048)
        return try {
            val privOut = ByteArrayOutputStream()
            val pubOut = ByteArrayOutputStream()
            kpair.writePrivateKey(privOut)
            kpair.writePublicKey(pubOut, comment)
            GeneratedKeyPair(
                privateKeyPem = privOut.toString("UTF-8"),
                publicKeyOpenSsh = pubOut.toString("UTF-8").trim(),
            )
        } finally {
            kpair.dispose()
        }
    }

    fun publicKeyFromPrivate(privateKeyPem: String, passphrase: String = "", comment: String = "caster@android"): String? {
        if (privateKeyPem.isBlank()) return null
        val jsch = JSch()
        return runCatching {
            val kpair = KeyPair.load(
                jsch,
                privateKeyPem.toByteArray(Charsets.UTF_8),
                null,
            )
            try {
                if (kpair.isEncrypted && passphrase.isNotEmpty()) {
                    kpair.decrypt(passphrase.toByteArray(Charsets.UTF_8))
                }
                val pubOut = ByteArrayOutputStream()
                kpair.writePublicKey(pubOut, comment)
                pubOut.toString("UTF-8").trim().takeIf { it.isNotBlank() }
            } finally {
                kpair.dispose()
            }
        }.getOrNull()
    }

    fun buildInstallCommand(publicKeyOpenSsh: String): String {
        val escaped = publicKeyOpenSsh.trim().replace("'", "'\"'\"'")
        return "mkdir -p ~/.ssh && chmod 700 ~/.ssh && echo '$escaped' >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys"
    }
}
