package mano.algo.caster.remote

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * SMBv2/SMBv3 client powered by `smbj` for browsing Windows/NAS shares.
 * Root path `/` requires the share name as the first path segment (e.g. `/Public/...`,
 * or configured via `profile.rdpDomain` / `share` if needed).
 */
object SmbClient {
    private fun config() = SmbConfig.builder()
        .withTimeout(8, TimeUnit.SECONDS)
        .withSoTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun auth(profile: ConnectionProfile): AuthenticationContext {
        return if (profile.username.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(profile.username, profile.password.toCharArray(), profile.rdpDomain.ifBlank { null })
        }
    }

    internal fun splitShareAndPath(fullPath: String): Pair<String, String> {
        val clean = fullPath.trim().trimStart('/')
        if (clean.isEmpty()) return "" to ""
        val idx = clean.indexOf('/')
        return if (idx < 0) clean to "" else clean.substring(0, idx) to clean.substring(idx + 1).replace('/', '\\')
    }

    suspend fun list(profile: ConnectionProfile, path: String): Result<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (shareName, relPath) = splitShareAndPath(path)
            if (shareName.isEmpty()) {
                val hint = profile.rdpDomain.takeIf { it.isNotBlank() } ?: "Shared"
                return@runCatching listOf(
                    RemoteFileEntry(name = hint, path = "/$hint", isDir = true, sizeBytes = 0L),
                )
            }
            SMBClient(config()).use { client ->
                client.connect(profile.host, profile.port).use { conn ->
                    val session = conn.authenticate(auth(profile))
                    val share = session.connectShare(shareName) as DiskShare
                    share.use { disk ->
                        val items = disk.list(relPath)
                            .filter { it.fileName != "." && it.fileName != ".." }
                            .map { info ->
                                val isDir = (info.fileAttributes and 0x10L) != 0L
                                val childPath = buildString {
                                    append('/').append(shareName)
                                    if (relPath.isNotEmpty()) append('/').append(relPath.replace('\\', '/'))
                                    append('/').append(info.fileName)
                                }
                                RemoteFileEntry(
                                    name = info.fileName,
                                    path = childPath,
                                    isDir = isDir,
                                    sizeBytes = if (isDir) 0L else info.endOfFile,
                                )
                            }
                        items.sortedWith(compareByDescending<RemoteFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
                    }
                }
            }
        }
    }

    suspend fun downloadBytes(profile: ConnectionProfile, path: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val (shareName, relPath) = splitShareAndPath(path)
            require(shareName.isNotEmpty() && relPath.isNotEmpty()) { "Invalid SMB file path" }
            SMBClient(config()).use { client ->
                client.connect(profile.host, profile.port).use { conn ->
                    val session = conn.authenticate(auth(profile))
                    (session.connectShare(shareName) as DiskShare).use { disk ->
                        disk.openFile(
                            relPath,
                            EnumSet.of(AccessMask.GENERIC_READ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null,
                        ).use { file ->
                            val out = ByteArrayOutputStream()
                            file.inputStream.use { it.copyTo(out) }
                            out.toByteArray()
                        }
                    }
                }
            }
        }
    }

    suspend fun downloadText(profile: ConnectionProfile, path: String): Result<String> =
        downloadBytes(profile, path).map { String(it, Charsets.UTF_8) }

    suspend fun uploadBytes(profile: ConnectionProfile, path: String, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (shareName, relPath) = splitShareAndPath(path)
            require(shareName.isNotEmpty() && relPath.isNotEmpty()) { "Invalid SMB file path" }
            SMBClient(config()).use { client ->
                client.connect(profile.host, profile.port).use { conn ->
                    val session = conn.authenticate(auth(profile))
                    (session.connectShare(shareName) as DiskShare).use { disk ->
                        disk.openFile(
                            relPath,
                            EnumSet.of(AccessMask.GENERIC_WRITE),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OVERWRITE_IF,
                            null,
                        ).use { file ->
                            file.outputStream.use { it.write(bytes) }
                        }
                    }
                }
            }
        }
    }

    suspend fun uploadText(profile: ConnectionProfile, path: String, text: String): Result<Unit> =
        uploadBytes(profile, path, text.toByteArray(Charsets.UTF_8))
}
