package mano.algo.caster.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrReaderHelpersTest {
    @Test
    fun parsesHttpAndHttpsLinks() {
        val https = ToolsHelpers.parseQrData("https://example.com/path?a=1")
        assertEquals(QrContentType.URL, https.type)
        assertEquals("https://example.com/path?a=1", https.urlToOpen)

        val http = ToolsHelpers.parseQrData("  HTTP://Example.COM/Test  ")
        assertEquals(QrContentType.URL, http.type)
        assertEquals("http://Example.COM/Test", http.urlToOpen)
    }

    @Test
    fun normalizesWwwLinksToHttps() {
        val res = ToolsHelpers.parseQrData("www.example.com/docs")
        assertEquals(QrContentType.URL, res.type)
        assertEquals("https://www.example.com/docs", res.urlToOpen)
    }

    @Test
    fun treatsPlainTextAndNonWebSchemesAsText() {
        val samples = listOf(
            "Hello world",
            "WIFI:T:WPA;S:Home;P:secret;;",
            "caster-pc://pair?host=192.168.1.5&port=8765&secret=abc",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "intent://scan/#Intent;end",
            "https://not a url.com",
            "https://",
            "www.",
            "www.nodot",
            "http://localhost",
        )
        for (sample in samples) {
            val res = ToolsHelpers.parseQrData(sample)
            assertEquals("Expected TEXT for: $sample", QrContentType.TEXT, res.type)
            assertNull("Expected null urlToOpen for: $sample", res.urlToOpen)
        }
    }
}
