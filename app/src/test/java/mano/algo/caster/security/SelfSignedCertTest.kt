package mano.algo.caster.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.SecureRandom

class SelfSignedCertTest {
    @Test
    fun `buildSelfSignedX509 creates valid verifiable v3 certificate`() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
        val cert = SelfSignedCert.buildSelfSignedX509(kp.public.encoded, kp.private)
        assertNotNull(cert)
        assertEquals(3, cert.version)
        cert.verify(kp.public)
    }
}
