package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PcWifiFileBridgeTest {
    @Before
    fun reset() {
        PcWifiFileBridge.markStopped(null)
        PcWifiFileBridge.resume()
    }

    @Test
    fun tracksMultipleRunningDevicesAndRoutesOnlyToSelected() {
        PcWifiFileBridge.markAlive("192.168.1.10|WorkPC", "WorkPC", "192.168.1.10")
        PcWifiFileBridge.markAlive("192.168.1.20|HomePC", "HomePC", "192.168.1.20")

        val state = PcWifiFileBridge.state.value as PcWifiFileBridge.State.Connected
        assertEquals("WorkPC", state.pcName)
        assertEquals("192.168.1.10|WorkPC", state.activeId)
        assertEquals(2, state.runningDevices.size)

        PcWifiFileBridge.sendMouseClick(1)
        assertTrue(PcWifiFileBridge.drainOrWait("192.168.1.20|HomePC", 0L).isEmpty())
        assertEquals(listOf("c:1"), PcWifiFileBridge.drainOrWait("192.168.1.10|WorkPC", 0L))

        assertTrue(PcWifiFileBridge.selectDevice("192.168.1.20|HomePC"))
        val switched = PcWifiFileBridge.state.value as PcWifiFileBridge.State.Connected
        assertEquals("HomePC", switched.pcName)

        PcWifiFileBridge.sendMouseMove(5, -3)
        assertTrue(PcWifiFileBridge.drainOrWait("192.168.1.10|WorkPC", 0L).isEmpty())
        assertEquals(listOf("m:5,-3"), PcWifiFileBridge.drainOrWait("192.168.1.20|HomePC", 0L))
    }

    @Test
    fun stoppingOneDeviceKeepsOthersRunning() {
        PcWifiFileBridge.markAlive("192.168.1.10|WorkPC", "WorkPC", "192.168.1.10")
        PcWifiFileBridge.markAlive("192.168.1.20|HomePC", "HomePC", "192.168.1.20")

        PcWifiFileBridge.markStopped("192.168.1.10|WorkPC")
        val waiting = PcWifiFileBridge.state.value as PcWifiFileBridge.State.WaitingForPc
        assertTrue(waiting.receiverRunning)
        assertEquals(1, waiting.runningDevices.size)
        assertEquals("HomePC", waiting.runningDevices.first().name)

        assertTrue(PcWifiFileBridge.tryReconnect())
        val reconnected = PcWifiFileBridge.state.value as PcWifiFileBridge.State.Connected
        assertEquals("HomePC", reconnected.pcName)

        PcWifiFileBridge.markStopped("192.168.1.20|HomePC")
        val empty = PcWifiFileBridge.state.value as PcWifiFileBridge.State.WaitingForPc
        assertFalse(empty.receiverRunning)
        assertTrue(empty.runningDevices.isEmpty())
    }

    @Test
    fun coalescesConsecutiveMouseMovesAndHandlesPairApproval() {
        PcWifiFileBridge.markAlive("192.168.1.10|WorkPC", "WorkPC", "192.168.1.10")
        PcWifiFileBridge.sendMouseMove(4, -2)
        PcWifiFileBridge.sendMouseMove(6, 5)
        PcWifiFileBridge.sendMouseClick(1)
        PcWifiFileBridge.sendMouseMove(1, 1)

        assertEquals(
            listOf("m:10,3", "c:1", "m:1,1"),
            PcWifiFileBridge.drainOrWait("192.168.1.10|WorkPC", 0L),
        )

        PcWifiFileBridge.requestPair("pc-1", "OfficePC", "192.168.1.50")
        assertEquals(PcWifiFileBridge.PairOutcome.PENDING, PcWifiFileBridge.pairStatus("pc-1"))
        PcWifiFileBridge.approvePair()
        assertEquals(PcWifiFileBridge.PairOutcome.APPROVED, PcWifiFileBridge.pairStatus("pc-1"))

        PcWifiFileBridge.requestPair("pc-2", "StudioPC", "192.168.1.60", code = "654321")
        assertFalse(PcWifiFileBridge.approveWithCode("111111"))
        assertTrue(PcWifiFileBridge.approveWithCode("654321"))
        assertEquals(PcWifiFileBridge.PairOutcome.APPROVED, PcWifiFileBridge.pairStatus("pc-2"))
    }
}
