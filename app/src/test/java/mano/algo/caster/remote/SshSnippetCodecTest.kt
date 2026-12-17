package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class SshSnippetCodecTest {
    @Test
    fun `encode and decode preserve labels, commands, and special separators`() {
        val items = listOf(
            SshSnippet(id = "1", label = "Disk", command = "df -h"),
            SshSnippet(id = "2", label = "Logs\\Sys", command = "journalctl -n 20\u001E\u001F"),
        )
        val decoded = SshSnippetCodec.decode(SshSnippetCodec.encode(items))
        assertEquals(items, decoded)
    }
}
