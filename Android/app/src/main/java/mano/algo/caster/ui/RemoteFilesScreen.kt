package mano.algo.caster.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import mano.algo.caster.cast.CastController
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.FtpClient
import mano.algo.caster.remote.RemoteFileEntry
import mano.algo.caster.remote.RemoteProtocol
import mano.algo.caster.remote.SftpEntry
import mano.algo.caster.remote.SmbClient
import mano.algo.caster.remote.TransferQueue
import mano.algo.caster.remote.WebDavClient
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ServerState
import mano.algo.caster.ui.theme.LiveGreen
import java.net.URLEncoder

/**
 * Google Files-style remote file browser for WebDAV, FTP, and SMB connections,
 * matching the SSH SFTP browser layout with grid/list toggle, color-coded file badges,
 * transfer queue, and inline text editor.
 */
@Composable
fun RemoteFilesScreen(
    profile: ConnectionProfile,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var currentPath by remember { mutableStateOf("/") }
    var pathHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var entries by remember { mutableStateOf<List<RemoteFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var connected by remember(profile.id) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var editingEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var viewingEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    var copyEntry by remember { mutableStateOf<RemoteFileEntry?>(null) }
    val allProfiles by ConnectionStore.profiles.collectAsStateWithLifecycle()
    val copyTargets = allProfiles.filter { dest ->
        dest.id != profile.id && dest.protocol in setOf(RemoteProtocol.WEBDAV, RemoteProtocol.FTP, RemoteProtocol.SMB)
    }
    val transferTasks by TransferQueue.tasks.collectAsStateWithLifecycle()

    val uploadPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val name = resolveDisplayName(context, uri)
            TransferQueue.enqueueUpload(context, profile, currentPath, uri, name)
            Toast.makeText(context, "Queued upload: $name", Toast.LENGTH_SHORT).show()
        }
    }

    fun loadDir(path: String) {
        scope.launch {
            loading = true
            error = null
            val res = when (profile.protocol) {
                RemoteProtocol.WEBDAV -> WebDavClient.list(profile, path)
                RemoteProtocol.FTP -> FtpClient.list(profile, path)
                RemoteProtocol.SMB -> SmbClient.list(profile, path)
                else -> Result.failure(IllegalArgumentException("Unsupported"))
            }
            res.onSuccess {
                entries = it
                currentPath = path
                connected = true
            }.onFailure {
                error = it.message ?: it.javaClass.simpleName
            }
            loading = false
        }
    }

    fun navigateTo(targetPath: String) {
        if (currentPath.isNotBlank() && currentPath != targetPath) {
            pathHistory = pathHistory + currentPath
        }
        loadDir(targetPath)
    }

    fun openTextEditor(entry: RemoteFileEntry) {
        viewingEntry = null
        editingEntry = entry
    }

    fun openViewer(entry: RemoteFileEntry) {
        editingEntry = null
        viewingEntry = entry
    }

    /** Text files go straight to the editor; pictures and other files get the preview. */
    fun openFile(entry: RemoteFileEntry) {
        if (isLikelyTextFile(entry.name)) openTextEditor(entry) else openViewer(entry)
    }

    fun castWebDavMedia(entry: RemoteFileEntry) {
        val running = MediaServerService.state.value as? ServerState.Running
        if (running == null) {
            Toast.makeText(context, "Start sharing in Share tab first to relay to Cast", Toast.LENGTH_LONG).show()
        } else {
            val target = WebDavClient.baseUrl(profile) + if (entry.path.startsWith("/")) entry.path else "/${entry.path}"
            val auth = WebDavClient.authHeader(profile).orEmpty()
            val token = PairingManager.issueLocal(PairingManager.CHROMECAST_LABEL)
            val relayUrl = "${running.baseUrl}/api/relay?t=${URLEncoder.encode(token, "UTF-8")}&url=${URLEncoder.encode(target, "UTF-8")}&auth=${URLEncoder.encode(auth, "UTF-8")}"
            CastController.init(context)
            CastController.castExternalUrl(relayUrl, entry.name)
            Toast.makeText(context, "Relaying ${entry.name} to Cast", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(profile.id) {
        pathHistory = emptyList()
        loadDir("/")
    }

    BackHandler {
        if (pathHistory.isNotEmpty()) {
            val prev = pathHistory.last()
            pathHistory = pathHistory.dropLast(1)
            loadDir(prev)
        } else if (currentPath != "/" && currentPath.isNotBlank()) {
            val parent = currentPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
            loadDir(parent)
        } else {
            onClose()
        }
    }

    editingEntry?.let { entry ->
        SftpEditorScreen(
            entry = SftpEntry(
                name = entry.name,
                path = entry.path,
                isDir = entry.isDir,
                sizeBytes = entry.sizeBytes,
                modifiedMs = 0L,
                permissions = "",
            ),
            onClose = {
                editingEntry = null
                loadDir(currentPath)
            },
            modifier = modifier,
            readText = {
                // The same limits as SFTP: saving a huge or binary file from a text box would damage it.
                if (entry.sizeBytes > MAX_EDIT_BYTES) {
                    Result.failure(IllegalStateException("File too large to edit (${entry.sizeBytes / 1024} KB). Download it instead."))
                } else {
                    when (profile.protocol) {
                        RemoteProtocol.WEBDAV -> WebDavClient.downloadText(profile, entry.path)
                        RemoteProtocol.FTP -> FtpClient.downloadText(profile, entry.path)
                        RemoteProtocol.SMB -> SmbClient.downloadText(profile, entry.path)
                        else -> Result.failure(IllegalStateException("Unsupported"))
                    }.mapCatching { text ->
                        if (text.take(4096).contains('\u0000')) error("Binary file cannot be edited as text.")
                        text
                    }
                }
            },
            writeText = { text ->
                when (profile.protocol) {
                    RemoteProtocol.WEBDAV -> WebDavClient.uploadText(profile, entry.path, text)
                    RemoteProtocol.FTP -> FtpClient.uploadText(profile, entry.path, text)
                    RemoteProtocol.SMB -> SmbClient.uploadText(profile, entry.path, text)
                    else -> Result.failure(IllegalStateException("Unsupported"))
                }
            },
        )
        return
    }

    copyEntry?.let { source ->
        AlertDialog(
            onDismissRequest = { copyEntry = null },
            title = { Text("Copy to another server", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    copyTargets.forEach { dest ->
                        TextButton(
                            onClick = {
                                copyEntry = null
                                TransferQueue.enqueueRemoteCopy(
                                    sourceProfile = profile,
                                    sourcePath = source.path,
                                    destProfile = dest,
                                    destDir = "/",
                                    fileName = source.name,
                                )
                                Toast.makeText(context, "Copying to ${dest.displayTitle()}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${dest.displayTitle()} (${dest.protocol.name})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { copyEntry = null }) { Text("Cancel") }
            },
        )
    }

    viewingEntry?.let { entry ->
        RemoteFileViewerScreen(
            profile = profile,
            entry = entry,
            onClose = { viewingEntry = null },
            onDownload = {
                TransferQueue.enqueueDownload(context, profile, entry.path, entry.name)
                Toast.makeText(context, "Queued download: ${entry.name}", Toast.LENGTH_SHORT).show()
            },
            onCopy = if (copyTargets.isNotEmpty()) {
                { copyEntry = entry }
            } else null,
            onCast = if (profile.protocol == RemoteProtocol.WEBDAV && isMediaFile(entry.name)) {
                { castWebDavMedia(entry) }
            } else null,
            modifier = modifier,
        )
        return
    }

    // No file header or path bar until the server has answered once.
    if (!connected) {
        RemoteConnectScreen(
            profile = profile,
            error = error.takeUnless { loading },
            onRetry = { loadDir(currentPath) },
            onClose = onClose,
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.surfaceContainerLow)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Disconnect")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(LiveGreen),
                    )
                    Text(
                        text = "${profile.protocol.label} · ${profile.host}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TextButton(onClick = { showQueue = true }) {
                val activeCount = transferTasks.count {
                    it.status == TransferQueue.Status.RUNNING || it.status == TransferQueue.Status.QUEUED
                }
                Text(
                    if (activeCount > 0) "Queue ($activeCount)" else "Queue",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { loadDir(currentPath) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
            }
        }
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Google Files-style path & actions bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = scheme.surfaceContainerLow,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        enabled = currentPath != "/" && currentPath.isNotBlank(),
                        onClick = {
                            val parent = currentPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
                            navigateTo(parent)
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Up",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = currentPath,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { isGridView = !isGridView },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (isGridView) ListViewIcon else GridViewIcon,
                            contentDescription = if (isGridView) "List view" else "Grid view",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    FilledTonalButton(
                        onClick = { uploadPicker.launch("*/*") },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Icon(UploadIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (error != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = scheme.errorContainer.copy(alpha = 0.5f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = error ?: "",
                            color = scheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { loadDir(currentPath) }) { Text("Retry") }
                    }
                }
            }

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                }
                entries.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        title = "Empty folder",
                        message = "Upload files or navigate to another directory.",
                    )
                }
                isGridView -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(entries.size, key = { entries[it].path }) { idx ->
                        val entry = entries[idx]
                        val openPrimary: () -> Unit = {
                            when {
                                entry.isDir -> navigateTo(entry.path)
                                else -> openFile(entry)
                            }
                        }
                        RemoteFileGridCard(
                            entry = entry,
                            canCast = !entry.isDir && profile.protocol == RemoteProtocol.WEBDAV && isMediaFile(entry.name),
                            onOpen = openPrimary,
                            onView = { openViewer(entry) },
                            onEdit = { openTextEditor(entry) },
                            onCopy = if (copyTargets.isNotEmpty()) {
                                { copyEntry = entry }
                            } else null,
                            onDownload = {
                                TransferQueue.enqueueDownload(context, profile, entry.path, entry.name)
                                Toast.makeText(context, "Queued download: ${entry.name}", Toast.LENGTH_SHORT).show()
                            },
                            onCast = { castWebDavMedia(entry) },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(entries, key = { it.path }) { entry ->
                        val openPrimary: () -> Unit = {
                            when {
                                entry.isDir -> navigateTo(entry.path)
                                else -> openFile(entry)
                            }
                        }
                        RemoteFileListRow(
                            entry = entry,
                            canCast = !entry.isDir && profile.protocol == RemoteProtocol.WEBDAV && isMediaFile(entry.name),
                            onOpen = openPrimary,
                            onView = { openViewer(entry) },
                            onEdit = { openTextEditor(entry) },
                            onCopy = if (copyTargets.isNotEmpty()) {
                                { copyEntry = entry }
                            } else null,
                            onDownload = {
                                TransferQueue.enqueueDownload(context, profile, entry.path, entry.name)
                                Toast.makeText(context, "Queued download: ${entry.name}", Toast.LENGTH_SHORT).show()
                            },
                            onCast = { castWebDavMedia(entry) },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (target.isDir) "Delete folder?" else "Delete file?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("Delete \"${target.name}\" from the remote server?") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            val res = when (profile.protocol) {
                                RemoteProtocol.WEBDAV -> WebDavClient.delete(profile, target.path)
                                RemoteProtocol.FTP -> FtpClient.delete(profile, target.path, target.isDir)
                                RemoteProtocol.SMB -> SmbClient.delete(profile, target.path, target.isDir)
                                else -> Result.failure(IllegalStateException("Unsupported"))
                            }
                            res.onSuccess {
                                Toast.makeText(context, "Deleted ${target.name}", Toast.LENGTH_SHORT).show()
                                loadDir(currentPath)
                            }.onFailure { err ->
                                Toast.makeText(context, "Delete failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }

    if (showQueue) {
        AlertDialog(
            onDismissRequest = { showQueue = false },
            title = { Text("Transfer Queue") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (transferTasks.isEmpty()) {
                        Text("No transfers yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        transferTasks.take(10).forEach { task ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = scheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        "${task.direction.name}: ${task.fileName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (task.error.isNotBlank()) "${task.status.name} · ${task.error}" else "${task.protocol.name} · ${task.status.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (task.status == TransferQueue.Status.FAILED) scheme.error else scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (transferTasks.isNotEmpty()) {
                        TextButton(onClick = { TransferQueue.clearCompleted() }) { Text("Clear") }
                    }
                    TextButton(onClick = { showQueue = false }) { Text("Close") }
                }
            },
        )
    }
}

private const val MAX_EDIT_BYTES = 512 * 1024

/** Decodes a picture small enough to draw: a full-size camera photo would not fit in memory. */
private fun decodeScaled(bytes: ByteArray, maxSide: Int = 2048): android.graphics.Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > maxSide) sample *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private fun isMediaFile(name: String): Boolean {
    val n = name.lowercase()
    return n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".mp3") || n.endsWith(".m4a")
}

private fun isImageFile(name: String): Boolean {
    val n = name.lowercase()
    return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") ||
        n.endsWith(".gif") || n.endsWith(".webp") || n.endsWith(".bmp")
}

@Composable
private fun RemoteFileViewerScreen(
    profile: ConnectionProfile,
    entry: RemoteFileEntry,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onCopy: (() -> Unit)?,
    onCast: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isImg = remember(entry.name) { isImageFile(entry.name) }

    var loading by remember(entry.path) { mutableStateOf(isImg) }
    var error by remember(entry.path) { mutableStateOf<String?>(null) }
    var imageBitmap by remember(entry.path) { mutableStateOf<ImageBitmap?>(null) }

    BackHandler(onBack = onClose)

    LaunchedEffect(entry.path) {
        if (!isImg) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val res = when (profile.protocol) {
            RemoteProtocol.WEBDAV -> WebDavClient.downloadBytes(profile, entry.path)
            RemoteProtocol.FTP -> FtpClient.downloadBytes(profile, entry.path)
            RemoteProtocol.SMB -> SmbClient.downloadBytes(profile, entry.path)
            else -> Result.failure(IllegalStateException("Unsupported"))
        }
        res.onSuccess { bytes ->
            val bmp = withContext(Dispatchers.Default) { decodeScaled(bytes) }?.asImageBitmap()
            if (bmp != null) imageBitmap = bmp else error = "Could not decode image"
        }.onFailure { err ->
            error = err.message ?: "Failed to load image"
        }
        loading = false
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close viewer")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatBytes(entry.sizeBytes)} · ${entry.path}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (onCast != null) {
                        IconButton(onClick = onCast) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Cast", tint = scheme.primary)
                        }
                    }
                    if (onCopy != null) {
                        TextButton(onClick = onCopy) { Text("Copy to") }
                    }
                    TextButton(onClick = onDownload) { Text("Save") }
                }
                HorizontalDivider()
            }
        },
    ) { pad ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .background(if (isImg) Color.Black else scheme.background),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator()
                error != null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(error!!, color = scheme.error)
                    Button(onClick = onDownload) { Text("Download instead", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                imageBitmap != null -> Image(
                    bitmap = imageBitmap!!,
                    contentDescription = entry.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
                else -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatBytes(entry.sizeBytes)} · Binary file",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (onCast != null) {
                            FilledTonalButton(onClick = onCast) { Text("Cast to TV") }
                        }
                        Button(onClick = onDownload) { Text("Download to phone", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteFileGridCard(
    entry: RemoteFileEntry,
    canCast: Boolean,
    onOpen: () -> Unit,
    onView: () -> Unit,
    onEdit: () -> Unit,
    onCopy: (() -> Unit)?,
    onDownload: () -> Unit,
    onCast: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val ext = remember(entry.name) { entry.name.substringAfterLast('.', "").uppercase().take(4) }
    val badgeTint = remember(entry.isDir, ext) { sftpBadgeColor(entry.isDir, ext, scheme.primary) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                RemoteFileEntryMenu(
                    entry = entry,
                    canCast = canCast,
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    onOpen = onOpen,
                    onView = onView,
                    onEdit = onEdit,
                    onCopy = onCopy,
                    onDownload = onDownload,
                    onCast = onCast,
                    onDelete = onDelete,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = badgeTint.copy(alpha = 0.14f),
                    modifier = Modifier.size(50.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (entry.isDir) {
                            Icon(
                                imageVector = FolderIcon,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(26.dp),
                            )
                        } else if (ext.isNotEmpty() && !entry.name.startsWith('.')) {
                            Text(
                                text = ext,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeTint,
                                maxLines = 1,
                            )
                        } else {
                            Icon(
                                imageVector = FileIcon,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (entry.isDir) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = if (entry.isDir) "Folder" else formatBytes(entry.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RemoteFileListRow(
    entry: RemoteFileEntry,
    canCast: Boolean,
    onOpen: () -> Unit,
    onView: () -> Unit,
    onEdit: () -> Unit,
    onCopy: (() -> Unit)?,
    onDownload: () -> Unit,
    onCast: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (entry.isDir) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerHigh,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (entry.isDir) FolderIcon else FileIcon,
                        contentDescription = null,
                        tint = if (entry.isDir) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (entry.isDir) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (entry.isDir) "Folder" else formatBytes(entry.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (canCast) {
                IconButton(onClick = onCast, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Cast", tint = scheme.primary, modifier = Modifier.size(20.dp))
                }
            }

            if (entry.isDir) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                RemoteFileEntryMenu(
                    entry = entry,
                    canCast = canCast,
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    onOpen = onOpen,
                    onView = onView,
                    onEdit = onEdit,
                    onCopy = onCopy,
                    onDownload = onDownload,
                    onCast = onCast,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun RemoteFileEntryMenu(
    entry: RemoteFileEntry,
    canCast: Boolean,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onView: () -> Unit,
    onEdit: () -> Unit,
    onCopy: (() -> Unit)?,
    onDownload: () -> Unit,
    onCast: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (entry.isDir) {
            DropdownMenuItem(
                text = { Text("Open") },
                onClick = { onDismiss(); onOpen() },
            )
        } else {
            if (!isLikelyTextFile(entry.name)) {
                DropdownMenuItem(
                    text = { Text("View") },
                    onClick = { onDismiss(); onView() },
                )
            }
            DropdownMenuItem(
                text = { Text("Edit") },
                onClick = { onDismiss(); onEdit() },
            )
            DropdownMenuItem(
                text = { Text("Download") },
                onClick = { onDismiss(); onDownload() },
            )
            if (onCopy != null) {
                DropdownMenuItem(
                    text = { Text("Copy to…") },
                    onClick = { onDismiss(); onCopy() },
                )
            }
            if (canCast) {
                DropdownMenuItem(
                    text = { Text("Cast to TV") },
                    onClick = { onDismiss(); onCast() },
                )
            }
        }
        DropdownMenuItem(
            text = { Text("Delete", color = scheme.error) },
            onClick = { onDismiss(); onDelete() },
        )
    }
}

/** Shown while the first connection is being made, and when it fails. */
@Composable
private fun RemoteConnectScreen(
    profile: ConnectionProfile,
    error: String?,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error == null) {
                CircularProgressIndicator(strokeWidth = 3.dp)
                Text("Connecting…", style = MaterialTheme.typography.titleMedium)
            } else {
                Text("Couldn't connect", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = "${profile.displayTitle()}\n${profile.protocol.label} · ${profile.host}:${profile.port}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (error != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
            }
            TextButton(onClick = onClose) { Text(if (error == null) "Cancel" else "Back") }
        }
    }
}
