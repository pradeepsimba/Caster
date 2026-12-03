package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RdpCredSspTest {
    @Test
    fun md4MatchesRfc1320TestVectors() {
        assertEquals("31d6cfe0d16ae931b73c59d7e0c089c0", RdpCredSsp.md4(ByteArray(0)).toHex())
        assertEquals("a448017aaf21d8525fc10ae87aa6729d", RdpCredSsp.md4("abc".toByteArray(Charsets.US_ASCII)).toHex())
    }

    @Test
    fun ntlmNegotiateStartsWithSignatureAndType1() {
        val msg = RdpCredSsp.buildNtlmNegotiate()
        assertEquals(40, msg.size)
        assertEquals("NTLMSSP\u0000", String(msg, 0, 8, Charsets.US_ASCII))
        assertEquals(1, msg[8].toInt())
    }

    @Test
    fun rc4IsSymmetric() {
        val key = "SecretKey".toByteArray(Charsets.UTF_8)
        val plain = "Hello CredSSP".toByteArray(Charsets.UTF_8)
        val cipher = RdpCredSsp.Rc4(key).process(plain)
        val decrypted = RdpCredSsp.Rc4(key).process(cipher)
        assertTrue(plain.contentEquals(decrypted))
    }

    @Test
    fun ntlmAuthenticateComputesMicWhenServerProvidesTimestamp() {
        val negotiate = RdpCredSsp.buildNtlmNegotiate()
        // Build a minimal CHALLENGE_MESSAGE with TargetInfo containing MsvAvTimestamp (id=7, len=8) + EOL (id=0)
        val targetInfo = byteArrayOf(7, 0, 8, 0, 1, 2, 3, 4, 5, 6, 7, 8, 0, 0, 0, 0)
        val challenge = java.nio.ByteBuffer.allocate(48 + targetInfo.size).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("NTLMSSP\u0000".toByteArray(Charsets.US_ASCII))
            putInt(2) // NtLmChallenge
            putShort(0); putShort(0); putInt(0) // TargetName
            putInt(0x00888205 or 0x40000000) // NTLM_NEGOTIATE_TARGET_INFO + KEY_EXCH + UNICODE
            putLong(0x0123456789ABCDEF) // ServerChallenge
            putLong(0) // Reserved
            putShort(targetInfo.size.toShort()); putShort(targetInfo.size.toShort()); putInt(48)
            put(targetInfo)
        }.array()

        val (auth, _) = RdpCredSsp.buildNtlmAuthenticate(challenge, domain = "", username = "user", password = "pw", negotiate = negotiate)
        val mic = auth.copyOfRange(72, 88)
        assertTrue("MIC must be non-zero when MsvAvTimestamp is present", mic.any { it != 0.toByte() })
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
