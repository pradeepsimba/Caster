package mano.algo.caster.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SmbAndRdpChannelsTest {
    @Test
    fun `splitShareAndPath splits SMB share and relative path`() {
        assertEquals("" to "", SmbClient.splitShareAndPath("/"))
        assertEquals("Public" to "", SmbClient.splitShareAndPath("/Public"))
        assertEquals("Public" to "Movies\\clip.mp4", SmbClient.splitShareAndPath("/Public/Movies/clip.mp4"))
    }

    @Test
    fun `RdpChannels builds CS_NET, RDPEGFX caps, and parses RDPSND wave`() {
        val csNet = RdpChannels.buildCsNet()
        assertEquals(8 + 2 * 12, csNet.size)

        val caps = RdpChannels.buildRdpegfxCapsAdvertise()
        assertEquals(24, caps.size)

        val pcm = byteArrayOf(1, 2, 3, 4)
        val wavePdu = ByteBuffer.allocate(16 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(RdpChannels.SNDC_WAVE.toByte())
            put(0)
            putShort((12 + pcm.size).toShort())
            putShort(1234)
            putShort(0)
            put(7)
            position(16)
            put(pcm)
        }.array()
        val parsed = RdpChannels.parseRdpsndWave(wavePdu)
        assertNotNull(parsed)
        assertEquals(1234, parsed!!.timestamp)
        assertEquals(7, parsed.blockNo)
        assertArrayEquals(pcm, parsed.pcmData)
    }
}
