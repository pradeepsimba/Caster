package mano.algo.caster.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.cast.CastController
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.LanHost
import mano.algo.caster.remote.LanScanner
import mano.algo.caster.remote.ProbeResult
import mano.algo.caster.remote.RemoteProtocol
import mano.algo.caster.server.ClipboardSync
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ServerState
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.tv.WakeOnLan
import mano.algo.caster.ui.theme.LiveGreen
import java.net.URLEncoder

/**
 * Tools & Diagnostics hub:
 * - LAN Service Scanner (1-tap save to Connect)
 * - URL / IPTV Stream Relay (to Chromecast or TV)
 * - Two-Way Clipboard Sync
 * - Quick navigation to Watch History and Settings
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onSavedToConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scanning by LanScanner.scanning.collectAsStateWithLifecycle()
    val progress by LanScanner.progress.collectAsStateWithLifecycle()
    val hosts by LanScanner.hosts.collectAsStateWithLifecycle()
    val latestClip by ClipboardSync.latest.collectAsStateWithLifecycle()
    val clipHistory by ClipboardSync.history.collectAsStateWithLifecycle()

    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }

    var hostFilter by remember { mutableStateOf("All") }
    var hostQuery by remember { mutableStateOf("") }
    var inspectedHostIp by remember { mutableStateOf<String?>(null) }
    var showProbeBox by remember { mutableStateOf(false) }
    var probeHostInput by remember { mutableStateOf("") }
    var probePortInput by remember { mutableStateOf("80") }
    var probeResult by remember { mutableStateOf<ProbeResult?>(null) }
    var probing by remember { mutableStateOf(false) }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. LAN Service Scanner
        item {
            ToolCard(
                title = "LAN Service Scanner",
                subtitle = "Discover devices, open ports, web UIs, banners & network tools on Wi-Fi",
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { scope.launch { LanScanner.scanSubnet(context) } },
                        enabled = !scanning,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (scanning) "Scanning…" else "Scan Wi-Fi")
                    }
                    OutlinedButton(onClick = { showProbeBox = !showProbeBox }) {
                        Text(if (showProbeBox) "Hide Probe" else "Port Probe")
                    }
                    if (hosts.isNotEmpty() && !scanning) {
                        OutlinedButton(onClick = {
                            LanScanner.clear()
                            hostQuery = ""
                            hostFilter = "All"
                            probeResult = null
                        }) {
                            Text("Clear")
                        }
                    }
                    if (hosts.isNotEmpty()) {
                        Text(
                            "${filteredHosts.size}/${hosts.size} devices",
                            style = MaterialTheme.typography.labelLarge,
                            color = LiveGreen,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
                if (scanning) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                if (showProbeBox) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Custom Host & Port Probe", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = probeHostInput,
                                    onValueChange = { probeHostInput = it },
                                    label = { Text("IP or Hostname") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.7f),
                                )
                                OutlinedTextField(
                                    value = probePortInput,
                                    onValueChange = { probePortInput = it.filter { ch -> ch.isDigit() }.take(5) },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(22, 80, 443, 445, 3389, 8080).forEach { quickPort ->
                                    AssistChip(
                                        onClick = { probePortInput = quickPort.toString() },
                                        label = { Text("${LanScanner.portLabel(quickPort)} ($quickPort)") },
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    enabled = !probing && probeHostInput.isNotBlank() && (probePortInput.toIntOrNull() ?: 0) in 1..65535,
                                    onClick = {
                                        val port = probePortInput.toIntOrNull() ?: return@FilledTonalButton
                                        probing = true
                                        scope.launch {
                                            probeResult = LanScanner.probeDiagnostic(context, probeHostInput, port)
                                            probing = false
                                        }
                                    },
                                ) {
                                    Text(if (probing) "Probing…" else "Run Probe")
                                }
                                probeResult?.let { res ->
                                    Text(
                                        res.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (res.reachable) LiveGreen else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f),
                                    )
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
                                label = { Text(tag) },
                            )
                        }
                    }
                    if (hosts.size > 4 || hostQuery.isNotEmpty()) {
                        OutlinedTextField(
                            value = hostQuery,
                            onValueChange = { hostQuery = it },
                            label = { Text("Filter by IP, hostname, or port") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                filteredHosts.forEach { host ->
                    LanHostRow(
                        host = host,
                        onInspect = { inspectedHostIp = host.ip },
                        onOpenWeb = { url -> openUrlInBrowser(context, url) },
                        onCopyIp = {
                            copyToClipboard(context, "IP Address", host.ip)
                        },
                    )
                }
            }
        }

        // 2. URL / IPTV Stream Relay
        item {
            ToolCard(title = "URL / IPTV Stream Relay", subtitle = "Cast any HTTP(S) video or .m3u8 stream to Chromecast or TV") {
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("Stream URL (https://…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = streamTitle,
                    onValueChange = { streamTitle = it },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = streamUrl.isNotBlank(),
                        onClick = {
                            val clean = streamUrl.trim()
                            val running = MediaServerService.state.value as? ServerState.Running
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
                        Text("Cast")
                    }
                    OutlinedButton(
                        enabled = streamUrl.isNotBlank(),
                        onClick = {
                            TvRemote.openUrl(streamUrl.trim())
                            Toast.makeText(context, "Sent URL to TV", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("Send to TV") }
                }
            }
        }

        // 4. Two-Way Clipboard Sync
        item {
            ToolCard(title = "Clipboard Sync", subtitle = "Share text between phone, paired browsers & VNC") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        val text = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (text.isNotBlank()) {
                            ClipboardSync.push(text, "Phone")
                            Toast.makeText(context, "Pushed to Caster clipboard", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Phone clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Push Phone Clip") }
                    OutlinedButton(
                        enabled = latestClip != null,
                        onClick = {
                            val clip = latestClip ?: return@OutlinedButton
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Caster sync", clip.text))
                            Toast.makeText(context, "Copied to phone", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("Copy Latest") }
                }
                if (clipHistory.isNotEmpty()) {
                    clipHistory.take(4).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(entry.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(entry.text, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }

        // 5. History & Settings shortcuts
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) { Text("Watch History") }
                Button(onClick = onOpenSettings, modifier = Modifier.weight(1f)) { Text("App Settings") }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    inspectedHost?.let { host ->
        LanHostInspectorDialog(
            host = host,
            onDismiss = { inspectedHostIp = null },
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
                inspectedHostIp = null
                onSavedToConnect()
            },
        )
    }
}

@Composable
private fun ToolCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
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
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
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
                    Text(host.hostname, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val meta = buildString {
                        append(host.ip)
                        append(" · ${host.latencyMs}ms")
                        if (!host.mac.isNullOrBlank()) append(" · ${host.mac}")
                    }
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (host.openPorts.isEmpty()) {
                        Text(
                            "Online · tap to inspect or scan more ports",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (primaryWebUrl != null) {
                        OutlinedButton(onClick = { onOpenWeb(primaryWebUrl) }) { Text("Web") }
                    }
                    FilledTonalButton(onClick = onInspect) { Text("Inspect") }
                }
            }
            if (host.openPorts.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    host.openPorts.forEach { port ->
                        AssistChip(
                            onClick = onInspect,
                            label = { Text("${LanScanner.portLabel(port)} ($port)") },
                        )
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = onCopyIp, label = { Text("Copy IP") })
                    AssistChip(onClick = onInspect, label = { Text("More Ports") })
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
                Text(host.hostname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    buildString {
                        append("${host.ip} · ${host.latencyMs}ms")
                        if (!host.mac.isNullOrBlank()) append(" · ${host.mac}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Quick Actions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(
                        onClick = { copyToClipboard(context, "IP Address", host.ip) },
                        label = { Text("Copy IP") },
                    )
                    if (!host.mac.isNullOrBlank()) {
                        AssistChip(
                            onClick = { copyToClipboard(context, "MAC Address", host.mac) },
                            label = { Text("Copy MAC") },
                        )
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    val sent = runCatching {
                                        withContext(Dispatchers.IO) { WakeOnLan.send(host.mac, host.ip) }
                                    }.isSuccess
                                    Toast.makeText(
                                        context,
                                        if (sent) "Sent Wake-on-LAN to ${host.mac}" else "Failed to send Wake-on-LAN",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            label = { Text("Wake-on-LAN") },
                        )
                    }
                    if (primaryWebUrl != null) {
                        AssistChip(
                            onClick = { openUrlInBrowser(context, primaryWebUrl) },
                            label = { Text("Open Browser") },
                        )
                    }
                    AssistChip(
                        onClick = {
                            if (!scanningMore) {
                                scanningMore = true
                                scope.launch {
                                    val found = LanScanner.scanHostExtraPorts(context, host.ip)
                                    scanningMore = false
                                    Toast.makeText(
                                        context,
                                        if (found.isEmpty()) "No extra common ports found"
                                        else "Found ${found.size} more port(s): ${found.joinToString()}",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                        label = { Text(if (scanningMore) "Scanning…" else "Scan More Ports") },
                    )
                    if (5555 in host.openPorts) {
                        AssistChip(
                            onClick = {
                                TvRemote.connectAdb(context, host.ip)
                                Toast.makeText(context, "Connecting ADB to ${host.ip}…", Toast.LENGTH_SHORT).show()
                            },
                            label = { Text("TV ADB") },
                        )
                    }
                    if (8008 in host.openPorts || 8001 in host.openPorts) {
                        AssistChip(
                            onClick = {
                                TvRemote.connect(context, host.ip)
                                Toast.makeText(context, "Connecting TV Remote to ${host.ip}…", Toast.LENGTH_SHORT).show()
                            },
                            label = { Text("TV Remote") },
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    if (host.openPorts.isEmpty()) "No standard ports open"
                    else "Open Services (${host.openPorts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )

                host.openPorts.forEach { port ->
                    val proto = LanScanner.protocolForPort(port)
                    val webUrl = LanScanner.webUrlFor(host.ip, port)
                    val probe = banners[port]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${LanScanner.portLabel(port)} · $port",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            banners[port] = LanScanner.probeDiagnostic(context, host.ip, port)
                                        }
                                    }) { Text("Probe") }
                                    if (webUrl != null) {
                                        TextButton(onClick = { openUrlInBrowser(context, webUrl) }) { Text("Open") }
                                    }
                                    if (proto != null || port == 8080) {
                                        val targetProto = proto ?: RemoteProtocol.WEBDAV
                                        TextButton(onClick = {
                                            saveExpandedFor = targetProto to port
                                        }) { Text("Save") }
                                    }
                                }
                            }
                            probe?.let { res ->
                                Text(
                                    res.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (res.reachable) LiveGreen else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }

                saveExpandedFor?.let { (proto, port) ->
                    HorizontalDivider()
                    Text(
                        "Save ${proto.name} ($port) to Connect",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        label = { Text("Profile Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = profileUser,
                        onValueChange = { profileUser = it },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            onSaveToConnect(proto, port, profileName, profileUser)
                            savedAny = true
                            saveExpandedFor = null
                        }) { Text("Save Profile") }
                        OutlinedButton(onClick = { saveExpandedFor = null }) { Text("Cancel") }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (savedAny) {
                    TextButton(onClick = onGoToConnect) { Text("Open Connect") }
                }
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

private fun openUrlInBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "No browser app found for $url", Toast.LENGTH_SHORT).show()
    }
}
