package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class RdpKnownHostsTest {
    @Test
    fun hostKeyIdOmitsDefaultPort() {
        assertEquals("192.168.1.15", RdpKnownHosts.hostKeyId("192.168.1.15", 3389))
        assertEquals("pc.local", RdpKnownHosts.hostKeyId("pc.local", 3389))
    }

    @Test
    fun hostKeyIdIncludesCustomPort() {
        assertEquals("[192.168.1.15]:3390", RdpKnownHosts.hostKeyId("192.168.1.15", 3390))
        assertEquals("[pc.local]:13389", RdpKnownHosts.hostKeyId("pc.local", 13389))
    }
}
