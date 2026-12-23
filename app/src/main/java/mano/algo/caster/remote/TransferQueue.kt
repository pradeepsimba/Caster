package mano.algo.caster.remote

import kotlinx.coroutines.flow.update
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mano.algo.caster.server.FileDropManager
import java.io.ByteArrayInputStream
import java.util.UUID

/**
 * Background transfer queue for SFTP, FTP, WebDAV, and SMB uploads/downloads.
 */
object TransferQueue {
    enum class Status { QUEUED, RUNNING, DONE, FAILED }
    enum class Direction { DOWNLOAD, UPLOAD }

    data class Task(
        val id: String = UUID.randomUUID().toString(),
        val fileName: String,
        val protocol: RemoteProtocol,
        val direction: Direction,
        val status: Status = Status.QUEUED,
        val error: String = "",
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks.asStateFlow()

    fun clearCompleted() {
        _tasks.value = _tasks.value.filter { it.status == Status.QUEUED || it.status == Status.RUNNING }
    }

    fun enqueueDownload(context: Context, profile: ConnectionProfile, remotePath: String, fileName: String) {
        val app = context.applicationContext
        val task = Task(fileName = fileName, protocol = profile.protocol, direction = Direction.DOWNLOAD)
        _tasks.update { listOf(task) + it }
        scope.launch {
            update(task.id, Status.RUNNING)
            val res = runCatching {
                val bytes = when (profile.protocol) {
                    RemoteProtocol.WEBDAV -> WebDavClient.downloadBytes(profile, remotePath).getOrThrow()
                    RemoteProtocol.FTP -> FtpClient.downloadBytes(profile, remotePath).getOrThrow()
                    RemoteProtocol.SMB -> SmbClient.downloadBytes(profile, remotePath).getOrThrow()
                    else -> error("Use SFTP screen for SSH downloads")
                }
                FileDropManager.saveUpload(
                    context = app,
                    rawFileName = fileName,
                    mimeType = "application/octet-stream",
                    fromDevice = "${profile.protocol.name} (${profile.host})",
                    input = ByteArrayInputStream(bytes),
                    expectedBytes = bytes.size.toLong(),
                )
            }
            if (res.isSuccess) update(task.id, Status.DONE)
            else update(task.id, Status.FAILED, res.exceptionOrNull()?.message ?: "Download failed")
        }
    }

    fun enqueueUpload(context: Context, profile: ConnectionProfile, remoteDir: String, uri: Uri, fileName: String) {
        val app = context.applicationContext
        val task = Task(fileName = fileName, protocol = profile.protocol, direction = Direction.UPLOAD)
        _tasks.update { listOf(task) + it }
        scope.launch {
            update(task.id, Status.RUNNING)
            val targetPath = remoteDir.trimEnd('/') + "/" + fileName
            val res = runCatching {
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Cannot read selected file")
                when (profile.protocol) {
                    RemoteProtocol.WEBDAV -> WebDavClient.uploadBytes(profile, targetPath, bytes).getOrThrow()
                    RemoteProtocol.FTP -> FtpClient.uploadBytes(profile, targetPath, bytes).getOrThrow()
                    RemoteProtocol.SMB -> SmbClient.uploadBytes(profile, targetPath, bytes).getOrThrow()
                    else -> error("Unsupported upload protocol")
                }
            }
            if (res.isSuccess) update(task.id, Status.DONE)
            else update(task.id, Status.FAILED, res.exceptionOrNull()?.message ?: "Upload failed")
        }
    }

    /**
     * Copies a file directly from one remote server ([sourceProfile]) to another ([destProfile])
     * across supported file protocols (WebDAV, FTP, SMB).
     */
    fun enqueueRemoteCopy(
        sourceProfile: ConnectionProfile,
        sourcePath: String,
        destProfile: ConnectionProfile,
        destDir: String,
        fileName: String,
    ) {
        val task = Task(fileName = "$fileName → ${destProfile.host}", protocol = destProfile.protocol, direction = Direction.UPLOAD)
        _tasks.update { listOf(task) + it }
        scope.launch {
            update(task.id, Status.RUNNING)
            val targetPath = destDir.trimEnd('/') + "/" + fileName
            val res = runCatching {
                val bytes = when (sourceProfile.protocol) {
                    RemoteProtocol.WEBDAV -> WebDavClient.downloadBytes(sourceProfile, sourcePath).getOrThrow()
                    RemoteProtocol.FTP -> FtpClient.downloadBytes(sourceProfile, sourcePath).getOrThrow()
                    RemoteProtocol.SMB -> SmbClient.downloadBytes(sourceProfile, sourcePath).getOrThrow()
                    else -> error("Unsupported source protocol: ${sourceProfile.protocol}")
                }
                when (destProfile.protocol) {
                    RemoteProtocol.WEBDAV -> WebDavClient.uploadBytes(destProfile, targetPath, bytes).getOrThrow()
                    RemoteProtocol.FTP -> FtpClient.uploadBytes(destProfile, targetPath, bytes).getOrThrow()
                    RemoteProtocol.SMB -> SmbClient.uploadBytes(destProfile, targetPath, bytes).getOrThrow()
                    else -> error("Unsupported destination protocol: ${destProfile.protocol}")
                }
            }
            if (res.isSuccess) update(task.id, Status.DONE)
            else update(task.id, Status.FAILED, res.exceptionOrNull()?.message ?: "Remote copy failed")
        }
    }

    private fun update(id: String, status: Status, error: String = "") {
        _tasks.update { list ->
            list.map { if (it.id == id) it.copy(status = status, error = error) else it }
        }
    }
}
