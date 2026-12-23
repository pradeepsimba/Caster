package mano.algo.caster

import mano.algo.caster.remote.RemoteQualityPreset
import mano.algo.caster.remote.SshProxyJump
import mano.algo.caster.server.ShareSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewHelpersTest {
    @Test
    fun shareScheduleSameDayWindow() {
        val start = 18 * 60
        val end = 23 * 60
        assertFalse(ShareSchedule.isWithinWindow(17 * 60 + 59, start, end))
        assertTrue(ShareSchedule.isWithinWindow(18 * 60, start, end))
        assertTrue(ShareSchedule.isWithinWindow(21 * 60 + 30, start, end))
        assertFalse(ShareSchedule.isWithinWindow(23 * 60, start, end))
    }

    @Test
    fun shareScheduleOvernightWindow() {
        val start = 22 * 60
        val end = 6 * 60
        assertTrue(ShareSchedule.isWithinWindow(22 * 60, start, end))
        assertTrue(ShareSchedule.isWithinWindow(23 * 60 + 59, start, end))
        assertTrue(ShareSchedule.isWithinWindow(2 * 60, start, end))
        assertFalse(ShareSchedule.isWithinWindow(6 * 60, start, end))
        assertFalse(ShareSchedule.isWithinWindow(12 * 60, start, end))
    }

    @Test
    fun sshProxyJumpParsesSpecs() {
        val full = SshProxyJump.parse("ubuntu@bastion.example.com:2222")
        assertEquals("ubuntu", full?.username)
        assertEquals("bastion.example.com", full?.host)
        assertEquals(2222, full?.port)

        val simple = SshProxyJump.parse("10.0.0.1")
        assertEquals("", simple?.username)
        assertEquals("10.0.0.1", simple?.host)
        assertEquals(22, simple?.port)

        assertEquals(null, SshProxyJump.parse("   "))
    }

    @Test
    fun remoteQualityPresetsOrdered() {
        assertTrue(RemoteQualityPreset.DATA_SAVER.maxWidth < RemoteQualityPreset.BALANCED.maxWidth)
        assertTrue(RemoteQualityPreset.BALANCED.maxWidth < RemoteQualityPreset.CRISP.maxWidth)
    }
}
