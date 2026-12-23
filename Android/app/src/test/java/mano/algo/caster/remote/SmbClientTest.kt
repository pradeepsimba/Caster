package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class SmbClientTest {
    @Test
    fun `splitShareAndPath splits SMB share and relative path`() {
        assertEquals("" to "", SmbClient.splitShareAndPath("/"))
        assertEquals("Public" to "", SmbClient.splitShareAndPath("/Public"))
        assertEquals("Public" to "Movies\\clip.mp4", SmbClient.splitShareAndPath("/Public/Movies/clip.mp4"))
    }
}
