package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionStoreTest {
    @Test
    fun roundTripPreservesMultilinePemAndRdpFields() {
        val pem = """
            -----BEGIN RSA PRIVATE KEY-----
            MIIEowIBAAKCAQEAtest+key/with=special\chars
            -----END RSA PRIVATE KEY-----
        """.trimIndent()

        val profiles = listOf(
            ConnectionProfile(
                id = "aws-1",
                name = "AWS EC2 Prod",
                protocol = RemoteProtocol.SSH,
                host = "54.12.34.56",
                port = 2222,
                username = "ec2-user",
                authMethod = AuthMethod.PRIVATE_KEY,
                privateKeyPem = pem,
                passphrase = "secret",
                lastConnectedMs = 1_700_000_000_000L,
            ),
            ConnectionProfile(
                id = "win-1",
                name = "Windows Workstation",
                protocol = RemoteProtocol.RDP,
                host = "192.168.1.50",
                port = 3389,
                username = "Administrator",
                authMethod = AuthMethod.PASSWORD,
                password = "p@ss\\word",
                rdpDomain = "CORP",
                rdpWidth = 1920,
                rdpHeight = 1080,
                lastConnectedMs = 1_700_000_001_000L,
            ),
        )

        val encoded = ConnectionCodec.encode(profiles)
        val decoded = ConnectionCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals(profiles[0], decoded[0])
        assertEquals(profiles[1], decoded[1])
    }

    @Test
    fun decodeEmptyReturnsEmptyList() {
        assertTrue(ConnectionCodec.decode("").isEmpty())
        assertTrue(ConnectionCodec.decode("   ").isEmpty())
    }
}
