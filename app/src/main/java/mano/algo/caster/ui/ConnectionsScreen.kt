package mano.algo.caster.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.AuthMethod
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.RdpSession
import mano.algo.caster.remote.RemoteProtocol
import mano.algo.caster.remote.SshSession
import mano.algo.caster.ui.theme.Indigo40
import mano.algo.caster.ui.theme.Sky40

/**
 * Remmina-style connection manager for SSH/SFTP (Linux/AWS EC2) and RDP (Windows/xrdp desktops).
 */
@Composable
fun ConnectionsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profiles by ConnectionStore.profiles.collectAsStateWithLifecycle()
    val sshState by SshSession.state.collectAsStateWithLifecycle()
    val rdpState by RdpSession.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    if (sshState !is SshSession.State.Idle) {
        SshTerminalScreen(
            state = sshState,
            onDisconnect = { SshSession.disconnect() },
            onReconnect = { profile -> SshSession.connect(profile) },
            modifier = modifier,
        )
        return
    }

    if (rdpState !is RdpSession.State.Idle) {
        RdpScreen(
            state = rdpState,
            onDisconnect = { RdpSession.disconnect() },
            onReconnect = { profile -> RdpSession.connect(profile) },
            modifier = modifier,
        )
        return
    }

    var editing by remember { mutableStateOf<ConnectionProfile?>(null) }
    var defaultProtocol by remember { mutableStateOf(RemoteProtocol.SSH) }
    var showEditor by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (profiles.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        editing = null
                        defaultProtocol = RemoteProtocol.SSH
                        showEditor = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add connection")
                }
            }
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 20.dp, top = 4.dp, bottom = 10.dp),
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
                    "Servers & Desktops",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (profiles.isEmpty()) {
                EmptyConnectionsHero(
                    onAddSsh = {
                        editing = null
                        defaultProtocol = RemoteProtocol.SSH
                        showEditor = true
                    },
                    onAddRdp = {
                        editing = null
                        defaultProtocol = RemoteProtocol.RDP
                        showEditor = true
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(profiles, key = { it.id }) { profile ->
                        ConnectionCard(
                            profile = profile,
                            onConnect = {
                                when (profile.protocol) {
                                    RemoteProtocol.SSH -> SshSession.connect(profile)
                                    RemoteProtocol.RDP -> RdpSession.connect(profile)
                                }
                            },
                            onEdit = {
                                editing = profile
                                defaultProtocol = profile.protocol
                                showEditor = true
                            },
                            onDelete = { ConnectionStore.delete(profile.id) },
                        )
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showEditor) {
        ConnectionEditorDialog(
            initial = editing,
            initialProtocol = defaultProtocol,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                ConnectionStore.save(saved)
                showEditor = false
            },
        )
    }
}

@Composable
private fun EmptyConnectionsHero(
    onAddSsh: () -> Unit,
    onAddRdp: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(HeroBrush)
                .padding(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Connect anywhere",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    "Save your Linux / AWS EC2 servers (SSH + SFTP) or Windows / Ubuntu desktops (RDP) for one-tap access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        CasterCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Quick add",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Button(
                    onClick = onAddSsh,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SSH / AWS Server")
                }
                OutlinedButton(
                    onClick = onAddRdp,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Remote Desktop (RDP)")
                }
            }
        }
    }
}

@Composable
private fun ConnectionCard(
    profile: ConnectionProfile,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isSsh = profile.protocol == RemoteProtocol.SSH
    val badgeColor = if (isSsh) Indigo40 else Sky40

    CasterCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onConnect),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = badgeColor.copy(alpha = 0.14f),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = profile.protocol.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = profile.summarySubtitle(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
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

@Composable
private fun ConnectionEditorDialog(
    initial: ConnectionProfile?,
    initialProtocol: RemoteProtocol,
    onDismiss: () -> Unit,
    onSave: (ConnectionProfile) -> Unit,
) {
    val context = LocalContext.current
    var protocol by remember { mutableStateOf(initial?.protocol ?: initialProtocol) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var customPort by remember {
        mutableStateOf(
            if (initial != null && initial.port != initial.protocol.defaultPort) {
                initial.port.toString()
            } else {
                ""
            },
        )
    }
    var username by remember { mutableStateOf(initial?.username ?: "") }
    var authMethod by remember { mutableStateOf(initial?.authMethod ?: AuthMethod.PASSWORD) }
    var password by remember { mutableStateOf(initial?.password ?: "") }
    var privateKeyPem by remember { mutableStateOf(initial?.privateKeyPem ?: "") }
    var passphrase by remember { mutableStateOf(initial?.passphrase ?: "") }
    var rdpDomain by remember { mutableStateOf(initial?.rdpDomain ?: "") }
    var showAdvanced by remember { mutableStateOf(false) }

    val pemPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    privateKeyPem = content
                    Toast.makeText(context, "Key loaded", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "Failed to read key file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Connection" else "Edit Connection") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    RemoteProtocol.entries.forEachIndexed { idx, p ->
                        SegmentedButton(
                            selected = protocol == p,
                            onClick = {
                                protocol = p
                                if (p == RemoteProtocol.RDP) authMethod = AuthMethod.PASSWORD
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, RemoteProtocol.entries.size),
                        ) {
                            Text(if (p == RemoteProtocol.SSH) "SSH" else "RDP")
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim() },
                    label = { Text("Server / PC IP or Hostname") },
                    placeholder = { Text(if (protocol == RemoteProtocol.RDP) "192.168.1.50" else "ec2-xx.compute.amazonaws.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(if (protocol == RemoteProtocol.SSH) "Username (e.g. ubuntu, ec2-user)" else "Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (protocol == RemoteProtocol.SSH) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AuthMethod.entries.forEachIndexed { idx, m ->
                            SegmentedButton(
                                selected = authMethod == m,
                                onClick = { authMethod = m },
                                shape = SegmentedButtonDefaults.itemShape(idx, AuthMethod.entries.size),
                            ) {
                                Text(if (m == AuthMethod.PASSWORD) "Password" else ".pem Key")
                            }
                        }
                    }
                }

                if (protocol == RemoteProtocol.RDP || authMethod == AuthMethod.PASSWORD) {
                    var passwordVisible by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { PasswordVisibilityToggle(passwordVisible) { passwordVisible = !passwordVisible } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedButton(
                        onClick = { pemPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (privateKeyPem.isBlank()) "Import .pem Key File" else ".pem Key Loaded (Tap to replace)")
                    }
                    var passphraseVisible by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Key Passphrase (optional)") },
                        visualTransformation = if (passphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { PasswordVisibilityToggle(passphraseVisible) { passphraseVisible = !passphraseVisible } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                TextButton(
                    onClick = { showAdvanced = !showAdvanced },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(if (showAdvanced) "Hide advanced" else "Advanced (port, domain)")
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = customPort,
                            onValueChange = { customPort = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Custom Port (default ${protocol.defaultPort})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (protocol == RemoteProtocol.RDP) {
                            OutlinedTextField(
                                value = rdpDomain,
                                onValueChange = { rdpDomain = it },
                                label = { Text("Windows Domain (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = host.isNotBlank(),
                onClick = {
                    val (cleanHost, inlinePort) = parseHostAndPort(host)
                    val resolvedPort = customPort.toIntOrNull()?.takeIf { it in 1..65535 }
                        ?: inlinePort
                        ?: protocol.defaultPort
                    onSave(
                        ConnectionProfile(
                            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                            name = name.trim(),
                            protocol = protocol,
                            host = cleanHost,
                            port = resolvedPort,
                            username = username.trim(),
                            authMethod = if (protocol == RemoteProtocol.RDP) AuthMethod.PASSWORD else authMethod,
                            password = password,
                            privateKeyPem = privateKeyPem,
                            passphrase = passphrase,
                            rdpDomain = rdpDomain.trim(),
                            lastConnectedMs = initial?.lastConnectedMs ?: 0L,
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun parseHostAndPort(raw: String): Pair<String, Int?> {
    val trimmed = raw.trim()
    if (trimmed.startsWith('[')) {
        val close = trimmed.indexOf(']')
        if (close > 1) {
            val ipv6 = trimmed.substring(1, close)
            val rest = trimmed.substring(close + 1)
            if (rest.startsWith(':')) {
                val maybePort = rest.substring(1).toIntOrNull()
                if (maybePort != null && maybePort in 1..65535) {
                    return ipv6 to maybePort
                }
            }
            return ipv6 to null
        }
    }
    val colon = trimmed.lastIndexOf(':')
    if (colon > 0 && colon < trimmed.length - 1 && trimmed.indexOf(':') == colon) {
        val maybePort = trimmed.substring(colon + 1).toIntOrNull()
        if (maybePort != null && maybePort in 1..65535) {
            return trimmed.substring(0, colon) to maybePort
        }
    }
    return trimmed to null
}
