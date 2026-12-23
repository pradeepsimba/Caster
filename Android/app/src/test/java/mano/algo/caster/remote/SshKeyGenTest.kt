package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SshKeyGenTest {
    @Test
    fun `generateRsa2048 produces valid OpenSSH public key and install command`() {
        val kp = SshKeyGen.generateRsa2048("test@caster")
        assertTrue(kp.privateKeyPem.contains("PRIVATE KEY"))
        assertTrue(kp.publicKeyOpenSsh.startsWith("ssh-rsa "))
        assertEquals(kp.publicKeyOpenSsh, SshKeyGen.publicKeyFromPrivate(kp.privateKeyPem, comment = "test@caster"))
        val cmd = SshKeyGen.buildInstallCommand(kp.publicKeyOpenSsh)
        assertTrue(cmd.contains("authorized_keys"))
        assertTrue(cmd.contains("ssh-rsa "))
    }
}
