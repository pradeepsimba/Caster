package mano.algo.caster.remote

import mano.algo.caster.server.ClipboardSync
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewProtocolsTest {
    @Test
    fun vncDesChallengeEncryption_isDeterministicAnd16Bytes() {
        val challenge = ByteArray(16) { it.toByte() }
        val resp1 = VncProtocol.encryptVncChallenge(challenge, "secret123")
        val resp2 = VncProtocol.encryptVncChallenge(challenge, "secret123")
        assertEquals(16, resp1.size)
        assertArrayEquals(resp1, resp2)
    }

    @Test
    fun vncReverseBits_reversesCorrectly() {
        assertEquals(0x80.toByte(), VncProtocol.reverseBits(0x01.toByte()))
        assertEquals(0x0F.toByte(), VncProtocol.reverseBits(0xF0.toByte()))
    }

    @Test
    fun vncPackets_haveExpectedHeaders() {
        val pf = VncProtocol.buildSetPixelFormat32bpp()
        assertEquals(20, pf.size)
        assertEquals(0.toByte(), pf[0])
        assertEquals(32.toByte(), pf[4])

        val fbur = VncProtocol.buildFramebufferUpdateRequest(true, 10, 20, 800, 600)
        assertEquals(10, fbur.size)
        assertEquals(3.toByte(), fbur[0])
        assertEquals(1.toByte(), fbur[1])

        val ptr = VncProtocol.buildPointerEvent(1, 100, 200)
        assertEquals(6, ptr.size)
        assertEquals(5.toByte(), ptr[0])
        assertEquals(1.toByte(), ptr[1])
    }

    @Test
    fun ftpParsePasv_parsesHostAndPort() {
        val (host, port) = FtpClient.parsePasv("227 Entering Passive Mode (192,168,1,50,19,136).")
        assertEquals("192.168.1.50", host)
        assertEquals((19 shl 8) or 136, port)
    }

    @Test
    fun ftpParseUnixListLine_parsesDirAndFile() {
        val dir = FtpClient.parseUnixListLine("drwxr-xr-x 2 user group 4096 Dec 10 10:00 movies", "/")
        assertNotNull(dir)
        assertTrue(dir!!.isDir)
        assertEquals("movies", dir.name)
        assertEquals("/movies", dir.path)

        val file = FtpClient.parseUnixListLine("-rw-r--r-- 1 user group 1048576 Dec 10 10:00 clip.mp4", "/movies")
        assertNotNull(file)
        assertFalse(file!!.isDir)
        assertEquals("clip.mp4", file.name)
        assertEquals("/movies/clip.mp4", file.path)
        assertEquals(1048576L, file.sizeBytes)
    }

    @Test
    fun ftpParseListLine_handlesDos8ColAndMlsd() {
        val dosDir = FtpClient.parseUnixListLine("12-21-26  10:15AM       <DIR>          My Docs", "/")
        assertNotNull(dosDir)
        assertTrue(dosDir!!.isDir)
        assertEquals("My Docs", dosDir.name)

        val dosFile = FtpClient.parseUnixListLine("12-21-26  10:15AM               524288 video 1.mp4", "/My Docs")
        assertNotNull(dosFile)
        assertFalse(dosFile!!.isDir)
        assertEquals("video 1.mp4", dosFile.name)
        assertEquals(524288L, dosFile.sizeBytes)

        val unix8 = FtpClient.parseUnixListLine("-rw-r--r-- 1 user 2048 Dec 21 10:00 notes.txt", "/")
        assertNotNull(unix8)
        assertEquals("notes.txt", unix8!!.name)
        assertEquals(2048L, unix8.sizeBytes)

        assertEquals(51234, FtpClient.parseEpsvPort("229 Entering Extended Passive Mode (|||51234|)"))
    }

    @Test
    fun connectionCodec_roundTripsNewProtocolsAndFields() {
        val profiles = listOf(
            ConnectionProfile(
                name = "Lab VNC",
                protocol = RemoteProtocol.VNC,
                host = "192.168.1.25",
                port = 5900,
                username = "",
                password = "pw",
                macAddress = "AA:BB:CC:DD:EE:FF",
            ),
            ConnectionProfile(
                name = "Prod SSH",
                protocol = RemoteProtocol.SSH,
                host = "10.0.0.5",
                port = 22,
                username = "ubuntu",
            ),
            ConnectionProfile(
                name = "NAS WebDAV",
                protocol = RemoteProtocol.WEBDAV,
                host = "nas.local",
                port = 8443,
                username = "media",
                useHttps = true,
            ),
        )
        val encoded = ConnectionCodec.encode(profiles)
        val decoded = ConnectionCodec.decode(encoded)
        assertEquals(3, decoded.size)
        assertEquals(RemoteProtocol.VNC, decoded[0].protocol)
        assertEquals("AA:BB:CC:DD:EE:FF", decoded[0].macAddress)
        assertEquals(RemoteProtocol.WEBDAV, decoded[2].protocol)
        assertTrue(decoded[2].useHttps)
    }

    @Test
    fun lanHostSuggestedProtocol_neverFalselySuggestsSsh() {
        val httpOnly = LanHost("192.168.1.10", "router", listOf(80, 443), 5)
        assertEquals(null, httpOnly.suggestedProtocol())

        val rdpHost = LanHost("192.168.1.20", "desktop", listOf(3389, 445), 3)
        assertEquals(RemoteProtocol.RDP, rdpHost.suggestedProtocol())

        val vncHost = LanHost("192.168.1.30", "pi", listOf(5900), 4)
        assertEquals(RemoteProtocol.VNC, vncHost.suggestedProtocol())
    }

    @Test
    fun hidReports_buildValidMouseKeyboardAndConsumerPackets() {
        val mouse = HidReports.mouseReport(1, 200, -200, 3)
        assertEquals(4, mouse.size)
        assertEquals(1.toByte(), mouse[0])
        assertEquals(127.toByte(), mouse[1])
        assertEquals((-127).toByte(), mouse[2])
        assertEquals(3.toByte(), mouse[3])

        val (modA, keyA) = HidReports.charToHid('A')!!
        assertEquals(HidReports.MOD_LSHIFT, modA)
        assertEquals(0x04, keyA)

        val kbd = HidReports.keyboardReport(modA, keyA)
        assertEquals(8, kbd.size)
        assertEquals(HidReports.MOD_LSHIFT.toByte(), kbd[0])
        assertEquals(0x04.toByte(), kbd[2])

        val media = HidReports.consumerReport(HidReports.MEDIA_PLAY_PAUSE)
        assertEquals(2, media.size)
        assertEquals(0xCD.toByte(), media[0])
        assertEquals(0x00.toByte(), media[1])
    }

    @Test
    fun clipboardSync_storesLatestAndDeduplicatesHistory() {
        ClipboardSync.clear()
        ClipboardSync.push("hello", "Phone")
        ClipboardSync.push("world", "Browser")
        ClipboardSync.push("hello", "VNC")
        assertEquals("hello", ClipboardSync.latest.value?.text)
        assertEquals("VNC", ClipboardSync.latest.value?.source)
        assertEquals(2, ClipboardSync.history.value.size)
    }
}
