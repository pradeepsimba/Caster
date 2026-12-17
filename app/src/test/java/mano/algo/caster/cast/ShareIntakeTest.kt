package mano.algo.caster.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareIntakeTest {
    @Test
    fun `extractHttpUrl finds and trims urls from shared text`() {
        assertEquals(
            "https://example.com/watch?v=123",
            ShareIntake.extractHttpUrl("Check this out: https://example.com/watch?v=123."),
        )
        assertEquals(
            "http://192.168.1.50:8080/live.m3u8",
            ShareIntake.extractHttpUrl("http://192.168.1.50:8080/live.m3u8"),
        )
        assertNull(ShareIntake.extractHttpUrl("Just some plain text without a link"))
        assertNull(ShareIntake.extractHttpUrl("ftp://example.com/file.mp4"))
    }
}
