package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RdpCliprdrTest {

    @Test
    fun cliprdrTextRoundTrip_preservesUnicodeAndNewlines() {
        val pkt = RdpChannels.buildCliprdrTextDataResponse("Hello\nCaster!")
        val parsed = RdpChannels.parseCliprdrUnicodeText(pkt)
        assertEquals("Hello\nCaster!", parsed)
    }

    @Test
    fun cliprdrFormatList_includesUnicodeText() {
        val pkt = RdpChannels.buildCliprdrFormatList(includeFileDrop = true)
        val hdr = RdpChannels.parseCliprdrHeader(pkt)
        assertEquals(RdpChannels.CB_FORMAT_LIST, hdr?.first)
        assertTrue(pkt.size > 12)
    }

    @Test
    fun rdpsndTrainingReply_echoesTimestamp() {
        val training = byteArrayOf(RdpChannels.SNDC_TRAINING.toByte(), 0, 4, 0, 0x34, 0x12, 0, 0)
        val reply = RdpChannels.buildRdpsndTrainingReply(training)
        assertEquals(8, reply.size)
        assertEquals(RdpChannels.SNDC_TRAINING, reply[0].toInt() and 0xFF)
        assertEquals(0x34, reply[4].toInt() and 0xFF)
        assertEquals(0x12, reply[5].toInt() and 0xFF)
    }
}
