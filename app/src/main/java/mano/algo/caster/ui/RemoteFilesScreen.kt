package mano.algo.caster.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import mano.algo.caster.cast.CastController
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.FtpClient
import mano.algo.caster.remote.RemoteFileEntry
import mano.algo.caster.remote.RemoteProtocol
import mano.algo.caster.remote.WebDavClient
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ServerState
import mano.algo.caster.ui.theme.FtpAmber
import mano.algo.caster.ui.theme.WebDavCyan
import java.net.URLEncoder

/**
 * Unified remote file browser & text editor for WebDAV and FTP connections,
 * with 1-tap media relay casting to Chromecast via [LocalMediaServer].
 */
@Composable
fun RemoteFilesScreen(
    profile: ConnectionProfile,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentPath by remember { mutableStateOf("/") }
    var entries by remember { mutableStateOf<List<RemoteFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    var editingPath by remember { mutableStateOf<String?>(null) }
    var editingText by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    fun loadDir(path: String) {
        scope.launch {
            loading = true
            error = null
            val res = when (profile.protocol) {
                RemoteProtocol.WEBDAV -> WebDavClient.list(profile, path)
                RemoteProtocol.FTP -> FtpClient.list(profile, path)
                else -> Result.failure(IllegalArgumentException("Unsupported"))
            }
            res.onSuccess {
                entries = it
                currentPath = path
            }.onFailure {
                error = it.message ?: it.javaClass.simpleName
            }
            loading = false
        }
    }

    LaunchedEffect(profile.id) { loadDir("/") }

    if (editingPath != null) {
        BackHandler { editingPath = null }
        Scaffold(
            modifier = modifier,
            topBar = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { editingPath = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        editingPath!!.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = !saving,
                        onClick = {
                            scope.launch {
                                saving = true
                                val res = when (profile.protocol) {
                                    RemoteProtocol.WEBDAV -> WebDavClient.uploadText(profile, editingPath!!, editingText)
                                    RemoteProtocol.FTP -> FtpClient.uploadText(profile, editingPath!!, editingText)
                                    else -> Result.failure(IllegalStateException())
                                }
                                saving = false
                                res.onSuccess {
                                    Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                                    editingPath = null
                                }.onFailure {
                                    Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                    ) { Text(if (saving) "Saving…" else "Save") }
                }
            },
        ) { pad ->
            OutlinedTextField(
                value = editingText,
                onValueChange = { editingText = it },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxSize().padding(pad).padding(12.dp),
            )
        }
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        if (currentPath == "/" || currentPath.isBlank()) onClose()
                        else {
                            val parent = currentPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
                            loadDir(parent)
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.displayTitle(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${profile.protocol.label} · $currentPath", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { loadDir(currentPath) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                }
                HorizontalDivider()
            }
        },
    ) { pad ->
        Box(modifier = Modifier.fillMaxSize().padding(pad)) {
            when {
                loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                error != null -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { loadDir(currentPath) }) { Text("Retry") }
                }
                entries.isEmpty() -> Text("Empty directory", modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(entries, key = { it.path }) { entry ->
                        val isMedia = !entry.isDir && entry.name.lowercase().let { n ->
                            n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".mp3") || n.endsWith(".m4a")
                        }
                        val accent = if (profile.protocol == RemoteProtocol.WEBDAV) WebDavCyan else FtpAmber
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (entry.isDir) {
                                    loadDir(entry.path)
                                } else {
                                    scope.launch {
                                        val res = when (profile.protocol) {
                                            RemoteProtocol.WEBDAV -> WebDavClient.downloadText(profile, entry.path)
                                            RemoteProtocol.FTP -> FtpClient.downloadText(profile, entry.path)
                                            else -> Result.failure(IllegalStateException())
                                        }
                                        res.onSuccess {
                                            editingPath = entry.path
                                            editingText = it
                                        }.onFailure {
                                            Toast.makeText(context, it.message ?: "Open failed", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accent.copy(alpha = 0.16f),
                                    contentColor = accent,
                                ) {
                                    Text(
                                        if (entry.isDir) "DIR" else entry.name.substringAfterLast('.', "FILE").uppercase().take(4),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!entry.isDir) {
                                        Text(formatBytes(entry.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (isMedia && profile.protocol == RemoteProtocol.WEBDAV) {
                                    IconButton(onClick = {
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
                                    }) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Cast", tint = accent)
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}
