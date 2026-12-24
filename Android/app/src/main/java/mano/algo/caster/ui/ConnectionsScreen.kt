package mano.algo.caster.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.LanScanner
import mano.algo.caster.remote.RdpSession
import mano.algo.caster.remote.RemoteProtocol
import mano.algo.caster.remote.SshSession
import mano.algo.caster.remote.TelnetSession
import mano.algo.caster.remote.VncSession
import mano.algo.caster.tv.WakeOnLan
import mano.algo.caster.ui.theme.FtpAmber
import mano.algo.caster.ui.theme.Indigo40
import mano.algo.caster.ui.theme.Sky40
import mano.algo.caster.ui.theme.TelnetEmerald
import mano.algo.caster.ui.theme.VncViolet
import mano.algo.caster.ui.theme.WebDavCyan

/**
 * Remmina-style connection manager for SSH/SFTP, RDP, VNC, Telnet, WebDAV, and FTP.
 */
@Composable
fun ConnectionsScreen(
    onBack: (() -> Unit)? = null,
    onFileSessionChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val connectionsVm = remember(context) {
        val owner = context as? androidx.lifecycle.ViewModelStoreOwner
        if (owner != null) {
            androidx.lifecycle.ViewModelProvider.create(owner)[mano.algo.caster.ui.viewmodel.ConnectionsViewModel::class.java]
        } else {
            mano.algo.caster.ui.viewmodel.ConnectionsViewModel()
        }
    }
    val connectionsUi by connectionsVm.ui.collectAsStateWithLifecycle()
    val filterProto = connectionsUi.activeProtocolFilter?.let { name ->
        RemoteProtocol.entries.firstOrNull { it.name == name }
    }
    val profiles by ConnectionStore.profiles.collectAsStateWithLifecycle()
    val sshState by SshSession.state.collectAsStateWithLifecycle()
    val rdpState by RdpSession.state.collectAsStateWithLifecycle()
    val vncState by VncSession.state.collectAsStateWithLifecycle()
    val telnetState by TelnetSession.state.collectAsStateWithLifecycle()
    var activeFileProfile by remember { mutableStateOf<ConnectionProfile?>(null) }
    androidx.compose.runtime.LaunchedEffect(activeFileProfile) {
        onFileSessionChange(activeFileProfile != null)
    }
    DisposableEffect(Unit) {
        onDispose { onFileSessionChange(false) }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val sshActive = sshState !is SshSession.State.Idle
    val rdpActive = rdpState !is RdpSession.State.Idle
    val vncActive = vncState !is VncSession.State.Idle
    val telnetActive = telnetState !is TelnetSession.State.Idle

    var focusedSession by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(sshActive) { if (sshActive) focusedSession = "SSH" else if (focusedSession == "SSH") focusedSession = null }
    androidx.compose.runtime.LaunchedEffect(rdpActive) { if (rdpActive) focusedSession = "RDP" else if (focusedSession == "RDP") focusedSession = null }
    androidx.compose.runtime.LaunchedEffect(vncActive) { if (vncActive) focusedSession = "VNC" else if (focusedSession == "VNC") focusedSession = null }
    androidx.compose.runtime.LaunchedEffect(telnetActive) { if (telnetActive) focusedSession = "TELNET" else if (focusedSession == "TELNET") focusedSession = null }

    val activeSessions = buildList {
        if (sshActive) add("SSH")
        if (rdpActive) add("RDP")
        if (vncActive) add("VNC")
        if (telnetActive) add("TELNET")
    }

    @Composable
    fun ActiveSessionsBar() {
        if (activeSessions.isEmpty()) return
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                activeSessions.forEach { kind ->
                    FilterChip(
                        selected = focusedSession == kind,
                        onClick = { focusedSession = kind },
                        label = { Text(kind, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
                FilterChip(
                    selected = focusedSession == null,
                    onClick = { focusedSession = null },
                    label = { Text("+ Connect", fontSize = 11.sp) },
                )
            }
        }
    }

    when (focusedSession) {
        "SSH" if sshActive -> {
            Column(modifier = modifier.fillMaxSize()) {
                if (activeSessions.size > 1) ActiveSessionsBar()
                SshTerminalScreen(
                    state = sshState,
                    onDisconnect = { SshSession.disconnect() },
                    onReconnect = { profile -> SshSession.connect(profile) },
                    modifier = Modifier.weight(1f),
                )
            }
            return
        }
        "RDP" if rdpActive -> {
            Column(modifier = modifier.fillMaxSize()) {
                if (activeSessions.size > 1) ActiveSessionsBar()
                RdpScreen(
                    state = rdpState,
                    onDisconnect = { RdpSession.disconnect() },
                    onReconnect = { profile -> RdpSession.connect(profile) },
                    modifier = Modifier.weight(1f),
                )
            }
            return
        }
        "VNC" if vncActive -> {
            Column(modifier = modifier.fillMaxSize()) {
                if (activeSessions.size > 1) ActiveSessionsBar()
                VncScreen(
                    state = vncState,
                    onDisconnect = { VncSession.disconnect() },
                    onReconnect = { profile -> VncSession.connect(profile) },
                    modifier = Modifier.weight(1f),
                )
            }
            return
        }
        "TELNET" if telnetActive -> {
            Column(modifier = modifier.fillMaxSize()) {
                if (activeSessions.size > 1) ActiveSessionsBar()
                TelnetScreen(
                    state = telnetState,
                    onDisconnect = { TelnetSession.disconnect() },
                    onReconnect = { profile -> TelnetSession.connect(profile) },
                    modifier = Modifier.weight(1f),
                )
            }
            return
        }
    }

    activeFileProfile?.let { fp ->
        RemoteFilesScreen(
            profile = fp,
            onClose = { activeFileProfile = null },
            modifier = modifier,
        )
        return
    }

    fun launchProfile(profile: ConnectionProfile) {
        when (profile.protocol) {
            RemoteProtocol.SSH -> {
                focusedSession = "SSH"
                SshSession.connect(profile)
            }
            RemoteProtocol.RDP -> {
                focusedSession = "RDP"
                RdpSession.init(context)
                RdpSession.connect(profile)
            }
            RemoteProtocol.VNC -> {
                focusedSession = "VNC"
                VncSession.connect(profile)
            }
            RemoteProtocol.TELNET -> {
                focusedSession = "TELNET"
                TelnetSession.connect(profile)
            }
            RemoteProtocol.WEBDAV, RemoteProtocol.FTP, RemoteProtocol.SMB -> activeFileProfile = profile
        }
    }

    // Without this, Back on the list left the app: the tab bar is hidden while a session runs.
    androidx.activity.compose.BackHandler(enabled = focusedSession == null && activeSessions.isNotEmpty()) {
        focusedSession = activeSessions.first()
    }

    var editing by remember { mutableStateOf<ConnectionProfile?>(null) }
    var defaultProtocol by remember { mutableStateOf(RemoteProtocol.SSH) }
    val showEditor = connectionsUi.showAddDialog

    fun openNew(protocol: RemoteProtocol) {
        editing = null
        defaultProtocol = protocol
        connectionsVm.setShowAddDialog(true)
    }

    val scheme = MaterialTheme.colorScheme
    val searchLower = connectionsUi.searchQuery.trim().lowercase()
    val visibleProfiles = profiles.filter { profile ->
        val matchesProto = filterProto == null || profile.protocol == filterProto
        val matchesQuery = searchLower.isEmpty() ||
            profile.name.lowercase().contains(searchLower) ||
            profile.host.lowercase().contains(searchLower) ||
            profile.username.lowercase().contains(searchLower) ||
            profile.protocol.name.lowercase().contains(searchLower)
        matchesProto && matchesQuery
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .then(if (onBack != null) Modifier.statusBarsPadding() else Modifier),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        "Connect",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Stylish Hero Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(HeroBrush)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Remote Connect",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        "Choose a protocol below to add or launch SSH, RDP, VNC, Telnet & file sessions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

            // All Connect Options Grid (SSH, RDP, VNC, TELNET + WebDAV/FTP)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "CONNECT OPTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = scheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProtocolOptionCard(
                            title = "SSH",
                            subtitle = "Terminal & SFTP",
                            port = "22",
                            accent = Indigo40,
                            icon = TerminalIcon,
                            onClick = { openNew(RemoteProtocol.SSH) },
                            modifier = Modifier.weight(1f),
                        )
                        ProtocolOptionCard(
                            title = "RDP",
                            subtitle = "Windows Desktop",
                            port = "3389",
                            accent = Sky40,
                            icon = DesktopIcon,
                            onClick = { openNew(RemoteProtocol.RDP) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CompactProtocolPill(
                            title = "VNC",
                            port = "5900",
                            accent = VncViolet,
                            onClick = { openNew(RemoteProtocol.VNC) },
                            modifier = Modifier.weight(1f),
                        )
                        CompactProtocolPill(
                            title = "TELNET",
                            port = "23",
                            accent = TelnetEmerald,
                            onClick = { openNew(RemoteProtocol.TELNET) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // File protocols strip (WebDAV & FTP)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CompactProtocolPill(
                            title = "WebDAV",
                            port = "80/443",
                            accent = WebDavCyan,
                            onClick = { openNew(RemoteProtocol.WEBDAV) },
                            modifier = Modifier.weight(1f),
                        )
                        CompactProtocolPill(
                            title = "FTP",
                            port = "21",
                            accent = FtpAmber,
                            onClick = { openNew(RemoteProtocol.FTP) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Saved Connections Header & Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "SAVED CONNECTIONS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (profiles.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    "${profiles.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (profiles.isNotEmpty()) {
                        OutlinedTextField(
                            value = connectionsUi.searchQuery,
                            onValueChange = { connectionsVm.setSearchQuery(it) },
                            placeholder = { Text("Search saved servers…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = filterProto == null,
                                onClick = { connectionsVm.setProtocolFilter(null) },
                                label = { Text("All (${profiles.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                            RemoteProtocol.entries.forEach { p ->
                                val count = profiles.count { it.protocol == p }
                                if (count > 0) {
                                    FilterChip(
                                        selected = filterProto == p,
                                        onClick = { connectionsVm.setProtocolFilter(if (filterProto == p) null else p.name) },
                                        label = { Text("${p.name} ($count)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (profiles.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "No saved servers yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Tap SSH, RDP, VNC, or TELNET above to save a host for quick one-tap access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                items(visibleProfiles, key = { it.id }) { profile ->
                    ConnectionCard(
                        profile = profile,
                        onConnect = { launchProfile(profile) },
                        onWakeAndConnect = if (profile.macAddress.isNotBlank()) {
                            {
                                scope.launch {
                                    Toast.makeText(context, "Waking ${profile.displayTitle()}…", Toast.LENGTH_SHORT).show()
                                    WakeOnLan.send(profile.macAddress, profile.host)
                                    var ready = false
                                    for (attempt in 1..15) {
                                        if (LanScanner.tryTcp(context, profile.host, profile.port, 1000)) {
                                            ready = true
                                            break
                                        }
                                        delay(1000)
                                    }
                                    if (ready) launchProfile(profile)
                                    else Toast.makeText(context, "${profile.host}:${profile.port} did not wake in time", Toast.LENGTH_LONG).show()
                                }
                            }
                        } else null,
                        onEdit = {
                            editing = profile
                            defaultProtocol = profile.protocol
                            connectionsVm.setShowAddDialog(true)
                        },
                        onDelete = { connectionsVm.askDelete(profile.id) },
                    )
                }
            }

        item { Spacer(Modifier.height(10.dp)) }
    }

    if (showEditor) {
        ConnectionEditorDialog(
            initial = editing,
            initialProtocol = defaultProtocol,
            onDismiss = { connectionsVm.setShowAddDialog(false) },
            onSave = { saved ->
                ConnectionStore.save(saved)
                connectionsVm.setShowAddDialog(false)
            },
        )
    }

    connectionsUi.confirmDeleteId?.let { pendingId ->
        val target = profiles.firstOrNull { it.id == pendingId }
        if (target == null) {
            connectionsVm.askDelete(null)
        } else {
            AlertDialog(
                onDismissRequest = { connectionsVm.askDelete(null) },
                title = { Text("Delete connection?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = { Text("Remove ${target.displayTitle()} (${target.host}:${target.port}) from saved servers?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            ConnectionStore.delete(target.id)
                            connectionsVm.askDelete(null)
                        },
                    ) { Text("Delete", color = scheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { connectionsVm.askDelete(null) }) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun ProtocolOptionCard(
    title: String,
    subtitle: String,
    port: String,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.12f), Color.Transparent),
                    ),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.18f),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(19.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scheme.surfaceContainerHighest.copy(alpha = 0.85f),
                ) {
                    Text(
                        ":$port",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CompactProtocolPill(
    title: String,
    port: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).background(accent, CircleShape))
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(":$port", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ConnectionCard(
    profile: ConnectionProfile,
    onConnect: () -> Unit,
    onWakeAndConnect: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var reachable by remember(profile.host, profile.port) { mutableStateOf<Boolean?>(null) }
    androidx.compose.runtime.LaunchedEffect(profile.host, profile.port) {
        reachable = mano.algo.caster.remote.ConnectionHealth.isReachable(profile.host, profile.port)
    }
    val scheme = MaterialTheme.colorScheme
    val badgeColor = when (profile.protocol) {
        RemoteProtocol.SSH -> Indigo40
        RemoteProtocol.RDP -> Sky40
        RemoteProtocol.VNC -> VncViolet
        RemoteProtocol.TELNET -> TelnetEmerald
        RemoteProtocol.WEBDAV -> WebDavCyan
        RemoteProtocol.FTP -> FtpAmber
        RemoteProtocol.SMB -> Sky40
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.32f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onConnect),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = badgeColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = profile.protocol.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = profile.displayTitle(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    reachable?.let { online ->
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (online) Color(0xFF10B981) else scheme.outlineVariant),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = profile.summarySubtitle(),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = scheme.onSurfaceVariant)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    if (onWakeAndConnect != null) {
                        DropdownMenuItem(
                            text = { Text("Wake & Connect") },
                            onClick = {
                                menuOpen = false
                                onWakeAndConnect()
                            },
                        )
                    }
                    if (profile.protocol == RemoteProtocol.SSH) {
                        var showJumpDialog by remember { mutableStateOf(false) }
                        var jumpInput by remember { mutableStateOf("") }
                        DropdownMenuItem(
                            text = { Text("Jump server") },
                            onClick = {
                                menuOpen = false
                                showJumpDialog = true
                            },
                        )
                        if (showJumpDialog) {
                            val localCtx = LocalContext.current
                            AlertDialog(
                                onDismissRequest = { showJumpDialog = false },
                                title = { Text("Connect via jump server", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                text = {
                                    OutlinedTextField(
                                        value = jumpInput,
                                        onValueChange = { jumpInput = it },
                                        label = { Text("user@server:port", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        val parsed = mano.algo.caster.remote.SshProxyJump.parse(jumpInput)
                                        if (jumpInput.isBlank()) {
                                            mano.algo.caster.remote.SshProxyJump.saveForProfile(localCtx, profile.id, "")
                                            showJumpDialog = false
                                            Toast.makeText(localCtx, "Jump server cleared", Toast.LENGTH_SHORT).show()
                                        } else if (parsed == null) {
                                            Toast.makeText(localCtx, "Enter a valid jump server address", Toast.LENGTH_SHORT).show()
                                        } else {
                                            mano.algo.caster.remote.SshProxyJump.saveForProfile(localCtx, profile.id, jumpInput)
                                            showJumpDialog = false
                                            Toast.makeText(localCtx, "Jump host saved: ${parsed.host}:${parsed.port}", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Text("Save") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
                                },
                            )
                        }
                    }
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = scheme.error) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

private val TerminalIcon: ImageVector by lazy {
    ImageVector.Builder("Terminal", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(20f, 4f)
            horizontalLineTo(4f)
            curveTo(2.89f, 4f, 2f, 4.9f, 2f, 6f)
            verticalLineTo(18f)
            curveTo(2f, 19.1f, 2.89f, 20f, 4f, 20f)
            horizontalLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(6f)
            curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f)
            close()
            moveTo(20f, 18f)
            horizontalLineTo(4f)
            verticalLineTo(8f)
            horizontalLineTo(20f)
            verticalLineTo(18f)
            close()
            moveTo(7.5f, 17f)
            lineTo(6.09f, 15.59f)
            lineTo(9.67f, 12f)
            lineTo(6.09f, 8.41f)
            lineTo(7.5f, 7f)
            lineTo(12.5f, 12f)
            lineTo(7.5f, 17f)
            close()
            moveTo(13f, 15f)
            horizontalLineTo(18f)
            verticalLineTo(17f)
            horizontalLineTo(13f)
            verticalLineTo(15f)
            close()
        }
    }.build()
}

private val DesktopIcon: ImageVector by lazy {
    ImageVector.Builder("Desktop", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(21f, 2f)
            horizontalLineTo(3f)
            curveTo(1.9f, 2f, 1f, 2.9f, 1f, 4f)
            verticalLineTo(16f)
            curveTo(1f, 17.1f, 1.9f, 18f, 3f, 18f)
            horizontalLineTo(10f)
            lineTo(8f, 21f)
            verticalLineTo(22f)
            horizontalLineTo(16f)
            verticalLineTo(21f)
            lineTo(14f, 18f)
            horizontalLineTo(21f)
            curveTo(22.1f, 18f, 23f, 17.1f, 23f, 16f)
            verticalLineTo(4f)
            curveTo(23f, 2.9f, 22.1f, 2f, 21f, 2f)
            close()
            moveTo(21f, 14f)
            horizontalLineTo(3f)
            verticalLineTo(4f)
            horizontalLineTo(21f)
            verticalLineTo(14f)
            close()
        }
    }.build()
}

private val ScreenIcon: ImageVector by lazy {
    ImageVector.Builder("Screen", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(21f, 3f)
            horizontalLineTo(3f)
            curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f)
            verticalLineTo(17f)
            curveTo(1f, 18.1f, 1.9f, 19f, 3f, 19f)
            horizontalLineTo(8f)
            verticalLineTo(21f)
            horizontalLineTo(16f)
            verticalLineTo(19f)
            horizontalLineTo(21f)
            curveTo(22.1f, 19f, 23f, 18.1f, 23f, 17f)
            verticalLineTo(5f)
            curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f)
            close()
            moveTo(21f, 17f)
            horizontalLineTo(3f)
            verticalLineTo(5f)
            horizontalLineTo(21f)
            verticalLineTo(17f)
            close()
            moveTo(10f, 8f)
            verticalLineTo(14f)
            lineTo(15f, 11f)
            close()
        }
    }.build()
}

private val ConsoleIcon: ImageVector by lazy {
    ImageVector.Builder("Console", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 5f)
            horizontalLineTo(20f)
            curveTo(21.1f, 5f, 22f, 5.9f, 22f, 7f)
            verticalLineTo(17f)
            curveTo(22f, 18.1f, 21.1f, 19f, 20f, 19f)
            horizontalLineTo(4f)
            curveTo(2.9f, 19f, 2f, 18.1f, 2f, 17f)
            verticalLineTo(7f)
            curveTo(2f, 5.9f, 2.9f, 5f, 4f, 5f)
            close()
            moveTo(4f, 7f)
            verticalLineTo(17f)
            horizontalLineTo(20f)
            verticalLineTo(7f)
            horizontalLineTo(4f)
            close()
            moveTo(6f, 9f)
            horizontalLineTo(11f)
            verticalLineTo(11f)
            horizontalLineTo(6f)
            verticalLineTo(9f)
            close()
            moveTo(6f, 13f)
            horizontalLineTo(15f)
            verticalLineTo(15f)
            horizontalLineTo(6f)
            verticalLineTo(13f)
            close()
        }
    }.build()
}
