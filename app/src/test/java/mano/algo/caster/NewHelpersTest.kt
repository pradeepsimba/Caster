package mano.algo.caster

import mano.algo.caster.cast.CastQueueHelper
import mano.algo.caster.cast.MultiCastSync
import mano.algo.caster.remote.RemoteQualityPreset
import mano.algo.caster.remote.SshProxyJump
import mano.algo.caster.server.ShareSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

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
    fun castQueueMoveReordersCleanly() {
        assertEquals(listOf("b", "c", "a"), CastQueueHelper.move(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), CastQueueHelper.move(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b"), CastQueueHelper.move(listOf("a", "b"), 0, 5))
    }

    @Test
    fun castQueueShuffleKeepsCurrentFirst() {
        val items = listOf("a", "b", "c", "d", "e")
        val shuffled = CastQueueHelper.shuffleKeepingCurrent(items, currentIndex = 2, random = Random(42))
        assertEquals("c", shuffled.first())
        assertEquals(items.toSet(), shuffled.toSet())
        assertEquals(items.size, shuffled.size)
    }

    @Test
    fun multiCastSyncDriftDetection() {
        assertFalse(MultiCastSync.needsResync(10_000L, 11_000L))
        assertFalse(MultiCastSync.needsResync(10_000L, 11_500L))
        assertTrue(MultiCastSync.needsResync(10_000L, 11_501L))
        assertTrue(MultiCastSync.needsResync(15_000L, 10_000L))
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
