package mano.algo.caster.server

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchPartyManagerTest {
    @After
    fun tearDown() {
        WatchPartyManager.stop("Phone")
    }

    @Test
    fun `host lock blocks guest sync and stop while unlocked allows all`() {
        WatchPartyManager.start(
            mediaId = 42L,
            kind = "v",
            mediaName = "movie.mp4",
            hostLabel = "Living Room TV",
            positionSec = 10.0,
            hostLocked = false,
        )

        assertTrue(WatchPartyManager.sync(25.0, true, hostLabel = "Guest Phone"))
        assertEquals(25.0, WatchPartyManager.state.value.positionSec, 0.01)

        assertTrue(WatchPartyManager.setHostLocked(true, "Living Room TV"))
        assertTrue(WatchPartyManager.state.value.hostLocked)

        // Guest cannot sync or stop while locked
        assertFalse(WatchPartyManager.sync(99.0, false, hostLabel = "Guest Phone"))
        assertFalse(WatchPartyManager.stop("Guest Phone"))
        assertTrue(WatchPartyManager.state.value.active)
        assertEquals(25.0, WatchPartyManager.state.value.positionSec, 0.01)

        // Host can still sync and unlock
        assertTrue(WatchPartyManager.sync(50.0, true, hostLabel = "Living Room TV"))
        assertEquals(50.0, WatchPartyManager.state.value.positionSec, 0.01)
        assertTrue(WatchPartyManager.setHostLocked(false, "Living Room TV"))
        assertFalse(WatchPartyManager.state.value.hostLocked)
    }

    @Test
    fun `estimatedPositionSec advances when playing and stays fixed when paused`() {
        val paused = WatchPartyState(active = true, positionSec = 30.0, playing = false, updatedAtMs = 1_000L)
        assertEquals(30.0, paused.estimatedPositionSec(6_000L), 0.001)

        val playing = WatchPartyState(active = true, positionSec = 30.0, playing = true, updatedAtMs = 1_000L)
        assertEquals(35.0, playing.estimatedPositionSec(6_000L), 0.001)
    }
}
