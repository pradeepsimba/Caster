package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.remote.AuthMethod
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.RemoteProtocol

@Composable
internal fun ConnectionEditorDialog(
    initial: ConnectionProfile?,
    initialProtocol: RemoteProtocol,
    onDismiss: () -> Unit,
    onSave: (ConnectionProfile) -> Unit,
) {
    val context = LocalContext.current
    val protocol = initial?.protocol ?: initialProtocol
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
    var macAddress by remember { mutableStateOf(initial?.macAddress ?: "") }
    var useHttps by remember { mutableStateOf(initial?.useHttps ?: false) }
    var keyBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val pemPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    }
                }
                res.onSuccess { content ->
                    if (!content.isNullOrBlank()) {
                        privateKeyPem = content
                        Toast.makeText(context, "Key loaded", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    Toast.makeText(context, "Failed to read key file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New ${protocol.name} Connection" else "Edit ${protocol.name} Connection", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim() },
                    label = { Text("Server / PC IP or Hostname", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text(if (protocol == RemoteProtocol.RDP) "192.168.1.50" else "ec2-xx.compute.amazonaws.com", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(if (protocol == RemoteProtocol.SSH) "Username (e.g. ubuntu, ec2-user)" else "Username", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                Text(if (m == AuthMethod.PASSWORD) "Password" else ".pem Key", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (protocol != RemoteProtocol.SSH || authMethod == AuthMethod.PASSWORD) {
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
                        Text(if (privateKeyPem.isBlank()) "Import .pem Key File" else ".pem Key Loaded (Tap to replace)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (keyBusy) return@OutlinedButton
                                keyBusy = true
                                scope.launch {
                                    val kp = withContext(Dispatchers.Default) {
                                        mano.algo.caster.remote.SshKeyGen.generateRsa2048()
                                    }
                                    privateKeyPem = kp.privateKeyPem
                                    passphrase = ""
                                    keyBusy = false
                                    Toast.makeText(context, "Generated RSA-2048 keypair", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !keyBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text(if (keyBusy) "Generating…" else "Generate Key", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        if (privateKeyPem.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val pem = privateKeyPem
                                    val pass = passphrase
                                    scope.launch {
                                        val pub = withContext(Dispatchers.Default) {
                                            mano.algo.caster.remote.SshKeyGen.publicKeyFromPrivate(pem, pass)
                                        }
                                        if (pub != null) {
                                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("SSH Public Key", pub))
                                            Toast.makeText(context, "Public key copied", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Unlock or check key first", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Copy PubKey") }
                        }
                    }
                }

                if (protocol == RemoteProtocol.WEBDAV) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Use HTTPS", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useHttps, onCheckedChange = { useHttps = it })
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
                            macAddress = macAddress.trim(),
                            useHttps = useHttps,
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

internal fun parseHostAndPort(raw: String): Pair<String, Int?> {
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
