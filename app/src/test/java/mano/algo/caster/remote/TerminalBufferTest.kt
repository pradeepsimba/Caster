package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalBufferTest {
    @Test
    fun appendsTextAndParsesAnsiColors() {
        val buf = TerminalBuffer(cols = 40, rows = 10)
        buf.append("\u001B[32mubuntu@aws\u001B[0m:~$ ls\r\nfile1.txt")
        val snap = buf.snapshot()

        assertEquals("ubuntu@aws:~$ ls", snap.lines[0].asString())
        assertEquals("file1.txt", snap.lines[1].asString())
        assertEquals(2, snap.lines[0].cells[0].fgIndex) // green
        assertEquals(TerminalBuffer.DEFAULT_FG, snap.lines[0].cells[10].fgIndex)
    }

    @Test
    fun clearScreenResetsCells() {
        val buf = TerminalBuffer(cols = 20, rows = 5)
        buf.append("hello world")
        buf.append("\u001B[2J\u001B[H")
        buf.append("fresh")
        val snap = buf.snapshot()

        assertEquals("fresh", snap.lines[0].asString())
        assertEquals(0, snap.cursorRow)
        assertEquals(5, snap.cursorCol)
    }

    @Test
    fun tracksApplicationCursorKeysAndIgnoresExtendedCsi() {
        val buf = TerminalBuffer(cols = 40, rows = 10)
        buf.append("\u001B[?1h\u001B[>0c\u001B[38;5;208mok")
        val snapOn = buf.snapshot()
        assertEquals(true, snapOn.applicationCursorKeys)
        assertEquals("ok", snapOn.lines[0].asString())
        assertEquals(false, snapOn.lines[0].cells[0].bold)

        buf.append("\u001B[?1l")
        assertEquals(false, buf.snapshot().applicationCursorKeys)
    }

    @Test
    fun oscTerminatedByStAndCharsetEscapeDoNotLeakText() {
        val buf = TerminalBuffer(cols = 40, rows = 10)
        buf.append("\u001B]0;user@host:~\u001B\\\u001B(Bprompt$ ")
        val snap = buf.snapshot()
        assertEquals("prompt$", snap.lines[0].asString())
        assertEquals(8, snap.cursorCol)
    }

    @Test
    fun alternateScreenRestoresMainScreenAndCursor() {
        val buf = TerminalBuffer(cols = 30, rows = 5)
        buf.append("shell line 1\r\n$ vim")
        buf.append("\u001B[?1049h")
        buf.append("\u001B[1;1H~ vim buffer ~")
        assertEquals("~ vim buffer ~", buf.snapshot().lines[0].asString())

        buf.append("\u001B[?1049l")
        val restored = buf.snapshot()
        assertEquals("shell line 1", restored.lines[0].asString())
        assertEquals("$ vim", restored.lines[1].asString())
        assertEquals(1, restored.cursorRow)
        assertEquals(5, restored.cursorCol)
    }

    @Test
    fun scrollRegionAndInsertDeleteLinesWork() {
        val buf = TerminalBuffer(cols = 20, rows = 4)
        buf.append("HDR\r\nA\r\nB\r\nFTR")
        buf.append("\u001B[2;3r") // scroll region rows 2..3 (1-based)
        buf.append("\u001B[3;1H\nC") // at row 3, LF scrolls only rows 2..3
        val snap = buf.snapshot()
        assertEquals("HDR", snap.lines[0].asString())
        assertEquals("B", snap.lines[1].asString())
        assertEquals("C", snap.lines[2].asString())
        assertEquals("FTR", snap.lines[3].asString())
    }

    @Test
    fun inverseSgrAndResizePreserveContent() {
        val buf = TerminalBuffer(cols = 20, rows = 5)
        buf.append("\u001B[7mSTATUS\u001B[27m ok")
        val snap1 = buf.snapshot()
        assertTrue(snap1.lines[0].cells[0].inverse)
        assertFalse(snap1.lines[0].cells[7].inverse)

        buf.resize(12, 4)
        val snap2 = buf.snapshot()
        assertEquals("STATUS ok", snap2.lines[0].asString())
        assertEquals(12, buf.cols)
        assertEquals(4, buf.rows)
    }
}
