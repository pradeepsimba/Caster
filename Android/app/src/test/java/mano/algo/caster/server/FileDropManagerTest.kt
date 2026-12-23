package mano.algo.caster.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileDropManagerTest {
    @Test
    fun `sanitizeFileName strips traversal and unsafe characters`() {
        assertEquals("secret.txt", FileDropManager.sanitizeFileName("../../etc/secret.txt"))
        assertEquals("my_file _1_.mp4", FileDropManager.sanitizeFileName("C:\\tmp\\my:file (1).mp4"))
        assertTrue(FileDropManager.sanitizeFileName("   ").startsWith("upload_"))
        assertEquals(120, FileDropManager.sanitizeFileName("a".repeat(200)).length)
    }
}
