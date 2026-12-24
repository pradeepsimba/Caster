package mano.algo.caster.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.cast.CastController
import mano.algo.caster.cast.DlnaRendererClient
import mano.algo.caster.cast.MultiCastSync
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.LanHost
import mano.algo.caster.remote.LanScanner
import mano.algo.caster.remote.ProbeResult
import mano.algo.caster.remote.RemoteProtocol
import mano.algo.caster.remote.TransferQueue
import mano.algo.caster.server.AutomationScene
import mano.algo.caster.server.AutomationStore
import mano.algo.caster.server.ClipboardSync
import mano.algo.caster.server.FileDropManager
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ServerState
import mano.algo.caster.server.WatchLog
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.tv.WakeOnLan
import java.net.URLEncoder

/**
 * SSH-styled Tools & Diagnostics hub:
 * - Stream Relay (Chromecast & TV Remote)
 * - Automation Scenes & Wake-on-LAN Quick Actions
 * - Network Diagnostics (LAN Speed Test, LAN Scanner & Port Probe)
 * - Clipboard Sync, File Drop Inbox, QR Reader & Quick QR Generator
 * - Watch History (view & clear on-device playback log)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onSavedToConnect: () -> Unit,
    autoOpenQrScanner: Boolean = false,
    onAutoOpenQrScannerHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toolsVm = remember(context) {
        val owner = context as? androidx.lifecycle.ViewModelStoreOwner
        if (owner != null) {
            androidx.lifecycle.ViewModelProvider.create(owner)[mano.algo.caster.ui.viewmodel.ToolsViewModel::class.java]
        } else {
            mano.algo.caster.ui.viewmodel.ToolsViewModel()
        }
    }
    val toolsUi by toolsVm.ui.collectAsStateWithLifecycle()
    val serverState by MediaServerService.state.collectAsStateWithLifecycle()
    val scanning by LanScanner.scanning.collectAsStateWithLifecycle()
    val progress by LanScanner.progress.collectAsStateWithLifecycle()
    val hosts by LanScanner.hosts.collectAsStateWithLifecycle()
    val latestClip by ClipboardSync.latest.collectAsStateWithLifecycle()
    val clipHistory by ClipboardSync.history.collectAsStateWithLifecycle()
    val recentUploads by FileDropManager.recent.collectAsStateWithLifecycle()
    val transferTasks by TransferQueue.tasks.collectAsStateWithLifecycle()
    val scenes by AutomationStore.scenes.collectAsStateWithLifecycle()
    val watchHistory by WatchLog.entries.collectAsStateWithLifecycle()
    val watchHistoryEnabled by WatchLog.enabled.collectAsStateWithLifecycle()

    LaunchedEffect(context) { AutomationStore.ensureLoaded(context) }

    // Media state
    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }

    // Automation state
    var showAddScene by remember { mutableStateOf(false) }
    var sceneName by remember { mutableStateOf("") }
    var sceneWolMac by remember { mutableStateOf("") }
    var sceneTvIp by remember { mutableStateOf("") }
    var sceneWebhook by remember { mutableStateOf("") }

    // Network diagnostics state (lifecycle-scoped in ToolsViewModel)
    val speedResult = toolsUi.statusMessage
    val speedTesting = toolsUi.busy && toolsUi.selectedTool == "speed_test"

    // LAN scanner state
    var hostFilter by remember { mutableStateOf("All") }
    var hostQuery by remember { mutableStateOf("") }
    val inspectedHostIp = toolsUi.selectedTool?.takeIf { it.startsWith("host:") }?.removePrefix("host:")
    var showProbeBox by remember { mutableStateOf(false) }
    var probeHostInput by remember { mutableStateOf("") }
    var probePortInput by remember { mutableStateOf("80") }
    var probeResult by remember { mutableStateOf<ProbeResult?>(null) }
    val probing = toolsUi.busy && toolsUi.selectedTool == "port_probe"

    // Quick QR state
    var qrInput by remember { mutableStateOf("") }
    val toolsPrefs = remember(context) {
        context.getSharedPreferences(ToolsHelpers.PREFS_NAME, Context.MODE_PRIVATE)
    }
    var showQrScanner by remember { mutableStateOf(false) }
    var autoOpenQrLinks by remember {
        mutableStateOf(toolsPrefs.getBoolean(ToolsHelpers.KEY_AUTO_OPEN_QR_LINKS, true))
    }
    val lastQrResult = remember(toolsUi.lastQrData) {
        toolsUi.lastQrData?.let { ToolsHelpers.parseQrData(it) }
    }
    LaunchedEffect(autoOpenQrScanner) {
        if (autoOpenQrScanner) {
            showQrScanner = true
            onAutoOpenQrScannerHandled()
        }
    }

    val filteredHosts = remember(hosts, hostFilter, hostQuery) {
        hosts.filter { h ->
            val matchesFilter = when (hostFilter) {
                "Web" -> h.isWebHost()
                "Remote" -> h.openPorts.any { LanScanner.protocolForPort(it) != null }
                "TV/Media" -> h.openPorts.any { it in setOf(554, 5555, 8001, 8008) }
                "Files" -> h.openPorts.any { it in setOf(21, 445, 548, 873, 5000, 5001) }
                else -> true
            }
            val q = hostQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                h.ip.lowercase().contains(q) ||
                h.hostname.lowercase().contains(q) ||
                h.openPorts.any { it.toString().contains(q) || LanScanner.portLabel(it).lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }
    val inspectedHost = inspectedHostIp?.let { ip -> hosts.firstOrNull { it.ip == ip } }
    val wolHosts = remember(hosts) { hosts.filter { !it.mac.isNullOrBlank() } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SshStyle.Bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header Banner (Matches SSH / Remote Connect Hero Header)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(HeroBrush)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Tools & Diagnostics",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Stream relay, LAN scanner, automation & sync utilities.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF07111A).copy(alpha = 0.34f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HeroStatCell(
                                value = "${hosts.size}",
                                label = if (scanning) "LAN · SCANNING" else "LAN HOSTS",
                                dotColor = if (scanning || hosts.isNotEmpty()) SshStyle.Green else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.weight(1f),
                            )
                            VerticalDivider(
                                color = Color.White.copy(alpha = 0.18f),
                                thickness = 1.dp,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                            )
                            HeroStatCell(
                                value = "${scenes.size}",
                                label = "SCENES",
                                dotColor = if (scenes.isNotEmpty()) SshStyle.Amber else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 1. MEDIA: Stream Relay
        item {
            SshStyledCard(
                badge = "MEDIA",
                badgeColor = SshStyle.Accent,
                title = "Stream Relay & IPTV",
                subtitle = "Cast URLs to Chromecast or TV Remote",
            ) {
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("Stream URL (https://…)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = SshStyle.fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = streamTitle,
                    onValueChange = { streamTitle = it },
                    label = { Text("Title (optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = SshStyle.fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = streamUrl.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SshStyle.Accent, contentColor = SshStyle.OnAccent),
                        modifier = Modifier.weight(1f).height(44.dp),
                        onClick = {
                            val clean = streamUrl.trim()
                            val running = serverState as? ServerState.Running
                            CastController.init(context)
                            val target = if (running != null) {
                                val token = PairingManager.issueLocal(PairingManager.CHROMECAST_LABEL)
                                "${running.baseUrl}/api/relay?t=${URLEncoder.encode(token, "UTF-8")}&url=${URLEncoder.encode(clean, "UTF-8")}"
                            } else clean
                            if (CastController.castExternalUrl(target, streamTitle.ifBlank { "Stream" })) {
                                Toast.makeText(context, "Casting stream…", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Connect a Chromecast first", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Chromecast", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        enabled = streamUrl.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                        modifier = Modifier.weight(1f).height(44.dp),
                        onClick = {
                            TvRemote.openUrl(streamUrl.trim())
                            Toast.makeText(context, "Sent URL to TV", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("Send to TV", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                val dlnaRenderers by DlnaRendererClient.renderers.collectAsStateWithLifecycle()
                val dlnaScanning by DlnaRendererClient.scanning.collectAsStateWithLifecycle()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                        onClick = { DlnaRendererClient.discover(context) },
                    ) {
                        Text(if (dlnaScanning) "Scanning DLNA…" else "Scan DLNA TVs", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (dlnaRenderers.isNotEmpty()) {
                        Text(
                            "${dlnaRenderers.size} found",
                            style = MaterialTheme.typography.bodySmall,
                            color = SshStyle.TextMuted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (dlnaRenderers.isNotEmpty()) {
                    val syncState by MultiCastSync.state.collectAsStateWithLifecycle()
                    var syncedIds by remember { mutableStateOf(setOf<String>()) }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        dlnaRenderers.forEach { renderer ->
                            val isSynced = renderer.id in syncedIds
                            AssistChip(
                                onClick = {
                                    val url = streamUrl.trim()
                                    if (url.isBlank()) {
                                        Toast.makeText(context, "Enter a Stream URL first", Toast.LENGTH_SHORT).show()
                                    } else {
                                        DlnaRendererClient.castUrl(renderer, url, streamTitle.ifBlank { "Caster Stream" }) { _, msg ->
                                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                label = { Text("Push to ${renderer.name}", color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = SshStyle.CardBg),
                                border = BorderStroke(1.dp, SshStyle.CardBorder),
                            )
                            AssistChip(
                                onClick = {
                                    syncedIds = if (isSynced) syncedIds - renderer.id else syncedIds + renderer.id
                                    val followers = dlnaRenderers.filter { it.id in syncedIds }
                                    MultiCastSync.setDlnaFollowers(followers)
                                    val msg = if (isSynced) "Stopped syncing ${renderer.name}" else "Syncing ${renderer.name} with Cast"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                label = {
                                    Text(
                                        if (isSynced) "Syncing (${syncState.targetCount})" else "Sync",
                                        color = if (isSynced) SshStyle.Green else SshStyle.TextMuted,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (isSynced) SshStyle.Green.copy(alpha = 0.14f) else SshStyle.CardBg,
                                ),
                                border = BorderStroke(1.dp, if (isSynced) SshStyle.Green.copy(alpha = 0.55f) else SshStyle.CardBorder),
                            )
                        }
                    }
                }
            }
        }

        // 2. AUTOMATION & WAKE-ON-LAN
        item {
            SshStyledCard(
                badge = "AUTOMATION",
                badgeColor = SshStyle.Violet,
                title = "Scenes & Wake-on-LAN",
                subtitle = "1-tap Movie Night routines, webhooks & quick WoL",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    scenes.forEach { scene ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SshStyle.ChipBg,
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val summary = AutomationStore.run(context, scene)
                                            Toast.makeText(context, summary, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SshStyle.Violet.copy(alpha = 0.18f),
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Run scene", tint = SshStyle.Violet, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scene.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val details = buildList {
                                        if (scene.startMediaServer) add("Media Server")
                                        if (scene.wolMac.isNotBlank()) add("WoL ${scene.wolMac}")
                                        if (scene.tvIp.isNotBlank()) add("TV ${scene.tvIp}")
                                        if (scene.webhookUrl.isNotBlank()) add("Webhook")
                                    }.joinToString(" · ").ifEmpty { "Tap to run" }
                                    Text(details, style = MaterialTheme.typography.bodySmall, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { AutomationStore.remove(context, scene.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Delete scene", tint = SshStyle.TextMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (wolHosts.isNotEmpty()) {
                        Text("Quick Wake-on-LAN", style = MaterialTheme.typography.labelMedium, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            wolHosts.forEach { h ->
                                AssistChip(
                                    onClick = {
                                        scope.launch {
                                            val ok = runCatching { withContext(Dispatchers.IO) { WakeOnLan.send(h.mac!!, h.ip) } }.isSuccess
                                            Toast.makeText(context, if (ok) "WoL sent to ${h.hostname}" else "WoL failed", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    label = { Text("Wake ${h.hostname}", color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = SshStyle.ChipBg),
                                    border = BorderStroke(1.dp, SshStyle.CardBorder),
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddScene = !showAddScene },
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.Violet),
                    ) { Text(if (showAddScene) "Cancel" else "+ New Scene", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    AnimatedVisibility(visible = showAddScene) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = sceneName, onValueChange = { sceneName = it }, label = { Text("Scene name (e.g. Movie Night)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sceneWolMac, onValueChange = { sceneWolMac = it }, label = { Text("PC MAC for Wake-on-LAN (optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sceneTvIp, onValueChange = { sceneTvIp = it }, label = { Text("TV IP address (optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sceneWebhook, onValueChange = { sceneWebhook = it }, label = { Text("Webhook URL (optional, e.g. Home Assistant)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), modifier = Modifier.fillMaxWidth())
                            Button(
                                enabled = sceneName.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = SshStyle.Violet, contentColor = SshStyle.OnAccent),
                                onClick = {
                                    AutomationStore.add(
                                        context,
                                        AutomationScene(
                                            name = sceneName.trim(),
                                            wolMac = sceneWolMac.trim(),
                                            startMediaServer = true,
                                            tvIp = sceneTvIp.trim(),
                                            webhookUrl = sceneWebhook.trim(),
                                        ),
                                    )
                                    sceneName = ""; sceneWolMac = ""; sceneTvIp = ""; sceneWebhook = ""; showAddScene = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Save Scene") }
                        }
                    }
                }
            }
        }

        // 3. NETWORK: Speed Test & LAN Service Scanner
        item {
            SshStyledCard(
                badge = "NETWORK",
                badgeColor = SshStyle.Green,
                title = "Network Diagnostics & LAN Scanner",
                subtitle = "Speed test, port probe & device discovery",
            ) {
                // Wi-Fi + Speed test strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SshStyle.ChipBg,
                    border = BorderStroke(1.dp, SshStyle.CardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val running = serverState as? ServerState.Running
                            Text(
                                running?.let { "${it.host}:${it.port}" } ?: "Server stopped",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = if (running != null) SshStyle.Green else SshStyle.TextMuted,
                            )
                            Text(
                                speedResult ?: (running?.announcedName ?: "Start sharing to run LAN speed test"),
                                style = MaterialTheme.typography.bodySmall,
                                color = SshStyle.TextMuted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            enabled = serverState is ServerState.Running && !speedTesting,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SshStyle.Green.copy(alpha = 0.18f),
                                contentColor = SshStyle.Green,
                            ),
                            onClick = {
                                val running = serverState as? ServerState.Running ?: return@FilledTonalButton
                                toolsVm.selectTool("speed_test")
                                toolsVm.setBusy(true)
                                scope.launch {
                                    try {
                                        toolsVm.setStatus(ToolsHelpers.measureLanSpeedMbps(running.baseUrl))
                                    } finally {
                                        toolsVm.setBusy(false)
                                    }
                                }
                            },
                        ) { Text(if (speedTesting) "Testing…" else "Speed Test", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }

                HorizontalDivider(color = SshStyle.CardBorder)

                // LAN Scanner controls
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { scope.launch { LanScanner.scanSubnet(context) } },
                        enabled = !scanning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SshStyle.Green, contentColor = SshStyle.OnAccent),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (scanning) "Scanning…" else "Scan Wi-Fi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showProbeBox = !showProbeBox },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) { Text(if (showProbeBox) "Hide Probe" else "Port Probe", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    if (hosts.isNotEmpty() && !scanning) {
                        OutlinedButton(
                            onClick = { LanScanner.clear(); hostQuery = ""; hostFilter = "All"; probeResult = null },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextMuted),
                            modifier = Modifier.height(44.dp),
                        ) { Text("Clear") }
                    }
                }
                if (hosts.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SshStyle.Green.copy(alpha = 0.16f),
                    ) {
                        Text(
                            "${filteredHosts.size}/${hosts.size} devices discovered",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SshStyle.Green,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (scanning) {
                    LinearProgressIndicator(progress = { progress }, color = SshStyle.Green, trackColor = SshStyle.ChipBg, modifier = Modifier.fillMaxWidth())
                }
                if (showProbeBox) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SshStyle.ChipBg,
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Custom Host & Port Probe", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(value = probeHostInput, onValueChange = { probeHostInput = it }, label = { Text("IP or Hostname") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), modifier = Modifier.weight(1.7f))
                                OutlinedTextField(value = probePortInput, onValueChange = { probePortInput = it.filter { ch -> ch.isDigit() }.take(5) }, label = { Text("Port") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(22, 80, 443, 445, 3389, 8080).forEach { quickPort ->
                                    AssistChip(
                                        onClick = { probePortInput = quickPort.toString() },
                                        label = { Text("${LanScanner.portLabel(quickPort)} ($quickPort)", color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = AssistChipDefaults.assistChipColors(containerColor = SshStyle.CardBg),
                                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    enabled = !probing && probeHostInput.isNotBlank() && (probePortInput.toIntOrNull() ?: 0) in 1..65535,
                                    onClick = {
                                        val port = probePortInput.toIntOrNull() ?: return@FilledTonalButton
                                        toolsVm.selectTool("port_probe")
                                        toolsVm.setBusy(true)
                                        scope.launch {
                                            try {
                                                probeResult = LanScanner.probeDiagnostic(context, probeHostInput, port)
                                            } finally {
                                                toolsVm.setBusy(false)
                                            }
                                        }
                                    },
                                ) { Text(if (probing) "Probing…" else "Run Probe", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                probeResult?.let { res ->
                                    Text(res.detail, style = MaterialTheme.typography.bodySmall, color = if (res.reachable) SshStyle.Green else MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                if (hosts.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("All", "Web", "Remote", "TV/Media", "Files").forEach { tag ->
                            FilterChip(
                                selected = hostFilter == tag,
                                onClick = { hostFilter = tag },
                                label = { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SshStyle.Green.copy(alpha = 0.2f),
                                    selectedLabelColor = SshStyle.Green,
                                    labelColor = SshStyle.TextMuted,
                                ),
                            )
                        }
                    }
                    if (hosts.size > 4 || hostQuery.isNotEmpty()) {
                        OutlinedTextField(value = hostQuery, onValueChange = { hostQuery = it }, label = { Text("Filter by IP, hostname, or port", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = SshStyle.fieldColors(), modifier = Modifier.fillMaxWidth())
                    }
                }
                filteredHosts.forEach { host ->
                    LanHostRow(
                        host = host,
                        onInspect = { toolsVm.selectTool("host:${host.ip}") },
                        onOpenWeb = { url -> openUrlInBrowser(context, url) },
                        onCopyIp = { copyToClipboard(context, "IP Address", host.ip) },
                    )
                }
            }
        }

        // 4. SYNC & INBOX: Clipboard Sync + File Drop / Transfers
        item {
            SshStyledCard(
                badge = "SYNC & INBOX",
                badgeColor = SshStyle.Teal,
                title = "Clipboard & Received Files",
                subtitle = "Two-way clipboard sync and File Drop / Transfer Queue inbox",
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = SshStyle.Teal.copy(alpha = 0.18f), contentColor = SshStyle.Teal),
                        modifier = Modifier.weight(1f).height(44.dp),
                        onClick = {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            val text = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                            if (text.isNotBlank()) {
                                ClipboardSync.push(text, "Phone")
                                Toast.makeText(context, "Pushed to Caster clipboard", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Phone clipboard is empty", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) { Text("Push Clip", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        enabled = latestClip != null,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                        modifier = Modifier.weight(1f).height(44.dp),
                        onClick = {
                            val clip = latestClip ?: return@OutlinedButton
                            copyToClipboard(context, "Caster sync", clip.text)
                        },
                    ) { Text("Copy Latest", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    if (clipHistory.isNotEmpty()) {
                        TextButton(onClick = { ClipboardSync.clear() }) { Text("Clear", color = SshStyle.TextMuted) }
                    }
                }
                if (clipHistory.isNotEmpty()) {
                    clipHistory.take(3).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SshStyle.ChipBg,
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            modifier = Modifier.fillMaxWidth().clickable { copyToClipboard(context, entry.source, entry.text) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(entry.source, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = SshStyle.Teal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(entry.text, style = MaterialTheme.typography.bodySmall, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (recentUploads.isNotEmpty() || transferTasks.isNotEmpty()) {
                    HorizontalDivider(color = SshStyle.CardBorder)
                    Text("Recent Uploads & Transfers", style = MaterialTheme.typography.labelMedium, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    recentUploads.take(3).forEach { up ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SshStyle.ChipBg,
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(up.fileName, style = MaterialTheme.typography.labelLarge, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${up.fromDevice} · ${up.savedLocation}", style = MaterialTheme.typography.bodySmall, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    transferTasks.take(3).forEach { t ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SshStyle.ChipBg,
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("${t.direction.name}: ${t.fileName}", style = MaterialTheme.typography.labelLarge, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${t.protocol.name} · ${t.status.name}", style = MaterialTheme.typography.bodySmall, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 5. UTILITY: QR Reader
        item {
            SshStyledCard(
                badge = "UTILITY",
                badgeColor = SshStyle.Accent,
                title = "QR Reader",
                subtitle = "Scan any QR code to view its data or open links in your browser",
            ) {
                Button(
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SshStyle.Accent,
                        contentColor = SshStyle.OnAccent,
                    ),
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    onClick = { showQrScanner = true },
                ) {
                    Icon(QrScanIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Scan QR Code", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Open links automatically",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SshStyle.TextPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Launch web links in your default browser right after scanning",
                            style = MaterialTheme.typography.bodySmall,
                            color = SshStyle.TextMuted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = autoOpenQrLinks,
                        onCheckedChange = { checked ->
                            autoOpenQrLinks = checked
                            toolsPrefs.edit().putBoolean(ToolsHelpers.KEY_AUTO_OPEN_QR_LINKS, checked).apply()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SshStyle.OnAccent,
                            checkedTrackColor = SshStyle.Accent,
                        ),
                    )
                }
                lastQrResult?.let { scanned ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SshStyle.ChipBg,
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = (if (scanned.type == QrContentType.URL) SshStyle.Accent else SshStyle.Amber).copy(alpha = 0.16f),
                                    ) {
                                        Text(
                                            if (scanned.type == QrContentType.URL) "LINK" else "DATA",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (scanned.type == QrContentType.URL) SshStyle.Accent else SshStyle.Amber,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (toolsUi.lastQrAutoOpened && scanned.urlToOpen != null) {
                                        Text(
                                            "Opened in browser",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SshStyle.Green,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { toolsVm.clearLastQr() },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Clear scanned QR data",
                                        tint = SshStyle.TextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            SelectionContainer {
                                Text(
                                    scanned.raw,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = SshStyle.TextPrimary,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                scanned.urlToOpen?.let { url ->
                                    FilledTonalButton(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = SshStyle.Accent.copy(alpha = 0.18f),
                                            contentColor = SshStyle.Accent,
                                        ),
                                        onClick = { openUrlInBrowser(context, url) },
                                    ) { Text("Open in Browser", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                OutlinedButton(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SshStyle.CardBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                                    onClick = { copyToClipboard(context, "QR data", scanned.raw) },
                                ) { Text("Copy") }
                                OutlinedButton(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SshStyle.CardBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                                    onClick = { shareText(context, scanned.raw) },
                                ) { Text("Share") }
                            }
                        }
                    }
                }
            }
        }

        // 6. UTILITY: Quick QR Generator
        item {
            SshStyledCard(
                badge = "UTILITY",
                badgeColor = SshStyle.Amber,
                title = "Quick QR Generator",
                subtitle = "Turn any URL, Wi-Fi password, or note into a scannable QR code",
            ) {
                OutlinedTextField(
                    value = qrInput,
                    onValueChange = { qrInput = it },
                    label = { Text("Text or URL to encode", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = SshStyle.fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (qrInput.isNotBlank()) {
                    val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, qrInput) {
                        kotlinx.coroutines.delay(150)
                        val trimmed = qrInput.trim()
                        value = if (trimmed.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            qrBitmap(trimmed, 384)
                        }
                    }
                    bmp?.let { qr ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                bitmap = qr,
                                contentDescription = "Generated QR Code",
                                modifier = Modifier
                                    .size(180.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = SshStyle.Amber.copy(alpha = 0.18f),
                                        contentColor = SshStyle.Amber,
                                    ),
                                    onClick = {
                                        val trimmed = qrInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            scope.launch {
                                                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    saveQrToDownloads(context, trimmed)
                                                }
                                                res.onSuccess { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        "Download failed: ${err.message ?: "error"}",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                ) {
                                    Text("Download QR Code", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SshStyle.CardBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                                    onClick = {
                                        val trimmed = qrInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            scope.launch {
                                                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    createShareableQrUri(context, trimmed)
                                                }
                                                res.onSuccess { uri ->
                                                    val send = Intent(Intent.ACTION_SEND).apply {
                                                        type = "image/png"
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        clipData = ClipData.newRawUri("QR Code", uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    runCatching {
                                                        context.startActivity(Intent.createChooser(send, "Share QR Code"))
                                                    }.onFailure {
                                                        Toast.makeText(context, "No app found to share QR code", Toast.LENGTH_SHORT).show()
                                                    }
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        "Share failed: ${err.message ?: "error"}",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                ) {
                                    Text("Share QR")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. HISTORY: Watch History
        item {
            SshStyledCard(
                badge = "HISTORY",
                badgeColor = SshStyle.Pink,
                title = "Watch History",
                subtitle = when {
                    !watchHistoryEnabled -> "Watch history is turned off · Private on-device log"
                    watchHistory.isEmpty() -> "No videos watched yet · Private on-device log"
                    else -> "${watchHistory.size} recorded · Private on-device log"
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SshStyle.Pink.copy(alpha = 0.18f),
                            contentColor = SshStyle.Pink,
                        ),
                        modifier = Modifier.weight(1f).height(44.dp),
                        onClick = onOpenHistory,
                    ) { Text("Show Watch", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        enabled = watchHistory.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SshStyle.CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                        modifier = Modifier.weight(1f).height(44.dp),
                        onClick = {
                            WatchLog.clear()
                            Toast.makeText(context, "Watch history cleared", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("Clear History", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (watchHistory.isNotEmpty()) {
                    watchHistory.take(3).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SshStyle.ChipBg,
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenHistory),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(entry.video, style = MaterialTheme.typography.labelLarge, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${entry.screen} · ${DateUtils.getRelativeTimeSpanString(entry.time)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SshStyle.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showQrScanner) {
        QrScannerDialog(
            title = "Scan QR Code",
            subtitle = if (autoOpenQrLinks) {
                "Point your camera at a QR code. Web links open in your browser automatically."
            } else {
                "Point your camera at any QR code to read its data."
            },
            onDismiss = { showQrScanner = false },
            onResult = { raw ->
                showQrScanner = false
                val parsed = ToolsHelpers.parseQrData(raw)
                val opened = if (autoOpenQrLinks && parsed.urlToOpen != null) {
                    openUrlInBrowser(context, parsed.urlToOpen)
                } else {
                    false
                }
                toolsVm.setLastQr(parsed.raw, autoOpened = opened)
                if (!opened) {
                    Toast.makeText(
                        context,
                        if (parsed.type == QrContentType.URL) "Link scanned" else "QR data scanned",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    inspectedHost?.let { host ->
        LanHostInspectorDialog(
            host = host,
            onDismiss = { toolsVm.selectTool(null) },
            onSaveToConnect = { proto, port, name, username ->
                ConnectionStore.save(
                    ConnectionProfile(
                        name = name.ifBlank { host.hostname.takeIf { it != host.ip } ?: "${proto.name} ${host.ip}" },
                        protocol = proto,
                        host = host.ip,
                        port = port,
                        username = username.trim(),
                        macAddress = host.mac.orEmpty(),
                    ),
                )
                Toast.makeText(context, "Saved ${host.ip} (${proto.name}) to Connect", Toast.LENGTH_SHORT).show()
            },
            onGoToConnect = {
                toolsVm.selectTool(null)
                onSavedToConnect()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanHostRow(
    host: LanHost,
    onInspect: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onCopyIp: () -> Unit,
) {
    val primaryWebUrl = host.openPorts.firstNotNullOfOrNull { LanScanner.webUrlFor(host.ip, it) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SshStyle.ChipBg,
        border = BorderStroke(1.dp, SshStyle.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(host.hostname, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val meta = buildString {
                        append(host.ip)
                        append(" · ${host.latencyMs}ms")
                        if (!host.mac.isNullOrBlank()) append(" · ${host.mac}")
                    }
                    Text(meta, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (primaryWebUrl != null) {
                        OutlinedButton(
                            onClick = { onOpenWeb(primaryWebUrl) },
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SshStyle.TextPrimary),
                        ) { Text("Web") }
                    }
                    FilledTonalButton(
                        onClick = onInspect,
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = SshStyle.Accent.copy(alpha = 0.16f), contentColor = SshStyle.Accent),
                    ) { Text("Inspect") }
                }
            }
            if (host.openPorts.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    host.openPorts.forEach { port ->
                        AssistChip(
                            onClick = onInspect,
                            label = { Text("${LanScanner.portLabel(port)} ($port)", color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = SshStyle.CardBg),
                            border = BorderStroke(1.dp, SshStyle.CardBorder),
                        )
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = onCopyIp, label = { Text("Copy IP", color = SshStyle.TextPrimary) }, colors = AssistChipDefaults.assistChipColors(containerColor = SshStyle.CardBg), border = BorderStroke(1.dp, SshStyle.CardBorder))
                    AssistChip(onClick = onInspect, label = { Text("More Ports", color = SshStyle.TextPrimary) }, colors = AssistChipDefaults.assistChipColors(containerColor = SshStyle.CardBg), border = BorderStroke(1.dp, SshStyle.CardBorder))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanHostInspectorDialog(
    host: LanHost,
    onDismiss: () -> Unit,
    onSaveToConnect: (RemoteProtocol, Int, String, String) -> Unit,
    onGoToConnect: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val banners = remember(host.ip) { mutableStateMapOf<Int, ProbeResult>() }
    var scanningMore by remember { mutableStateOf(false) }
    var saveExpandedFor by remember { mutableStateOf<Pair<RemoteProtocol, Int>?>(null) }
    var profileName by remember(host.ip) { mutableStateOf(host.hostname.takeIf { it != host.ip } ?: host.ip) }
    var profileUser by remember { mutableStateOf("") }
    var savedAny by remember { mutableStateOf(false) }
    val primaryWebUrl = host.openPorts.firstNotNullOfOrNull { LanScanner.webUrlFor(host.ip, it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(host.hostname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        append("${host.ip} · ${host.latencyMs}ms")
                        if (!host.mac.isNullOrBlank()) append(" · ${host.mac}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Quick Actions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { copyToClipboard(context, "IP Address", host.ip) }, label = { Text("Copy IP") })
                    if (!host.mac.isNullOrBlank()) {
                        AssistChip(onClick = { copyToClipboard(context, "MAC Address", host.mac) }, label = { Text("Copy MAC") })
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    val sent = runCatching { withContext(Dispatchers.IO) { WakeOnLan.send(host.mac, host.ip) } }.isSuccess
                                    Toast.makeText(context, if (sent) "Sent Wake-on-LAN to ${host.mac}" else "Failed to send Wake-on-LAN", Toast.LENGTH_SHORT).show()
                                }
                            },
                            label = { Text("Wake-on-LAN") },
                        )
                    }
                    if (primaryWebUrl != null) {
                        AssistChip(onClick = { openUrlInBrowser(context, primaryWebUrl) }, label = { Text("Open Browser") })
                    }
                    AssistChip(
                        onClick = {
                            if (!scanningMore) {
                                scanningMore = true
                                scope.launch {
                                    val found = LanScanner.scanHostExtraPorts(context, host.ip)
                                    scanningMore = false
                                    Toast.makeText(context, if (found.isEmpty()) "No extra common ports found" else "Found ${found.size} more port(s): ${found.joinToString()}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        label = { Text(if (scanningMore) "Scanning…" else "Scan More Ports", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                    if (5555 in host.openPorts) {
                        AssistChip(onClick = { TvRemote.connectAdb(context, host.ip); Toast.makeText(context, "Connecting ADB to ${host.ip}…", Toast.LENGTH_SHORT).show() }, label = { Text("TV ADB") })
                    }
                    if (8008 in host.openPorts || 8001 in host.openPorts) {
                        AssistChip(onClick = { TvRemote.connect(context, host.ip); Toast.makeText(context, "Connecting TV Remote to ${host.ip}…", Toast.LENGTH_SHORT).show() }, label = { Text("TV Remote") })
                    }
                }
                HorizontalDivider()
                Text(if (host.openPorts.isEmpty()) "No standard ports open" else "Open Services (${host.openPorts.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                host.openPorts.forEach { port ->
                    val proto = LanScanner.protocolForPort(port)
                    val webUrl = LanScanner.webUrlFor(host.ip, port)
                    val probe = banners[port]
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${LanScanner.portLabel(port)} · $port", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { scope.launch { banners[port] = LanScanner.probeDiagnostic(context, host.ip, port) } }) { Text("Probe") }
                                    if (webUrl != null) TextButton(onClick = { openUrlInBrowser(context, webUrl) }) { Text("Open") }
                                    if (proto != null || port == 8080) {
                                        val targetProto = proto ?: RemoteProtocol.WEBDAV
                                        TextButton(onClick = { saveExpandedFor = targetProto to port }) { Text("Save") }
                                    }
                                }
                            }
                            probe?.let { res ->
                                Text(res.detail, style = MaterialTheme.typography.bodySmall, color = if (res.reachable) SshStyle.Green else MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                saveExpandedFor?.let { (proto, port) ->
                    HorizontalDivider()
                    Text("Save ${proto.name} ($port) to Connect", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(value = profileName, onValueChange = { profileName = it }, label = { Text("Profile Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = profileUser, onValueChange = { profileUser = it }, label = { Text("Username (optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSaveToConnect(proto, port, profileName, profileUser); savedAny = true; saveExpandedFor = null }) { Text("Save Profile") }
                        OutlinedButton(onClick = { saveExpandedFor = null }) { Text("Cancel") }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (savedAny) TextButton(onClick = onGoToConnect) { Text("Open Connect") }
                Button(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied $label: $text", Toast.LENGTH_SHORT).show()
}

private fun openUrlInBrowser(context: Context, url: String): Boolean {
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    }.getOrElse {
        Toast.makeText(context, "No browser app found for $url", Toast.LENGTH_SHORT).show()
        false
    }
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Share QR data")) }
        .onFailure { Toast.makeText(context, "No app found to share text", Toast.LENGTH_SHORT).show() }
}

@Composable
private fun HeroStatCell(
    value: String,
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                lineHeight = 20.sp,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
