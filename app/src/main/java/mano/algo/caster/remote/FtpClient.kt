package mano.algo.caster.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mano.algo.caster.tv.LanNetwork
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Pure-Kotlin passive-mode FTP client for browsing directories and reading/writing text files.
 */
object FtpClient {
    suspend fun list(profile: ConnectionProfile, path: String): Result<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            withSession(profile) { ctrl, reader, writer ->
                val norm = path.ifBlank { "/" }
                sendCmd(writer, reader, "CWD $norm")
                val pasv = sendCmd(writer, reader, "PASV")
                val (dataHost, dataPort) = parsePasv(pasv)
                val dataSock = Socket()
                ConnectionStore.appContext?.let { LanNetwork.bind(dataSock) }
                dataSock.connect(InetSocketAddress(dataHost, dataPort), 8_000)
                try {
                    writer.print("LIST\r\n")
                    writer.flush()
                    val resp = readReply(reader)
                    if (!resp.startsWith("1")) error("FTP LIST refused: $resp")
                    val lines = dataSock.getInputStream().bufferedReader(Charsets.UTF_8).readLines()
                    readReply(reader) // 226 Transfer complete
                    lines.mapNotNull { parseUnixListLine(it, norm) }
                        .sortedWith(compareByDescending<RemoteFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
                } finally {
                    runCatching { dataSock.close() }
                }
            }
        }
    }

    suspend fun downloadText(profile: ConnectionProfile, path: String): Result<String> =
        downloadBytes(profile, path).map { String(it, Charsets.UTF_8) }

    suspend fun downloadBytes(profile: ConnectionProfile, path: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            withSession(profile) { _, reader, writer ->
                sendCmd(writer, reader, "TYPE I")
                val (dataHost, dataPort) = parsePasv(sendCmd(writer, reader, "PASV"))
                val dataSock = Socket()
                ConnectionStore.appContext?.let { LanNetwork.bind(dataSock) }
                dataSock.connect(InetSocketAddress(dataHost, dataPort), 8_000)
                try {
                    writer.print("RETR $path\r\n")
                    writer.flush()
                    val resp = readReply(reader)
                    if (!resp.startsWith("1")) error("FTP RETR refused: $resp")
                    val bytes = dataSock.getInputStream().use { it.readBytes() }
                    readReply(reader)
                    bytes
                } finally {
                    runCatching { dataSock.close() }
                }
            }
        }
    }

    suspend fun uploadText(profile: ConnectionProfile, path: String, content: String): Result<Unit> =
        uploadBytes(profile, path, content.toByteArray(Charsets.UTF_8))

    suspend fun uploadBytes(profile: ConnectionProfile, path: String, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withSession(profile) { _, reader, writer ->
                sendCmd(writer, reader, "TYPE I")
                val (dataHost, dataPort) = parsePasv(sendCmd(writer, reader, "PASV"))
                val dataSock = Socket()
                ConnectionStore.appContext?.let { LanNetwork.bind(dataSock) }
                dataSock.connect(InetSocketAddress(dataHost, dataPort), 8_000)
                try {
                    writer.print("STOR $path\r\n")
                    writer.flush()
                    val resp = readReply(reader)
                    if (!resp.startsWith("1")) error("FTP STOR refused: $resp")
                    dataSock.getOutputStream().use { it.write(bytes) }
                    readReply(reader)
                    Unit
                } finally {
                    runCatching { dataSock.close() }
                }
            }
        }
    }

    private inline fun <T> withSession(
        profile: ConnectionProfile,
        block: (Socket, BufferedReader, PrintWriter) -> T,
    ): T {
        val sock = Socket()
        ConnectionStore.appContext?.let { LanNetwork.bind(sock) }
        sock.connect(InetSocketAddress(profile.host.trim(), profile.port), 8_000)
        sock.soTimeout = 10_000
        try {
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(sock.getOutputStream(), false)
            readReply(reader) // 220 Welcome
            val user = profile.username.ifBlank { "anonymous" }
            val userResp = sendCmd(writer, reader, "USER $user")
            if (userResp.startsWith("331")) {
                val passResp = sendCmd(writer, reader, "PASS ${profile.password}")
                if (!passResp.startsWith("2")) error("FTP login failed: $passResp")
            }
            return block(sock, reader, writer).also {
                runCatching {
                    writer.print("QUIT\r\n")
                    writer.flush()
                }
            }
        } finally {
            runCatching { sock.close() }
        }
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

    internal fun parseUnixListLine(line: String, parentDir: String): RemoteFileEntry? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("total ")) return null
        val parts = trimmed.split(Regex("\\s+"), limit = 9)
        if (parts.size < 9) return null
        val name = parts[8]
        if (name == "." || name == "..") return null
        val isDir = parts[0].startsWith('d')
        val size = parts[4].toLongOrNull() ?: 0L
        val base = parentDir.trimEnd('/')
        val fullPath = if (base.isEmpty()) "/$name" else "$base/$name"
        return RemoteFileEntry(name = name, path = fullPath, isDir = isDir, sizeBytes = size)
    }
}
