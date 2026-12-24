package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PcToolsTest {
    private val pc = "192.168.1.10|TestPC"

    @Before
    fun reset() {
        PcWifiFileBridge.markStopped(null)
        PcWifiFileBridge.resume()
        PcWifiFileBridge.markAlive(pc, "TestPC", "192.168.1.10")
        PcTools.setWantTasks(false)
        PcTools.setWantApps(false)
        PcTools.clearRunLog()
    }

    private fun sent() = PcWifiFileBridge.drainOrWait(pc, 0L)

    @Test
    fun onlyHttpLinksAreSent() {
        assertTrue(PcTools.openLinkOnPc("https://example.com/a?b=1"))
        assertTrue(PcTools.openLinkOnPc("  http://example.com  "))
        assertEquals(listOf("url:https://example.com/a?b=1", "url:http://example.com"), sent())

        assertFalse(PcTools.openLinkOnPc("file:///etc/passwd"))
        assertFalse(PcTools.openLinkOnPc("javascript:alert(1)"))
        assertFalse(PcTools.openLinkOnPc("example.com"))
        assertFalse(PcTools.openLinkOnPc("https://"))
        assertFalse(PcTools.openLinkOnPc(""))
        assertTrue(sent().isEmpty())
    }

    @Test
    fun appKillAndSystemCommandsUseTheAgreedWireFormat() {
        PcTools.launchOnPc("Visual Studio Code")
        PcTools.killOnPc(4242)
        PcTools.killOnPc(0) // refused
        PcWifiFileBridge.sendSystemAction("brightness_up")
        PcWifiFileBridge.sendSystemAction("brightness_down")
        PcWifiFileBridge.sendSystemAction("blank")
        assertEquals(
            listOf("app:Visual Studio Code", "kill:4242", "sys:brightness_up", "sys:brightness_down", "sys:blank"),
            sent(),
        )
    }

    @Test
    fun runCommandIsOneLineAndTracked() {
        val id = PcTools.runOnPc("  echo hi\r\necho there ")
        assertNotNull(id)
        assertEquals(listOf("run:$id:echo hi  echo there"), sent())
        val entry = PcTools.runLog.value.single()
        assertEquals(id, entry.id)
        assertFalse(entry.done)

        PcTools.onData("""{"type":"run_output","id":"$id","output":"hi\nthere\n","exit":0,"timedOut":false}""")
        val done = PcTools.runLog.value.single()
        assertTrue(done.done)
        assertEquals("hi\nthere\n", done.output)

        assertNull(PcTools.runOnPc("   "))
    }

    @Test
    fun outputForACommandThisPhoneNeverSentIsIgnored() {
        PcTools.onData("""{"type":"run_output","id":"nope","output":"x","exit":0}""")
        assertTrue(PcTools.runLog.value.isEmpty())
    }

    @Test
    fun processAndAppListsOnlyArriveWhileWanted() {
        val procs = """{"type":"processes","items":[{"pid":10,"name":"chrome.exe","cpu":12.5,"mem":3.1},{"pid":-1,"name":"bad"},{"pid":11,"name":""}]}"""
        PcTools.onData(procs)
        assertTrue(PcTools.processes.value.isEmpty())

        PcTools.setWantTasks(true)
        assertEquals("""{"tasks":true,"apps":false}""", PcTools.featuresJson())
        PcTools.onData(procs)
        assertEquals(listOf(PcTools.Proc(10, "chrome.exe", 12.5, 3.1)), PcTools.processes.value)

        PcTools.setWantApps(true)
        PcTools.onData("""{"type":"apps","items":["Firefox"," ","Notepad"]}""")
        assertEquals(listOf("Firefox", "Notepad"), PcTools.apps.value)

        // A closed dialog keeps its last list (to open filled next time) and takes no more reports.
        PcTools.setWantTasks(false)
        assertEquals("""{"tasks":false,"apps":true}""", PcTools.featuresJson())
        PcTools.onData("""{"type":"processes","items":[]}""")
        assertEquals(1, PcTools.processes.value.size)

        PcTools.clearLists()
        assertTrue(PcTools.processes.value.isEmpty())
        assertTrue(PcTools.apps.value.isEmpty())
    }

    @Test
    fun garbageDataDoesNotCrash() {
        PcTools.clearLists()
        PcTools.setWantTasks(true)
        PcTools.onData("not json")
        PcTools.onData("""{"type":"processes"}""")
        PcTools.onData("""{"type":"unknown"}""")
        assertTrue(PcTools.processes.value.isEmpty())
    }
}
