package mano.algo.caster.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class BackupManagerTest {
    @Test
    fun roundTripEncryptAndDecrypt() {
        val payload = """{"version":1,"connections":"abc","snippets":"def"}"""
        val bundle = BackupManager.encryptPayload(payload, "correct-horse-battery")
        assertTrue(bundle.startsWith("CASTER_BACKUP_V1:"))
        assertNotEquals(payload, bundle)
        assertEquals(payload, BackupManager.decryptPayload(bundle, "correct-horse-battery"))
    }

    @Test
    fun wrongPassphraseFailsAuthentication() {
        val bundle = BackupManager.encryptPayload("secret-data", "pass1234")
        assertThrows(AEADBadTagException::class.java) {
            BackupManager.decryptPayload(bundle, "wrong-pass")
        }
    }

    @Test
    fun rejectsShortPassphraseAndMalformedBundle() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.encryptPayload("secret", "abc")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.decryptPayload("NOT_A_CASTER_BUNDLE", "pass1234")
        }
    }
}
