package mano.algo.caster.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchPartyChatTest {

    @Test
    fun sendChat_requiresActivePartyAndAppendsToJson() {
        WatchPartyManager.stop("Phone")
        assertFalse(WatchPartyManager.sendChat("hello", "TV"))

        WatchPartyManager.start(mediaId = 42L, kind = "v", mediaName = "Movie.mp4", hostLabel = "Phone")
        assertTrue(WatchPartyManager.sendChat("Starting now!", "Living Room"))
        val st = WatchPartyManager.state.value
        assertEquals(1, st.chat.size)
        assertEquals("Starting now!", st.chat.first().text)
        assertEquals("Living Room", st.chat.first().sender)

        WatchPartyManager.stop("Phone")
    }
}
