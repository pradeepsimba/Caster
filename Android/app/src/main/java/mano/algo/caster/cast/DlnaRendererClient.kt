package mano.algo.caster.cast

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mano.algo.caster.CrashLog
import mano.algo.caster.tv.LanNetwork
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

data class DlnaRenderer(
    val id: String,
    val name: String,
    val host: String,
    val avTransportControlUrl: String,
)

/**
 * Discovers UPnP/DLNA `MediaRenderer:1` devices on the LAN via SSDP and pushes media URLs
 * using `AVTransport:1` (`SetAVTransportURI` + `Play`).
 */
object DlnaRendererClient {

    private const val SSDP_ADDR = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val AV_TRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _renderers = MutableStateFlow<List<DlnaRenderer>>(emptyList())
    val renderers: StateFlow<List<DlnaRenderer>> = _renderers.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    fun discover(context: Context? = null) {
        if (_scanning.value) return
        _scanning.value = true
        scope.launch {
            try {
                val found = LinkedHashMap<String, DlnaRenderer>()
                val query = (
                    "M-SEARCH * HTTP/1.1\r\n" +
                        "HOST: $SSDP_ADDR:$SSDP_PORT\r\n" +
                        "MAN: \"ssdp:discover\"\r\n" +
                        "MX: 2\r\n" +
                        "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
                    ).toByteArray(Charsets.UTF_8)

                val locations = LinkedHashSet<String>()
                DatagramSocket().use { sock ->
                    LanNetwork.bind(sock)
                    sock.soTimeout = 2200
                    sock.broadcast = true
                    val group = InetAddress.getByName(SSDP_ADDR)
                    sock.send(DatagramPacket(query, query.size, group, SSDP_PORT))
                    val buf = ByteArray(2048)
                    val deadline = System.currentTimeMillis() + 2400L
                    while (System.currentTimeMillis() < deadline) {
                        val pkt = DatagramPacket(buf, buf.size)
                        try {
                            sock.receive(pkt)
                            val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                            parseHeader(msg, "LOCATION")?.let { locations.add(it) }
                        } catch (_: Exception) {
                            break
                        }
                    }
                }

                for (loc in locations) {
                    parseRendererDescription(loc)?.let { found[it.id] = it }
                }
                _renderers.value = found.values.toList()
                context?.let { CrashLog.note(it, "DLNA scan found ${found.size} renderer(s)") }
            } catch (e: Exception) {
                context?.let { CrashLog.note(it, "DLNA scan failed: ${e.message}") }
            } finally {
                _scanning.value = false
            }
        }
    }

    fun castUrl(
        renderer: DlnaRenderer,
        mediaUrl: String,
        title: String = "Caster Stream",
        onResult: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        scope.launch {
            val safeTitle = escapeXml(title.ifBlank { "Caster Stream" })
            val safeUrl = escapeXml(mediaUrl)
            val metadata = escapeXml(
                """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>$safeTitle</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:*:*">$safeUrl</res></item></DIDL-Lite>""",
            )
            val setUriBody = """<u:SetAVTransportURI xmlns:u="$AV_TRANSPORT_SERVICE"><InstanceID>0</InstanceID><CurrentURI>$safeUrl</CurrentURI><CurrentURIMetaData>$metadata</CurrentURIMetaData></u:SetAVTransportURI>"""
            val okSet = sendSoap(renderer.avTransportControlUrl, "SetAVTransportURI", setUriBody)
            if (!okSet) {
                onResult(false, "Failed to set URI on ${renderer.name}")
                return@launch
            }
            val playBody = """<u:Play xmlns:u="$AV_TRANSPORT_SERVICE"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play>"""
            val okPlay = sendSoap(renderer.avTransportControlUrl, "Play", playBody)
            onResult(okPlay, if (okPlay) "Playing on ${renderer.name}" else "Set URI but Play failed on ${renderer.name}")
        }
    }

    fun stop(renderer: DlnaRenderer) {
        scope.launch {
            sendSoap(renderer.avTransportControlUrl, "Stop", """<u:Stop xmlns:u="$AV_TRANSPORT_SERVICE"><InstanceID>0</InstanceID></u:Stop>""")
        }
    }

    fun pause(renderer: DlnaRenderer) {
        scope.launch {
            sendSoap(renderer.avTransportControlUrl, "Pause", """<u:Pause xmlns:u="$AV_TRANSPORT_SERVICE"><InstanceID>0</InstanceID></u:Pause>""")
        }
    }

    fun resume(renderer: DlnaRenderer) {
        scope.launch {
            sendSoap(renderer.avTransportControlUrl, "Play", """<u:Play xmlns:u="$AV_TRANSPORT_SERVICE"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play>""")
        }
    }

    fun seekTo(renderer: DlnaRenderer, positionMs: Long) {
        val totalSec = (positionMs.coerceAtLeast(0L) / 1000L)
        val hh = totalSec / 3600L
        val mm = (totalSec % 3600L) / 60L
        val ss = totalSec % 60L
        val target = "%02d:%02d:%02d".format(hh, mm, ss)
        scope.launch {
            sendSoap(
                renderer.avTransportControlUrl,
                "Seek",
                """<u:Seek xmlns:u="$AV_TRANSPORT_SERVICE"><InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>$target</Target></u:Seek>""",
            )
        }
    }

    internal fun parseRendererDescription(locationUrl: String): DlnaRenderer? {
        return runCatching {
            val url = URL(locationUrl)
            val conn = LanNetwork.open(url) as HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout = 2000
            val xml = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parseRendererXml(locationUrl, xml)
        }.getOrNull()
    }

    internal fun parseRendererXml(locationUrl: String, xml: String): DlnaRenderer? {
        val avIdx = xml.indexOf(AV_TRANSPORT_SERVICE)
        if (avIdx < 0) return null
        val serviceBlockEnd = xml.indexOf("</service>", avIdx).takeIf { it > avIdx } ?: xml.length
        val serviceSlice = xml.substring(avIdx, serviceBlockEnd)
        val controlRel = extractTag(serviceSlice, "controlURL") ?: return null
        val friendlyName = extractTag(xml, "friendlyName") ?: URL(locationUrl).host
        val udn = extractTag(xml, "UDN") ?: locationUrl
        val base = URL(locationUrl)
        val resolvedControl = URL(base, controlRel).toString()
        return DlnaRenderer(
            id = udn,
            name = friendlyName,
            host = base.host,
            avTransportControlUrl = resolvedControl,
        )
    }

    private fun sendSoap(controlUrl: String, action: String, innerBody: String): Boolean {
        return runCatching {
            val envelope = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body>$innerBody</s:Body></s:Envelope>"""
            val conn = LanNetwork.open(URL(controlUrl)) as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 2500
            conn.readTimeout = 2500
            conn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            conn.setRequestProperty("SOAPACTION", "\"$AV_TRANSPORT_SERVICE#$action\"")
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(envelope) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }

    private fun parseHeader(raw: String, name: String): String? {
        val prefix = "$name:"
        for (line in raw.lineSequence()) {
            if (line.startsWith(prefix, ignoreCase = true)) {
                return line.substring(prefix.length).trim()
            }
        }
        return null
    }

    private fun extractTag(xml: String, tag: String): String? {
        val start = xml.indexOf("<$tag>")
        if (start < 0) return null
        val end = xml.indexOf("</$tag>", start)
        if (end < 0) return null
        return xml.substring(start + tag.length + 2, end).trim()
    }

    private fun escapeXml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
