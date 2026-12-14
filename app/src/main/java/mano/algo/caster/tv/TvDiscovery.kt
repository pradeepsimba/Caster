package mano.algo.caster.tv

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

data class DiscoveredTv(
    val host: String,
    val name: String,
    val kindHint: String,
)

/**
 * Fast SSDP multicast scanner for discovering TVs (LG, Samsung, Android/Fire TV) on the local Wi-Fi.
 */
object TvDiscovery {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _devices = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val devices: StateFlow<List<DiscoveredTv>> = _devices.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private const val SSDP_ADDR = "239.255.255.250"
    private const val SSDP_PORT = 1900

    fun scan(context: Context) {
        if (_scanning.value) return
        _scanning.value = true
        scope.launch {
            try {
                LanNetwork.refresh(context)
                val found = linkedMapOf<String, DiscoveredTv>()
                val queries = listOf(
                    buildMSearch("urn:dial-multiscreen-org:service:dial:1"),
                    buildMSearch("urn:schemas-upnp-org:device:MediaRenderer:1"),
                    buildMSearch("ssdp:all"),
                )
                DatagramSocket(null).use { sock ->
                    sock.reuseAddress = true
                    sock.bind(InetSocketAddress(0))
                    sock.soTimeout = 450
                    LanNetwork.bind(sock)

                    val group = InetAddress.getByName(SSDP_ADDR)
                    for (q in queries) {
                        val bytes = q.toByteArray(Charsets.US_ASCII)
                        runCatching { sock.send(DatagramPacket(bytes, bytes.size, group, SSDP_PORT)) }
                    }

                    val buf = ByteArray(4096)
                    val deadline = System.currentTimeMillis() + 2400L
                    while (System.currentTimeMillis() < deadline) {
                        val pkt = DatagramPacket(buf, buf.size)
                        val ok = runCatching { sock.receive(pkt) }.isSuccess
                        if (!ok) continue
                        val host = pkt.address?.hostAddress ?: continue
                        val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val parsed = parseSsdpResponse(host, msg) ?: continue
                        val prev = found[host]
                        if (prev == null || (prev.name == host && parsed.name != host)) {
                            found[host] = parsed
                            _devices.value = found.values.toList()
                        }
                    }
                }
            } finally {
                _scanning.value = false
            }
        }
    }

    internal fun parseSsdpResponse(host: String, raw: String): DiscoveredTv? {
        val lower = raw.lowercase()
        val server = lineValue(raw, "server")
        val st = lineValue(raw, "st")
        val usn = lineValue(raw, "usn")
        val kindHint = when {
            "webos" in lower || "lge" in lower -> "LG webOS"
            "samsung" in lower || "tizen" in lower -> "Samsung TV"
            "android" in lower || "chromecast" in lower || "google" in lower -> "Android TV"
            "fire" in lower || "amazon" in lower -> "Fire TV"
            "dial" in lower || "mediarenderer" in lower -> "Smart TV"
            else -> return null
        }
        val friendly = server.substringBefore('/').trim().takeIf { it.isNotBlank() && !it.startsWith("Linux") }
            ?: st.substringAfterLast(':').takeIf { it.isNotBlank() }
            ?: usn.substringAfter("::").takeIf { it.isNotBlank() }
            ?: host
        return DiscoveredTv(host = host, name = "$kindHint ($friendly)".take(42), kindHint = kindHint)
    }

    private fun lineValue(raw: String, header: String): String {
        val prefix = "$header:"
        return raw.lineSequence()
            .firstOrNull { it.trimStart().startsWith(prefix, ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            .orEmpty()
    }

    private fun buildMSearch(st: String): String =
        "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: $SSDP_ADDR:$SSDP_PORT\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\n" +
            "ST: $st\r\n\r\n"
}
