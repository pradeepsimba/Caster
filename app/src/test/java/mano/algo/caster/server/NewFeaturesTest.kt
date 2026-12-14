package mano.algo.caster.server

import mano.algo.caster.tv.TvDiscovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class NewFeaturesTest {

    @Test
    fun `watch party start sync and stop`() {
        WatchPartyManager.stop()
        assertFalse(WatchPartyManager.state.value.active)

        WatchPartyManager.start(42L, "v", "Movie.mp4", "Living Room", 12.5)
        val started = WatchPartyManager.state.value
        assertTrue(started.active)
        assertEquals(42L, started.mediaId)
        assertEquals("Living Room", started.hostLabel)
        assertTrue(started.estimatedPositionSec() >= 12.5)

        WatchPartyManager.sync(30.0, playing = false)
        val paused = WatchPartyManager.state.value
        assertFalse(paused.playing)
        assertEquals(30.0, paused.estimatedPositionSec(), 0.01)

        WatchPartyManager.stop()
        assertFalse(WatchPartyManager.state.value.active)
    }

    @Test
    fun `file drop sanitizes unsafe paths`() {
        assertEquals("my_video.mp4", FileDropManager.sanitizeFileName("../../evil/my_video.mp4"))
        assertEquals("clip_1.mkv", FileDropManager.sanitizeFileName("C:\\temp\\clip:1.mkv"))
    }

    @Test
    fun `throttled input stream reads all bytes when unlimited or capped`() {
        val data = ByteArray(4096) { (it % 251).toByte() }
        val unlimited = ThrottledInputStream(ByteArrayInputStream(data), 0).readBytes()
        assertEquals(data.size, unlimited.size)

        val capped = ThrottledInputStream(ByteArrayInputStream(data), 8000).readBytes()
        assertEquals(data.size, capped.size)
    }

    @Test
    fun `ssdp response parser detects webos and samsung`() {
        val samsungRaw = "HTTP/1.1 200 OK\r\nSERVER: Samsung/12.5.0 UPnP/1.0\r\nST: urn:dial-multiscreen-org:service:dial:1\r\n\r\n"
        val samsung = TvDiscovery.parseSsdpResponse("192.168.1.50", samsungRaw)
        assertNotNull(samsung)
        assertEquals("Samsung TV", samsung?.kindHint)

        val lgRaw = "HTTP/1.1 200 OK\r\nSERVER: WebOS/5.0 UPnP/1.0\r\nST: urn:lge-com:service:webos-second-screen:1\r\n\r\n"
        val lg = TvDiscovery.parseSsdpResponse("192.168.1.51", lgRaw)
        assertNotNull(lg)
        assertEquals("LG webOS", lg?.kindHint)
    }
}
