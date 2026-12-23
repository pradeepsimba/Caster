package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UdpPathStateTest {
    private var now = 10_000L
    private val state = UdpPathState { now }

    @Test
    fun aPcThatSaysNothingKeepsGettingUdp() {
        // the older Python PC app never sends the parameter
        state.report(UdpPathState.parse(null))
        assertTrue(state.usable())
        assertFalse(state.shouldProbe())
    }

    @Test
    fun udpIsUsedOnlyWhilePcDoesNotSayItIsLost() {
        state.report(true)
        assertTrue(state.usable())
        state.report(false)
        assertFalse(state.usable())
        state.report(true)
        assertTrue(state.usable())
    }

    @Test
    fun probesOnlyWhileUdpIsReportedLostAndNotMoreOftenThanEveryInterval() {
        state.report(true)
        assertFalse(state.shouldProbe())

        state.report(false)
        assertTrue(state.shouldProbe())
        assertFalse("too soon", state.shouldProbe())
        now += UdpPathState.PROBE_EVERY_MS - 1
        assertFalse(state.shouldProbe())
        now += 1
        assertTrue(state.shouldProbe())
    }

    @Test
    fun resetGoesBackToTrustingUdpAndProbesAtOnce() {
        state.report(false)
        assertTrue(state.shouldProbe())
        state.reset()
        assertTrue(state.usable())
        state.report(false)
        assertTrue("a new PC is probed without waiting", state.shouldProbe())
    }

    @Test
    fun parsesThePollParameter() {
        assertEquals(true, UdpPathState.parse("1"))
        assertEquals(false, UdpPathState.parse("0"))
        assertEquals(true, UdpPathState.parse(" 1 "))
        assertNull(UdpPathState.parse(null))
        assertNull(UdpPathState.parse(""))
        assertNull(UdpPathState.parse("yes"))
    }
}
