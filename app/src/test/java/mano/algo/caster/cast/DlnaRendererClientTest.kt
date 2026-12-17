package mano.algo.caster.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DlnaRendererClientTest {

    @Test
    fun parseRendererXml_extractsFriendlyNameAndAvTransportUrl() {
        val xml = """
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Living Room TV</friendlyName>
                <UDN>uuid:1234-5678</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport1</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val renderer = DlnaRendererClient.parseRendererXml("http://192.168.1.55:1400/xml/device.xml", xml)
        assertNotNull(renderer)
        assertEquals("uuid:1234-5678", renderer!!.id)
        assertEquals("Living Room TV", renderer.name)
        assertEquals("192.168.1.55", renderer.host)
        assertEquals("http://192.168.1.55:1400/upnp/control/AVTransport1", renderer.avTransportControlUrl)
    }

    @Test
    fun parseRendererXml_returnsNullWithoutAvTransport() {
        val xml = "<root><device><friendlyName>Printer</friendlyName></device></root>"
        assertNull(DlnaRendererClient.parseRendererXml("http://192.168.1.10/desc.xml", xml))
    }
}
