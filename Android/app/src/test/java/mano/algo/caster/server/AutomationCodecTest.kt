package mano.algo.caster.server

import org.junit.Assert.assertEquals
import org.junit.Test

class AutomationCodecTest {
    @Test
    fun `encode and decode preserve automation scenes`() {
        val list = listOf(
            AutomationScene(
                id = "1",
                name = "Movie Night",
                wolMac = "AA:BB:CC:DD:EE:FF",
                startMediaServer = true,
                tvIp = "192.168.1.25",
                tvApp = "YOUTUBE",
                webhookUrl = "http://homeassistant.local:8123/api/webhook/movie",
            ),
        )
        assertEquals(list, AutomationCodec.decode(AutomationCodec.encode(list)))
    }
}
