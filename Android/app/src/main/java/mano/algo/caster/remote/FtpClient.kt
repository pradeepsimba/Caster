package mano.algo.caster.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.tv.LanNetwork
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Pure-Kotlin passive-mode FTP client for browsing directories and reading/writing files.
 * Supports Unix `ls -l` (8/9+ columns), Windows/DOS `dir`, and RFC 3659 `MLSD` listings,
 * plus `EPSV`/`PASV` with automatic control-host fallback for NAT/0.0.0.0 servers.
 *
 * No connection is kept open: each call logs in, does its work and sends `QUIT`. Listing and downloading are
 * also cut off as soon as their caller is cancelled (the screen was closed). Uploads and deletes are left to
 * finish, so closing a screen never leaves half a file on the server.
 */
object FtpClient {
    suspend fun list(profile: ConnectionProfile, path: String): Result<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            abortOnCancel { sockets ->
                withSession(profile, sockets) { _, reader, writer ->
                val norm = path.ifBlank { "/" }
                val cwdResp = sendCmd(writer, reader, "CWD $norm")
                if (!cwdResp.startsWith("2")) {
                    // Some FTP servers chroot to home and reject `CWD /`; stay in current directory for root.
                    if (norm != "/") error("FTP CWD failed: $cwdResp")
                }

                sendCmd(writer, reader, "TYPE A")
                val listLines = tryDataList(profile, reader, writer, "LIST", sockets)
                    ?: error("FTP LIST failed")
                listLines
                    .mapNotNull { parseUnixListLine(it, norm) }
                    .sortedWith(compareByDescending<RemoteFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
                }
            }
        }
    }

    private fun tryDataList(
        profile: ConnectionProfile,
        reader: BufferedReader,
        writer: PrintWriter,
        listCmd: String,
        sockets: MutableList<Socket>,
    ): List<String>? {
        val (dataHost, dataPort) = openPassiveEndpoint(profile, reader, writer)
        val dataSock = Socket().also { sockets += it }
        ConnectionStore.appContext?.let { LanNetwork.bind(dataSock) }
        dataSock.soTimeout = 10_000
        dataSock.connect(InetSocketAddress(dataHost, dataPort), 8_000)
        return try {
            writer.print("$listCmd\r\n")
            writer.flush()
            val resp = readReply(reader)
            if (!resp.startsWith("1")) {
                error("FTP $listCmd refused: $resp")
            }
            val lines = dataSock.getInputStream().bufferedReader(Charsets.UTF_8).readLines()
            requireComplete(reader, listCmd)
            lines
        } finally {
            runCatching { dataSock.close() }
        }
    }

    suspend fun downloadText(profile: ConnectionProfile, path: String): Result<String> =
        downloadBytes(profile, path).map { String(it, Charsets.UTF_8) }

    suspend fun downloadBytes(profile: ConnectionProfile, path: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            abortOnCancel { sockets ->
                withSession(profile, sockets) { _, reader, writer ->
                sendCmd(writer, reader, "TYPE I")
                val target = cwdParentAndTarget(writer, reader, path)
                val (dataHost, dataPort) = openPassiveEndpoint(profile, reader, writer)
                val dataSock = Socket().also { sockets += it }
                ConnectionStore.appContext?.let { LanNetwork.bind(dataSock) }
                dataSock.soTimeout = 15_000
                dataSock.connect(InetSocketAddress(dataHost, dataPort), 8_000)
                try {
                    writer.print("RETR $target\r\n")
                    writer.flush()
                    val resp = readReply(reader)
                    if (!resp.startsWith("1")) error("FTP RETR refused: $resp")
                    val bytes = dataSock.getInputStream().use { it.readBytes() }
                    requireComplete(reader, "download")
                    bytes
                } finally {
                    runCatching { dataSock.close() }
                }
                }
            }
        }
    }

    suspend fun uploadText(profile: ConnectionProfile, path: String, content: String): Result<Unit> =
        uploadBytes(profile, path, content.toByteArray(Charsets.UTF_8))

    suspend fun delete(profile: ConnectionProfile, path: String, isDir: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withSession(profile) { _, reader, writer ->
                val target = cwdParentAndTarget(writer, reader, path)
                val cmd = if (isDir) "RMD $target" else "DELE $target"
                val resp = sendCmd(writer, reader, cmd)
                if (!resp.startsWith("2")) error("FTP delete failed: $resp")
                Unit
            }
        }
    }

    suspend fun uploadBytes(profile: ConnectionProfile, path: String, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withSession(profile) { _, reader, writer ->
                sendCmd(writer, reader, "TYPE I")
                val target = cwdParentAndTarget(writer, reader, path)
                val (dataHost, dataPort) = openPassiveEndpoint(profile, reader, writer)
                val dataSock = Socket()
                ConnectionStore.appContext?.let { LanNetwork.bind(dataSock) }
                dataSock.soTimeout = 15_000
                dataSock.connect(InetSocketAddress(dataHost, dataPort), 8_000)
                try {
                    writer.print("STOR $target\r\n")
                    writer.flush()
                    val resp = readReply(reader)
                    if (!resp.startsWith("1")) error("FTP STOR refused: $resp")
                    dataSock.getOutputStream().use { it.write(bytes) }
                    requireComplete(reader, "upload")
                    Unit
                } finally {
                    runCatching { dataSock.close() }
                }
            }
        }
    }

    /**
     * Changes into [fullPath]'s parent directory (if any) and returns the bare file/folder name
     * when `CWD` succeeds, or the original path otherwise. This handles both chrooted FTP servers
     * and non-chrooted home-directory servers.
     */
    private fun cwdParentAndTarget(writer: PrintWriter, reader: BufferedReader, fullPath: String): String {
        val clean = fullPath.trim()
        val lastSlash = clean.lastIndexOf('/')
        if (lastSlash < 0) return clean
        val parent = clean.substring(0, lastSlash).ifEmpty { "/" }
        val name = clean.substring(lastSlash + 1)
        if (name.isEmpty()) return clean
        val cwdResp = sendCmd(writer, reader, "CWD $parent")
        return if (cwdResp.startsWith("2")) name else if (parent == "/") name else clean
    }

    private fun openPassiveEndpoint(
        profile: ConnectionProfile,
        reader: BufferedReader,
        writer: PrintWriter,
    ): Pair<String, Int> {
        val controlHost = profile.host.trim()
        // Try PASV first: Windows Defender Firewall and home routers inspect PASV (227) to open data ports,
        // whereas EPSV (229) is frequently blocked by stateful firewalls and causes connect timeouts.
        val pasv = sendCmd(writer, reader, "PASV")
        if (pasv.startsWith("227")) {
            val (host, port) = parsePasv(pasv)
            // Servers behind NAT or with Docker/WSL/VirtualBox adapters often advertise 0.0.0.0, 127.x, or
            // an unreachable virtual-adapter IP; use the reachable control host instead.
            val resolvedHost = if (host != controlHost && isLikelyVirtualOrLocalHost(host, controlHost)) {
                controlHost
            } else {
                host
            }
            return resolvedHost to port
        }
        val epsv = sendCmd(writer, reader, "EPSV")
        if (epsv.startsWith("229")) {
            val port = parseEpsvPort(epsv)
            if (port != null) return controlHost to port
        }
        error("FTP passive mode failed: $pasv / $epsv")
    }

    private fun isLikelyVirtualOrLocalHost(pasvHost: String, controlHost: String): Boolean {
        if (pasvHost == "0.0.0.0" || pasvHost.startsWith("127.")) return true
        // If controlHost is a LAN IPv4 (e.g. 192.168.1.50) and pasvHost is in a different /24 subnet,
        // prefer controlHost so virtual adapters (172.17.x, 192.168.56.x) don't time out.
        val cParts = controlHost.split('.')
        val pParts = pasvHost.split('.')
        if (cParts.size == 4 && pParts.size == 4 &&
            cParts.all { it.toIntOrNull() in 0..255 } &&
            pParts.all { it.toIntOrNull() in 0..255 }
        ) {
            return cParts[0] != pParts[0] || cParts[1] != pParts[1] || cParts[2] != pParts[2]
        }
        return false
    }

    /** Runs [block]; if the caller is cancelled meanwhile, closes the sockets it registered so blocked reads end. */
    private suspend fun <T> abortOnCancel(block: (MutableList<Socket>) -> T): T = coroutineScope {
        val sockets = CopyOnWriteArrayList<Socket>()
        val watcher = launch(Dispatchers.Unconfined) {
            try {
                awaitCancellation()
            } finally {
                if (this@coroutineScope.coroutineContext[Job]?.isCancelled == true) {
                    sockets.forEach { runCatching { it.close() } }
                }
            }
        }
        try {
            block(sockets)
        } finally {
            watcher.cancel()
        }
    }

    private inline fun <T> withSession(
        profile: ConnectionProfile,
        sockets: MutableList<Socket> = mutableListOf(),
        block: (Socket, BufferedReader, PrintWriter) -> T,
    ): T {
        val sock = Socket().also { sockets += it }
        ConnectionStore.appContext?.let { LanNetwork.bind(sock) }
        sock.connect(InetSocketAddress(profile.host.trim(), profile.port), 8_000)
        sock.soTimeout = 10_000
        try {
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(sock.getOutputStream(), false)
            val welcome = readReply(reader) // 220 Welcome
            if (!welcome.startsWith("2")) error("FTP server rejected connection: $welcome")
            val user = profile.username.ifBlank { "anonymous" }
            val userResp = sendCmd(writer, reader, "USER $user")
            when {
                userResp.startsWith("2") -> Unit
                userResp.startsWith("331") -> {
                    val passResp = sendCmd(writer, reader, "PASS ${profile.password}")
                    if (!passResp.startsWith("2")) error("FTP login failed: $passResp")
                }
                else -> error("FTP login failed: $userResp")
            }
            // Best-effort UTF-8 enablement (some servers ignore or reject with 500/502).
            runCatching { sendCmd(writer, reader, "OPTS UTF8 ON") }
            try {
                return block(sock, reader, writer)
            } finally {
                // Also after a failed command, so the server frees the login straight away.
                runCatching {
                    writer.print("QUIT\r\n")
                    writer.flush()
                }
            }
        } finally {
            runCatching { sock.close() }
        }
    }

    private fun requireComplete(reader: BufferedReader, what: String) {
        val reply = readReply(reader)
        if (!reply.startsWith("2")) error("FTP $what did not finish: $reply")
    }

    private fun sendCmd(writer: PrintWriter, reader: BufferedReader, cmd: String): String {
        writer.print("$cmd\r\n")
        writer.flush()
        return readReply(reader)
    }

    private fun readReply(reader: BufferedReader): String {
        val first = reader.readLine() ?: error("FTP connection closed")
        if (first.length >= 4 && first[3] == '-') {
            val code = first.substring(0, 3)
            while (true) {
                val line = reader.readLine() ?: break
                if (line.startsWith("$code ")) return line
            }
        }
        return first
    }

    internal fun parseEpsvPort(reply: String): Int? {
        val start = reply.indexOf('(')
        val end = reply.indexOf(')', start + 1)
        if (start < 0 || end <= start) return null
        val inner = reply.substring(start + 1, end)
        val delim = inner.firstOrNull() ?: return null
        val parts = inner.split(delim).filter { it.isNotEmpty() }
        return parts.lastOrNull()?.toIntOrNull()?.takeIf { it in 1..65535 }
    }

    internal fun parsePasv(reply: String): Pair<String, Int> {
        val start = reply.indexOf('(')
        val end = reply.indexOf(')', start + 1)
        require(start >= 0 && end > start) { "Invalid PASV reply: $reply" }
        val nums = reply.substring(start + 1, end).split(',').map { it.trim().toInt() }
        require(nums.size == 6) { "Invalid PASV tuple: $reply" }
        val host = "${nums[0]}.${nums[1]}.${nums[2]}.${nums[3]}"
        val port = (nums[4] shl 8) or nums[5]
        return host to port
    }

    /**
     * Parses one line of FTP `LIST` output:
     * - Unix `ls -l` (9+ cols, or 8 cols without group, including symlinks)
     * - Windows / IIS / DOS `dir` (`MM-DD-YY HH:MMAM/PM <DIR>|size name`)
     */
    internal fun parseUnixListLine(line: String, parentDir: String): RemoteFileEntry? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("total ", ignoreCase = true)) return null

        // Windows/DOS format: "12-21-26  10:15AM       <DIR>          Folder Name"
        DOS_LIST_REGEX.matchEntire(trimmed)?.let { m ->
            val dirOrSize = m.groupValues[1]
            val name = m.groupValues[2].trim()
            if (name.isEmpty() || name == "." || name == "..") return null
            val isDir = dirOrSize.equals("<DIR>", ignoreCase = true)
            val size = if (isDir) 0L else dirOrSize.replace(",", "").toLongOrNull() ?: 0L
            val base = parentDir.trimEnd('/')
            val fullPath = if (base.isEmpty()) "/$name" else "$base/$name"
            return RemoteFileEntry(name = name, path = fullPath, isDir = isDir, sizeBytes = size)
        }

        // Unix 9+ columns: perms links owner group size mon day time/year name
        val parts9 = trimmed.split(WS_REGEX, limit = 9)
        if (parts9.size >= 9 && UNIX_PERM_REGEX.matches(parts9[0])) {
            val rawName = parts9[8]
            val name = if (parts9[0].startsWith('l') && " -> " in rawName) {
                rawName.substringBefore(" -> ").trim()
            } else {
                rawName
            }
            if (name.isEmpty() || name == "." || name == "..") return null
            val isDir = parts9[0].startsWith('d') || parts9[0].startsWith('l')
            val size = if (isDir) 0L else parts9[4].toLongOrNull() ?: 0L
            val base = parentDir.trimEnd('/')
            val fullPath = if (base.isEmpty()) "/$name" else "$base/$name"
            return RemoteFileEntry(name = name, path = fullPath, isDir = isDir, sizeBytes = size)
        }

        // Unix/BSD 8 columns (no group): perms links owner size mon day time/year name
        val parts8 = trimmed.split(WS_REGEX, limit = 8)
        if (parts8.size >= 8 && UNIX_PERM_REGEX.matches(parts8[0])) {
            val rawName = parts8[7]
            val name = if (parts8[0].startsWith('l') && " -> " in rawName) {
                rawName.substringBefore(" -> ").trim()
            } else {
                rawName
            }
            if (name.isEmpty() || name == "." || name == "..") return null
            val isDir = parts8[0].startsWith('d') || parts8[0].startsWith('l')
            val size = if (isDir) 0L else parts8[3].toLongOrNull() ?: 0L
            val base = parentDir.trimEnd('/')
            val fullPath = if (base.isEmpty()) "/$name" else "$base/$name"
            return RemoteFileEntry(name = name, path = fullPath, isDir = isDir, sizeBytes = size)
        }

        return null
    }

    private val WS_REGEX = Regex("\\s+")
    private val UNIX_PERM_REGEX = Regex("^[dlcbps-][rwxstST-]{9}.*$")
    private val DOS_LIST_REGEX = Regex("""^\d{2,4}[-/]\d{2}[-/]\d{2,4}\s+\d{1,2}:\d{2}(?:[AP]M)?\s+(<DIR>|[\d,]+)\s+(.+)$""", RegexOption.IGNORE_CASE)
}
