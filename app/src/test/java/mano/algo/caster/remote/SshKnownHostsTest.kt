package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SshKnownHostsTest {

    @Test
    fun hostKeyId_formatsDefaultAndCustomPorts() {
        assertEquals("192.168.1.20", SshKnownHosts.hostKeyId("192.168.1.20", 22))
        assertEquals("[192.168.1.20]:2222", SshKnownHosts.hostKeyId("192.168.1.20", 2222))
    }

    @Test
    fun sha256Fingerprint_startsWithPrefix() {
        val fp = SshKnownHosts.sha256Fingerprint(byteArrayOf(1, 2, 3, 4))
        assertTrue(fp.startsWith("SHA256:"))
    }
}
