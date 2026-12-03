package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RdpProtocolTest {
    @Test
    fun tpktRoundTripReadsFullPayload() {
        val inner = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val framed = RdpProtocol.wrapTpkt(inner)
        val (fastPath, payload) = RdpProtocol.readPacket(ByteArrayInputStream(framed))
        assertEquals(false, fastPath)
        assertTrue(inner.contentEquals(payload))
    }

    @Test
    fun parseX224NegotiationConfirmAndNlaFailure() {
        val sslRsp = ByteBuffer.allocate(15).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(14); put(0xD0.toByte()); putShort(0); putShort(0); put(0)
            put(RdpProtocol.NEG_TYPE_RSP.toByte()); put(0); putShort(8)
            putInt(RdpProtocol.PROTOCOL_SSL)
        }.array()
        val ok = RdpProtocol.parseX224ConnectionConfirm(sslRsp)
        assertNull(ok.failureCode)
        assertEquals(RdpProtocol.PROTOCOL_SSL, ok.selectedProtocol)

        val nlaFail = ByteBuffer.allocate(15).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(14); put(0xD0.toByte()); putShort(0); putShort(0); put(0)
            put(RdpProtocol.NEG_TYPE_FAILURE.toByte()); put(0); putShort(8)
            putInt(RdpProtocol.FAILURE_HYBRID_REQUIRED)
        }.array()
        val fail = RdpProtocol.parseX224ConnectionConfirm(nlaFail)
        assertEquals(RdpProtocol.FAILURE_HYBRID_REQUIRED, fail.failureCode)
    }

    @Test
    fun blitRaw16BppBitmapUpdatesFramebuffer() {
        // 2x1 16-bit RGB565: pure red (0xF800) and pure blue (0x001F)
        val raw = byteArrayOf(
            0x00, 0xF8.toByte(),
            0x1F, 0x00,
        )
        val rect = RdpProtocol.BitmapRect(
            destLeft = 1,
            destTop = 1,
            destRight = 2,
            destBottom = 1,
            width = 2,
            height = 1,
            bitsPerPixel = 16,
            compressed = false,
            data = raw,
        )
        val fb = IntArray(4 * 4)
        RdpProtocol.blitBitmapRect(rect, fb, 4, 4)
        assertEquals(0xFFFF0000.toInt(), fb[1 * 4 + 1])
        assertEquals(0xFF0000FF.toInt(), fb[1 * 4 + 2])
    }
}
