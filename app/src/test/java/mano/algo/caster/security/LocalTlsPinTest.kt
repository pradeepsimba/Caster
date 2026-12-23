package mano.algo.caster.security

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalTlsPinTest {
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("local_tls_pin_test").toFile()
        LocalTlsPin.clearAll()
    }

    @After
    fun tearDown() {
        LocalTlsPin.clearAll()
        tempDir.deleteRecursively()
    }

    @Test
    fun verifyPinPinsOnFirstUseAndRejectsChanges() {
        assertTrue(LocalTlsPin.verifyPin("cast:192.168.1.5", "AA:BB:CC"))
        assertTrue(LocalTlsPin.verifyPin("cast:192.168.1.5", "aa:bb:cc"))
        assertFalse(LocalTlsPin.verifyPin("cast:192.168.1.5", "DD:EE:FF"))
        assertEquals("AA:BB:CC", LocalTlsPin.getPin("cast:192.168.1.5"))
    }

    @Test
    fun verifyPinRejectsBlankFingerprint() {
        assertFalse(LocalTlsPin.verifyPin("firetv:192.168.1.9", "   "))
        assertNull(LocalTlsPin.getPin("firetv:192.168.1.9"))
    }

    @Test
    fun pinsPersistAcrossReload() {
        val file = File(tempDir, LocalTlsPin.FILE_NAME)
        LocalTlsPin.init(file)
        assertTrue(LocalTlsPin.verifyPin("cast:192.168.1.10", "11:22:33"))
        assertTrue(file.exists())

        LocalTlsPin.clearAll()
        assertNull(LocalTlsPin.getPin("cast:192.168.1.10"))

        LocalTlsPin.init(file)
        assertEquals("11:22:33", LocalTlsPin.getPin("cast:192.168.1.10"))
        assertFalse(LocalTlsPin.verifyPin("cast:192.168.1.10", "44:55:66"))
    }

    @Test
    fun clearRemovesPinFromDisk() {
        val file = File(tempDir, LocalTlsPin.FILE_NAME)
        LocalTlsPin.init(file)
        assertTrue(LocalTlsPin.verifyPin("firetv:192.168.1.20", "AA:11"))
        LocalTlsPin.clear("firetv:192.168.1.20")

        LocalTlsPin.clearAll()
        LocalTlsPin.init(file)
        assertNull(LocalTlsPin.getPin("firetv:192.168.1.20"))
    }
}
