package mano.algo.caster.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import mano.algo.caster.server.NetworkUtils
import mano.algo.caster.tv.LanNetwork
import mano.algo.caster.tv.WakeOnLan
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

private val WHITESPACE_REGEX = Regex("\\s+")

/** Discovered LAN host and open service ports. */
data class LanHost(
    val ip: String,
    val hostname: String,
    val openPorts: List<Int>,
    val latencyMs: Long,
    val mac: String? = null,
) {
    /** Returns a matching remote profile protocol ONLY when its actual port is open, or null if none. */
    fun suggestedProtocol(): RemoteProtocol? = when {
        22 in openPorts -> RemoteProtocol.SSH
        3389 in openPorts -> RemoteProtocol.RDP
        5900 in openPorts -> RemoteProtocol.VNC
        23 in openPorts -> RemoteProtocol.TELNET
        21 in openPorts -> RemoteProtocol.FTP
        else -> null
    }

    fun isWebHost(): Boolean = openPorts.any { it in LanScanner.WEB_PORTS }
}

/** Result of a single TCP port / latency diagnostic probe. */
data class ProbeResult(
    val host: String,
    val port: Int,
    val reachable: Boolean,
    val latencyMs: Long,
    val detail: String,
    val banner: String = "",
)

/**
 * Parallel LAN service scanner and network diagnostic toolset.
 * Combines fast TCP port probing with ICMP/ARP reachability and lightweight banner inspection.
 */
object LanScanner {
    val SCAN_PORTS = listOf(21, 22, 23, 53, 80, 443, 445, 554, 631, 3389, 5000, 5555, 5900, 8008, 8080, 8443, 9100)
    val EXTRA_PORTS = listOf(25, 110, 139, 143, 515, 548, 873, 1883, 3000, 3306, 5001, 5432, 6379, 8000, 8001, 8081, 8123, 8888, 9000, 9090, 27017)
    val WEB_PORTS = setOf(80, 443, 3000, 5000, 5001, 8000, 8008, 8080, 8081, 8123, 8443, 8888, 9000, 9090)
    val HTTPS_PORTS = setOf(443, 5001, 8443)

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _hosts = MutableStateFlow<List<LanHost>>(emptyList())
    val hosts: StateFlow<List<LanHost>> = _hosts.asStateFlow()

    fun clear() {
        _hosts.value = emptyList()
        _progress.value = 0f
    }

    fun portLabel(port: Int): String = when (port) {
        21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        25 -> "SMTP"
        53 -> "DNS"
        80 -> "HTTP"
        110 -> "POP3"
        139 -> "NetBIOS"
        143 -> "IMAP"
        443 -> "HTTPS"
        445 -> "SMB"
        515 -> "LPD Print"
        548 -> "AFP"
        554 -> "RTSP"
        631 -> "IPP Print"
        873 -> "rsync"
        1883 -> "MQTT"
        3000 -> "Web App"
        3306 -> "MySQL"
        3389 -> "RDP"
        5000 -> "UPnP/Web"
        5001 -> "NAS HTTPS"
        5432 -> "Postgres"
        5555 -> "ADB"
        5900 -> "VNC"
        6379 -> "Redis"
        8000 -> "HTTP-Alt"
        8001 -> "TV/Web"
        8008 -> "Cast"
        8080 -> "HTTP-Alt"
        8081 -> "HTTP-Alt"
        8123 -> "Home Asst"
        8443 -> "HTTPS-Alt"
        8888 -> "HTTP-Alt"
        9000 -> "Web/Admin"
        9090 -> "Web/Cockpit"
        9100 -> "Raw Print"
        27017 -> "MongoDB"
        else -> ":$port"
    }

    fun protocolForPort(port: Int): RemoteProtocol? = when (port) {
        22 -> RemoteProtocol.SSH
        3389 -> RemoteProtocol.RDP
        5900 -> RemoteProtocol.VNC
        23 -> RemoteProtocol.TELNET
        21 -> RemoteProtocol.FTP
        else -> null
    }

    fun webUrlFor(ip: String, port: Int): String? {
        if (port !in WEB_PORTS) return null
        val scheme = if (port in HTTPS_PORTS) "https" else "http"
        return if ((scheme == "http" && port == 80) || (scheme == "https" && port == 443)) {
            "$scheme://$ip"
        } else {
            "$scheme://$ip:$port"
        }
    }

    suspend fun scanSubnet(context: Context): List<LanHost> = withContext(Dispatchers.IO) {
        if (!_scanning.compareAndSet(false, true)) return@withContext _hosts.value
        _progress.value = 0f
        _hosts.value = emptyList()
        try {
            LanNetwork.refresh(context)
            val localIp = NetworkUtils.resolveLocalIpv4(context)?.hostAddress ?: return@withContext emptyList()
            val prefix = localIp.substringBeforeLast('.', "")
            if (prefix.isEmpty()) return@withContext emptyList()
            val selfLastOctet = localIp.substringAfterLast('.').toIntOrNull() ?: -1
            val arpTable = readArpTable(prefix)

            val gate = Semaphore(32)
            var done = 0
            val discovered = coroutineScope {
                (1..254).filter { it != selfLastOctet }.map { octet ->
                    async {
                        val ip = "$prefix.$octet"
                        val host = gate.withPermit { probeHost(context, ip, arpTable[ip], ip in arpTable) }
                        synchronized(this@LanScanner) {
                            done++
                            _progress.value = done / 253f
                        }
                        if (host != null) {
                            synchronized(this@LanScanner) {
                                _hosts.value = (_hosts.value + host).sortedBy {
                                    it.ip.substringAfterLast('.').toIntOrNull() ?: 999
                                }
                            }
                        }
                        host
                    }
                }.awaitAll().filterNotNull()
            }
            discovered
        } finally {
            _scanning.value = false
            _progress.value = 1f
        }
    }

    /** Probes additional common server/dev/IoT ports on a single host and updates [hosts]. */
    suspend fun scanHostExtraPorts(context: Context, ip: String): List<Int> = withContext(Dispatchers.IO) {
        val newlyOpen = coroutineScope {
            EXTRA_PORTS.map { port ->
                async {
                    if (tryTcp(context, ip, port, timeoutMs = 220)) port else null
                }
            }.awaitAll().filterNotNull()
        }
        if (newlyOpen.isNotEmpty()) {
            synchronized(this@LanScanner) {
                _hosts.value = _hosts.value.map { h ->
                    if (h.ip == ip) h.copy(openPorts = (h.openPorts + newlyOpen).distinct().sorted()) else h
                }
            }
        }
        newlyOpen
    }

    private fun readArpTable(prefix: String): Map<String, String> = runCatching {
        val map = mutableMapOf<String, String>()
        File("/proc/net/arp").readLines().drop(1).forEach { line ->
            val cols = line.trim().split(WHITESPACE_REGEX)
            val ip = cols.firstOrNull() ?: return@forEach
            val flags = cols.getOrNull(2)
            val mac = cols.getOrNull(3)?.let { WakeOnLan.normalize(it) }.orEmpty()
            if (ip.startsWith("$prefix.") && flags != "0x0") {
                map[ip] = mac
            }
        }
        map
    }.getOrDefault(emptyMap())

    private suspend fun probeHost(context: Context, ip: String, mac: String?, inArp: Boolean): LanHost? = coroutineScope {
        val reachJob = if (!inArp) {
            async {
                val t0 = System.currentTimeMillis()
                val ok = runCatching { InetAddress.getByName(ip).isReachable(120) }.getOrDefault(false)
                ok to (System.currentTimeMillis() - t0).coerceAtLeast(1)
            }
        } else null
        val portJobs = SCAN_PORTS.map { port ->
            async {
                val t0 = System.currentTimeMillis()
                if (tryTcp(context, ip, port, timeoutMs = 160)) {
                    port to (System.currentTimeMillis() - t0).coerceAtLeast(1)
                } else null
            }
        }
        val openPairs = portJobs.awaitAll().filterNotNull()
        val open = openPairs.map { it.first }.sorted()
        var minRtt = openPairs.minOfOrNull { it.second } ?: Long.MAX_VALUE

        if (open.isEmpty()) {
            val reachResult = reachJob?.await()
            val alive = inArp || (reachResult?.first == true)
            if (!alive) return@coroutineScope null
            minRtt = reachResult?.second ?: 1L
        } else {
            reachJob?.cancel()
        }

        LanHost(
            ip = ip,
            hostname = ip,
            openPorts = open,
            latencyMs = minRtt,
            mac = mac?.takeIf { it.isNotBlank() },
        )
    }

    fun tryTcp(context: Context?, host: String, port: Int, timeoutMs: Int = 1500): Boolean {
        val sock = Socket()
        return try {
            if (context != null) LanNetwork.bind(sock)
            sock.connect(InetSocketAddress(host, port), timeoutMs)
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { sock.close() }
        }
    }

    suspend fun probeDiagnostic(context: Context?, host: String, port: Int, timeoutMs: Int = 2500): ProbeResult =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isEmpty()) {
                return@withContext ProbeResult(host, port, false, 0, "Host is empty")
            }
            val t0 = System.currentTimeMillis()
            val sock = Socket()
            var ok = false
            var rtt = 0L
            var banner = ""
            try {
                if (context != null) LanNetwork.bind(sock)
                sock.connect(InetSocketAddress(cleanHost, port), timeoutMs)
                rtt = (System.currentTimeMillis() - t0).coerceAtLeast(1)
                ok = true
                banner = readServiceBanner(sock, cleanHost, port)
            } catch (_: Exception) {
                ok = false
                rtt = (System.currentTimeMillis() - t0).coerceAtLeast(1)
            } finally {
                runCatching { sock.close() }
            }
            val detail = if (ok) {
                buildString {
                    append("Port $port (${portLabel(port)}) is open · ${rtt}ms")
                    if (banner.isNotBlank()) append(" · $banner")
                }
            } else {
                val pingOk = runCatching { InetAddress.getByName(cleanHost).isReachable(1500) }.getOrDefault(false)
                if (pingOk) "Host responds to ping, but port $port is closed/filtered"
                else "Host unreachable or timed out on port $port"
            }
            ProbeResult(cleanHost, port, ok, if (ok) rtt else 0, detail, banner)
        }

    private fun readServiceBanner(sock: Socket, host: String, port: Int): String = runCatching {
        sock.soTimeout = 700
        val out = sock.getOutputStream()
        val inp = sock.getInputStream()
        if (port in WEB_PORTS && port !in HTTPS_PORTS) {
            out.write("HEAD / HTTP/1.0\r\nHost: $host\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush()
            val buf = ByteArray(512)
            val n = inp.read(buf)
            if (n <= 0) return@runCatching ""
            val lines = String(buf, 0, n, Charsets.UTF_8).lines()
            val status = lines.firstOrNull()?.trim().orEmpty()
            val server = lines.firstOrNull { it.startsWith("Server:", ignoreCase = true) }?.trim().orEmpty()
            listOf(status, server).filter { it.isNotBlank() }.joinToString(" · ").take(120)
        } else if (port in setOf(21, 22, 23, 25, 110, 143, 554, 5900)) {
            val buf = ByteArray(256)
            val n = inp.read(buf)
            if (n <= 0) return@runCatching ""
            String(buf, 0, n, Charsets.UTF_8)
                .replace(Regex("[\\r\\n\\x00-\\x1F]+"), " ")
                .trim()
                .take(100)
        } else {
            ""
        }
    }.getOrDefault("")
}
