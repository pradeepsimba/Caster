package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.security.BackupManager
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ServerState
import mano.algo.caster.server.ShareSchedule
import mano.algo.caster.server.ShareSettings
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.ui.theme.AccentPreset
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.ThemePrefs

@Composable
fun SettingsScreen(
    state: ServerState,
    preferredPort: Int,
    onSavePort: (Int) -> Unit,
    preferredName: String,
    onSaveName: (String) -> Unit,
    shareExtras: Boolean,
    onShareExtras: (Boolean) -> Unit,
    autoStopMinutes: Int,
    onAutoStop: (Int) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    lockOn: Boolean,
    onSetPin: () -> Unit,
    onRemovePin: () -> Unit,
    onClearResume: () -> Unit,
    wifiOffer: Boolean,
    onWifiOffer: (Boolean) -> Unit,
    stopOnWifiLost: Boolean,
    onStopOnWifiLost: (Boolean) -> Unit,
    password: String,
    onSetPassword: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            background = SshStyle.Bg,
            surface = SshStyle.CardBg,
            surfaceContainerLow = SshStyle.CardBg,
            surfaceContainerHigh = SshStyle.ChipBg,
            surfaceContainerHighest = SshStyle.ChipBg,
            onSurface = SshStyle.TextPrimary,
            onSurfaceVariant = SshStyle.TextMuted,
            outline = SshStyle.CardBorder,
            outlineVariant = SshStyle.CardBorder,
            primary = SshStyle.Accent,
        ),
    ) {
        Column(
            modifier = modifier
                .background(SshStyle.Bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        // 1. TOP HERO: Web connection address & quick actions
        AddressHeroCard(state = state, onCopy = onCopy, onShare = onShare)

        // 2. PC REMOTE APP LINKS
        SectionHeader("PC Remote App Links")
        SettingsGroup {
            PcAppLinksSection()
        }

        // 3. SHARING & AUTOMATION
        SectionHeader("Sharing & Automation")
        SettingsGroup {
            SettingsSwitchRow(
                title = "Photos & Music",
                subtitle = "Share phone photos and music alongside videos",
                checked = shareExtras,
                onChange = onShareExtras,
            )

            SettingsDivider()

            AutoStopSection(
                currentMinutes = autoStopMinutes,
                onSelectMinutes = onAutoStop,
            )

            SettingsDivider()

            SettingsSwitchRow(
                title = "Offer to share on Wi-Fi",
                subtitle = "Show notification to start sharing upon joining Wi-Fi",
                checked = wifiOffer,
                onChange = onWifiOffer,
            )

            SettingsDivider()

            SettingsSwitchRow(
                title = "Auto-disconnect on Wi-Fi loss",
                subtitle = "Stop sharing if the connected Wi-Fi drops",
                checked = stopOnWifiLost,
                onChange = onStopOnWifiLost,
            )

            SettingsDivider()

            TrustedWifiRow()
            SettingsDivider()
            LocalHttpsRow()
            SettingsDivider()
            SharingHoursRow()
            SettingsDivider()
            TouchSpeedRow()
            SettingsDivider()
            IrSupportRow()
        }

        // 4. SECURITY & PRIVACY
        SectionHeader("Security & Privacy")
        SettingsGroup {
            AppLockRow(
                lockOn = lockOn,
                onSetPin = onSetPin,
                onRemovePin = onRemovePin,
            )

            val ctx = LocalContext.current
            val canBiometric = remember(ctx) { mano.algo.caster.security.PinLock.canUseBiometric(ctx) }
            if (lockOn) {
                var connectOnly by remember { mutableStateOf(mano.algo.caster.security.PinLock.isConnectOnly(ctx)) }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Lock Connect tab only",
                    subtitle = "Keep Share, Remote, and Tools open while protecting SSH/RDP",
                    checked = connectOnly,
                    onChange = {
                        connectOnly = it
                        mano.algo.caster.security.PinLock.setConnectOnly(ctx, it)
                    },
                )
            }

            if (lockOn && canBiometric) {
                var bioOn by remember { mutableStateOf(mano.algo.caster.security.PinLock.isBiometricEnabled(ctx)) }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Fingerprint / Face unlock",
                    subtitle = "Use biometrics instead of typing the PIN",
                    checked = bioOn,
                    onChange = {
                        bioOn = it
                        mano.algo.caster.security.PinLock.setBiometricEnabled(ctx, it)
                    },
                )
            }

            SettingsDivider()

            WebPasswordRow(
                password = password,
                onSetPassword = onSetPassword,
            )

            SettingsDivider()

            HistoryRow(
                onClearResume = onClearResume,
            )

            SettingsDivider()

            EncryptedBackupRow()

            SettingsDivider()

            AutoBackupScheduleRow()

            SettingsDivider()

            PanicDisconnectRow()
        }

        // 4b. APPEARANCE
        SectionHeader("Appearance")
        SettingsGroup {
            AppearanceRow()
        }

        // 5. NETWORK & SERVER
        SectionHeader("Network & Server")
        SettingsGroup {
            DeviceNameRow(
                state = state,
                preferredName = preferredName,
                onSaveName = onSaveName,
            )

            SettingsDivider()

            PortRow(
                state = state,
                preferredPort = preferredPort,
                onSavePort = onSavePort,
            )
        }

        // 6. SYSTEM & DIAGNOSTICS
        SectionHeader("System & About")
        SettingsGroup {
            AboutRow()
        }

        DiagnosticsCard()

        Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// STYLED SECTION COMPONENTS & CONTAINERS
// ---------------------------------------------------------------------------

@Composable
private fun PcAppLinksSection() {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val selection by ShareSettings.state.collectAsStateWithLifecycle()
    var winUrl by rememberSaveable(selection.pcAppWindowsUrl) { mutableStateOf(selection.pcAppWindowsUrl) }
    var linuxUrl by rememberSaveable(selection.pcAppLinuxUrl) { mutableStateOf(selection.pcAppLinuxUrl) }
    val hasSavedLinks = selection.pcAppWindowsUrl.isNotEmpty() || selection.pcAppLinuxUrl.isNotEmpty()
    var isEditing by rememberSaveable(hasSavedLinks) { mutableStateOf(!hasSavedLinks) }
    val changed = winUrl.trim() != selection.pcAppWindowsUrl || linuxUrl.trim() != selection.pcAppLinuxUrl

    fun saveLinks() {
        focus.clearFocus()
        if (!changed) {
            isEditing = winUrl.trim().isEmpty() && linuxUrl.trim().isEmpty()
            return
        }
        ShareSettings.setPcAppLinks(winUrl, linuxUrl)
        isEditing = winUrl.trim().isEmpty() && linuxUrl.trim().isEmpty()
        android.widget.Toast.makeText(context, "PC app links saved", android.widget.Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "Shared PC App Links",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Add download links for Windows (.exe) and Linux (.deb) to show them on the web page.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedTextField(
            value = winUrl,
            onValueChange = { winUrl = it },
            enabled = isEditing,
            label = { Text("Windows (.exe) link", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = { Text("https://…/Caster.exe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            shape = RoundedCornerShape(14.dp),
            colors = SshStyle.fieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = linuxUrl,
            onValueChange = { linuxUrl = it },
            enabled = isEditing,
            label = { Text("Linux (.deb) link", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = { Text("https://…/caster-pc-remote_1.0.0_all.deb", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = { saveLinks() },
            ),
            shape = RoundedCornerShape(14.dp),
            colors = SshStyle.fieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isEditing && hasSavedLinks) {
                OutlinedButton(
                    onClick = {
                        winUrl = ""
                        linuxUrl = ""
                        ShareSettings.setPcAppLinks("", "")
                        isEditing = true
                        focus.clearFocus()
                        android.widget.Toast.makeText(context, "PC app links cleared", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Clear")
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = { isEditing = true },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Edit")
                }
            } else {
                if (hasSavedLinks) {
                    OutlinedButton(
                        onClick = {
                            winUrl = selection.pcAppWindowsUrl
                            linuxUrl = selection.pcAppLinuxUrl
                            focus.clearFocus()
                            isEditing = false
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Cancel")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = ::saveLinks,
                    enabled = changed,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Save Links")
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = SshStyle.Accent,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SshStyle.CardBg,
        border = BorderStroke(1.dp, SshStyle.CardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = SshStyle.CardBorder,
    )
}

// ---------------------------------------------------------------------------
// 1. TOP HERO: ADDRESS CARD
// ---------------------------------------------------------------------------

@Composable
private fun AddressHeroCard(
    state: ServerState,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val isRunning = state is ServerState.Running
    val urls = if (isRunning) {
        val s = state as ServerState.Running
        if (s.hotspot) listOf(s.baseUrl) else listOfNotNull(s.nameUrl, s.baseUrl)
    } else emptyList()

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SshStyle.CardBg,
        border = BorderStroke(
            width = if (isRunning) 1.5.dp else 1.dp,
            color = if (isRunning) SshStyle.Accent.copy(alpha = 0.6f) else SshStyle.CardBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(if (isRunning) LiveGreen else MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Text(
                        text = if (isRunning) "SERVER ACTIVE" else "SERVER IDLE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = if (isRunning) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isRunning && (state as ServerState.Running).hotspot) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            "Hotspot",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            if (!isRunning) {
                Text(
                    text = "Start sharing from the home screen to access your media link for TV or computer browsers.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Browser Access Link",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    SelectionContainer {
                        Text(
                            text = urls.last(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (urls.size > 1) {
                        Text(
                            text = "Or local name: ${urls.first()}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onCopy(urls.last()) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Copy Address")
                    }
                    FilledTonalButton(
                        onClick = { onShare(urls.last()) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Share Link")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. SHARING & AUTOMATION ROWS
// ---------------------------------------------------------------------------

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SshStyle.TextMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AutoStopSection(
    currentMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Auto-Stop Timer", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Stop sharing after selected duration to preserve battery",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val options = remember { listOf(0 to "Off", 30 to "30 min", 60 to "1 hour", 120 to "2 hours", 240 to "4 hours") }
            options.forEach { (minutes, label) ->
                val selected = currentMinutes == minutes
                FilterChip(
                    selected = selected,
                    onClick = { onSelectMinutes(minutes) },
                    label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. SECURITY & PRIVACY ROWS
// ---------------------------------------------------------------------------

@Composable
private fun AppLockRow(
    lockOn: Boolean,
    onSetPin: () -> Unit,
    onRemovePin: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("App Lock PIN", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (lockOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        if (lockOn) "Active" else "Disabled",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lockOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                if (lockOn) "Requires PIN to open Caster" else "Protect app settings and sharing with a PIN",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onSetPin,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (lockOn) "Change PIN" else "Set PIN", maxLines = 1, softWrap = false)
            }
            if (lockOn) {
                TextButton(onClick = onRemovePin) {
                    Text("Remove", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun TrustedWifiRow() {
    val shareState by mano.algo.caster.server.ShareSettings.state.collectAsStateWithLifecycle()
    val currentText = remember(shareState.trustedWifiSsids) { shareState.trustedWifiSsids.joinToString(", ") }
    var text by rememberSaveable(currentText) { mutableStateOf(currentText) }
    val changed = text.trim() != currentText
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Trusted Wi-Fi auto-start", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "Comma-separated Wi-Fi names (SSIDs) where sharing starts automatically",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("HomeWiFi, Studio5G", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = SshStyle.fieldColors(),
                modifier = Modifier.weight(1f),
            )
            if (changed) {
                OutlinedButton(
                    onClick = {
                        val ssids = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                        mano.algo.caster.server.ShareSettings.setTrustedWifiSsids(ssids)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save") }
            }
        }
    }
}

@Composable
private fun LocalHttpsRow() {
    val shareState by ShareSettings.state.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Local HTTPS (self-signed)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Enables browser clipboard & wake-lock APIs; restart sharing to apply. Chromecast/DLNA require HTTP.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = shareState.useHttps,
            onCheckedChange = { ShareSettings.setUseHttps(it) },
        )
    }
}

@Composable
private fun WebPasswordRow(
    password: String,
    onSetPassword: (String) -> Unit,
) {
    var passwordText by rememberSaveable(password) { mutableStateOf(password) }
    val passwordChanged = passwordText != password
    val focus = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Web Access Password", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (password.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            "Protected",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                if (password.isEmpty()) "Allow any screen on Wi-Fi to request pairing, or set a password to gate pairing."
                else "Screens must enter this password before they can pair.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        var passwordVisible by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = passwordText,
            onValueChange = { passwordText = it.take(50) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { PasswordVisibilityToggle(passwordVisible) { passwordVisible = !passwordVisible } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (passwordChanged) {
                    onSetPassword(passwordText)
                    focus.clearFocus()
                }
            }),
            shape = RoundedCornerShape(14.dp),
            colors = SshStyle.fieldColors(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    onSetPassword(passwordText)
                    focus.clearFocus()
                },
                enabled = passwordChanged,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (password.isEmpty()) "Set Password" else "Update", maxLines = 1, softWrap = false)
            }

            if (password.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        passwordText = ""
                        onSetPassword("")
                        focus.clearFocus()
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Clear", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    onClearResume: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Resume Positions", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Clear saved playback timestamps (Watch History is in Tools)",
                style = MaterialTheme.typography.bodySmall,
                color = SshStyle.TextMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(
            onClick = onClearResume,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SshStyle.CardBorder),
        ) {
            Text("Clear", color = SshStyle.TextPrimary)
        }
    }
}

// ---------------------------------------------------------------------------
// 4. NETWORK & ADVANCED ROWS
// ---------------------------------------------------------------------------

@Composable
private fun InfoHintButton(
    title: String,
    techDetails: String,
) {
    var open by remember { mutableStateOf(false) }
    TextButton(
        onClick = { open = true },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        modifier = Modifier.size(26.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = SshStyle.ChipBg,
            border = BorderStroke(1.dp, SshStyle.CardBorder),
            modifier = Modifier.size(20.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "i",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SshStyle.Accent,
                )
            }
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text(techDetails, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text("Got it") }
            },
        )
    }
}

@Composable
private fun SharingHoursRow() {
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { ShareSchedule.init(context) }
    val cfg by ShareSchedule.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column {
                    Text(
                        "Sharing hours",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (cfg.enabled) {
                            "Active %02d:%02d – %02d:%02d".format(cfg.startHour, cfg.startMinute, cfg.endHour, cfg.endMinute)
                        } else {
                            "Always allow sharing"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SshStyle.TextMuted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                InfoHintButton(
                    title = "Sharing hours (technical info)",
                    techDetails = "Uses ShareSchedule.isWithinWindow(nowMin, startMin, endMin) with support for same-day and overnight midnight wrap-around ranges. Stored locally in caster_share_schedule.xml (excluded from Android backup).",
                )
            }
            Switch(
                checked = cfg.enabled,
                onCheckedChange = { ShareSchedule.save(context, cfg.copy(enabled = it)) },
            )
        }
        if (cfg.enabled) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "Evening" to (18 to 23),
                    "Daytime" to (9 to 18),
                    "Night" to (22 to 6),
                ).forEach { (label, range) ->
                    val selected = cfg.startHour == range.first && cfg.endHour == range.second
                    FilterChip(
                        selected = selected,
                        onClick = {
                            ShareSchedule.save(
                                context,
                                cfg.copy(startHour = range.first, startMinute = 0, endHour = range.second, endMinute = 0),
                            )
                        },
                        label = { Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TouchSpeedRow() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("caster_touch", android.content.Context.MODE_PRIVATE) }
    var level by remember { androidx.compose.runtime.mutableIntStateOf(prefs.getInt("speed_level", 1)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Touch speed",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    when (level) {
                        0 -> "Slow and precise"
                        2 -> "Fast cursor movement"
                        else -> "Balanced default"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SshStyle.TextMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            InfoHintButton(
                title = "Touch speed (technical info)",
                techDetails = "Adjusts pointer delta sensitivity preference saved in caster_touch.xml (0 = 0.7x, 1 = 1.0x, 2 = 1.5x). Excluded from Android backup.",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Slow", 1 to "Normal", 2 to "Fast").forEach { (idx, label) ->
                FilterChip(
                    selected = level == idx,
                    onClick = {
                        level = idx
                        prefs.edit().putInt("speed_level", idx).apply()
                    },
                    label = { Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}

@Composable
private fun IrSupportRow() {
    val context = LocalContext.current
    val hasIr = remember(context) { mano.algo.caster.tv.IrBlaster.hasEmitter(context) }
    var showPad by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Classic TV remote",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (hasIr) "Ready — this phone has an infrared sensor" else "Not available on this phone",
                style = MaterialTheme.typography.bodySmall,
                color = SshStyle.TextMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasIr) {
            OutlinedButton(
                onClick = { showPad = true },
                shape = RoundedCornerShape(10.dp),
            ) { Text("Remote pad", fontSize = 12.sp) }
        }
        InfoHintButton(
            title = "Classic TV remote (technical info)",
            techDetails = "Uses Android ConsumerIrManager via IrBlaster.kt to detect hardware IR emitters and transmit 38 kHz NEC-style pulse patterns for non-smart TVs.",
        )
    }

    if (showPad) {
        val necHeader = intArrayOf(9000, 4500)
        fun sendDemoIr(tag: String, pulse: IntArray) {
            val ok = mano.algo.caster.tv.IrBlaster.transmit(context, 38_000, necHeader + pulse)
            Toast.makeText(context, if (ok) "Sent $tag" else "IR send failed", Toast.LENGTH_SHORT).show()
        }
        AlertDialog(
            onDismissRequest = { showPad = false },
            title = { Text("Classic TV remote", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = { sendDemoIr("Power", intArrayOf(560, 560, 560, 1690)) }, modifier = Modifier.weight(1f)) { Text("Power") }
                        OutlinedButton(onClick = { sendDemoIr("Mute", intArrayOf(560, 1690, 560, 560)) }, modifier = Modifier.weight(1f)) { Text("Mute") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { sendDemoIr("Vol +", intArrayOf(560, 560, 560, 560)) }, modifier = Modifier.weight(1f)) { Text("Vol +") }
                        OutlinedButton(onClick = { sendDemoIr("Ch +", intArrayOf(560, 1690, 560, 1690)) }, modifier = Modifier.weight(1f)) { Text("Ch +") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { sendDemoIr("Vol −", intArrayOf(560, 560, 1690, 560)) }, modifier = Modifier.weight(1f)) { Text("Vol −") }
                        OutlinedButton(onClick = { sendDemoIr("Ch −", intArrayOf(560, 1690, 1690, 560)) }, modifier = Modifier.weight(1f)) { Text("Ch −") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPad = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun AutoBackupScheduleRow() {
    val context = LocalContext.current
    var days by remember { androidx.compose.runtime.mutableIntStateOf(mano.algo.caster.security.AutoBackupReceiver.intervalDays(context)) }
    var lastMs by remember { androidx.compose.runtime.mutableLongStateOf(mano.algo.caster.security.AutoBackupReceiver.lastBackupMs(context)) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Auto backup",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    buildString {
                        append(
                            when (days) {
                                1 -> "Save settings every day"
                                7 -> "Save settings every week"
                                else -> "Off (manual backup only)"
                            },
                        )
                        if (lastMs > 0L) append(" · Saved recently")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SshStyle.TextMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            InfoHintButton(
                title = "Auto backup (technical info)",
                techDetails = "Uses AlarmManager.setInexactRepeating with AutoBackupReceiver to write an AES-256-GCM encrypted snapshot (caster_auto_backup.enc) via BackupManager into app-private storage.",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Off", 1 to "Daily", 7 to "Weekly").forEach { (d, label) ->
                FilterChip(
                    selected = days == d,
                    onClick = {
                        days = d
                        mano.algo.caster.security.AutoBackupReceiver.schedule(context, d)
                    },
                    label = { Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
            TextButton(onClick = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        mano.algo.caster.security.AutoBackupReceiver.runBackupNow(context)
                    }
                    if (ok) {
                        lastMs = mano.algo.caster.security.AutoBackupReceiver.lastBackupMs(context)
                        Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Backup failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }) { Text("Run now", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun PanicDisconnectRow() {
    val context = LocalContext.current
    var showConfirm by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Disconnect all",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                "Revoke all paired screens, stop sharing, and disconnect TV remote.",
                style = MaterialTheme.typography.bodySmall,
                color = SshStyle.TextMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(
            onClick = { showConfirm = true },
            shape = RoundedCornerShape(10.dp),
        ) {
            Text("Stop all", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Disconnect everything?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Text("This revokes every active web session, stops the sharing server, and disconnects any active TV remote link.")
            },
            confirmButton = {
                Button(onClick = {
                    showConfirm = false
                    PairingManager.revokeAll()
                    TvRemote.disconnect()
                    MediaServerService.stop(context)
                    Toast.makeText(context, "All sessions disconnected", Toast.LENGTH_SHORT).show()
                }) { Text("Disconnect all") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AppearanceRow() {
    val context = LocalContext.current
    val themeConfig by ThemePrefs.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "AMOLED true black",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Use pure #000000 dark backgrounds to save OLED battery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SshStyle.TextMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = themeConfig.amoledBlack,
                onCheckedChange = { ThemePrefs.setAmoledBlack(context, it) },
            )
        }
        Text(
            "Accent color",
            style = MaterialTheme.typography.labelMedium,
            color = SshStyle.TextMuted,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AccentPreset.entries.forEach { preset ->
                FilterChip(
                    selected = themeConfig.accent == preset,
                    onClick = { ThemePrefs.setAccent(context, preset) },
                    label = { Text(preset.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = preset.darkContainer,
                        selectedLabelColor = preset.darkPrimary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DeviceNameRow(
    state: ServerState,
    preferredName: String,
    onSaveName: (String) -> Unit,
) {
    var text by rememberSaveable(preferredName) { mutableStateOf(preferredName) }
    val valid = ShareSettings.isValidHostname(text)
    val changed = text != preferredName
    val focus = LocalFocusManager.current

    val error = when {
        text.isEmpty() -> "Enter a name"
        text.startsWith('-') || text.endsWith('-') -> "Can't start or end with a hyphen"
        !valid -> "Letters, numbers and hyphens only"
        else -> null
    }

    fun apply() {
        if (valid && changed) {
            onSaveName(text)
            focus.clearFocus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Device Hostname", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Announced as http://$preferredName.local on local networks (Android 16+)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    text = input.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }.take(32)
                },
                modifier = Modifier.weight(1f),
                label = { Text("Name") },
                suffix = { Text(".local") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { apply() }),
                shape = RoundedCornerShape(14.dp),
                colors = SshStyle.fieldColors(),
            )

            Button(
                onClick = ::apply,
                enabled = valid && changed,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Apply")
            }

            if (preferredName != ShareSettings.DEFAULT_HOSTNAME || text != ShareSettings.DEFAULT_HOSTNAME) {
                TextButton(onClick = {
                    text = ShareSettings.DEFAULT_HOSTNAME
                    onSaveName(ShareSettings.DEFAULT_HOSTNAME)
                    focus.clearFocus()
                }) {
                    Text("Reset")
                }
            }
        }
    }
}

@Composable
private fun PortRow(
    state: ServerState,
    preferredPort: Int,
    onSavePort: (Int) -> Unit,
) {
    var text by rememberSaveable(preferredPort) { mutableStateOf(preferredPort.toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && ShareSettings.isValidPort(parsed)
    val changed = parsed != preferredPort
    val focus = LocalFocusManager.current

    val error = when {
        text.isEmpty() -> "Enter port"
        parsed == null -> "Digits only"
        parsed < ShareSettings.MIN_PORT -> "Min ${ShareSettings.MIN_PORT}"
        parsed > ShareSettings.MAX_PORT -> "Max ${ShareSettings.MAX_PORT}"
        else -> null
    }

    fun apply() {
        if (valid && changed) {
            onSavePort(parsed!!)
            focus.clearFocus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Listening Port", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            val portStatus = when (state) {
                is ServerState.Running -> if (state.portChanged) "Port ${state.requestedPort} busy; using :${state.port}" else "Listening on :${state.port}"
                else -> "Default :${ShareSettings.DEFAULT_PORT}. Auto-adjusts if occupied."
            }
            Text(
                portStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(5) },
                modifier = Modifier.weight(1f),
                label = { Text("Port") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { apply() }),
                shape = RoundedCornerShape(14.dp),
                colors = SshStyle.fieldColors(),
            )

            Button(
                onClick = ::apply,
                enabled = valid && changed,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Apply")
            }

            if (preferredPort != ShareSettings.DEFAULT_PORT || text != ShareSettings.DEFAULT_PORT.toString()) {
                TextButton(onClick = {
                    text = ShareSettings.DEFAULT_PORT.toString()
                    onSavePort(ShareSettings.DEFAULT_PORT)
                    focus.clearFocus()
                }) {
                    Text("Reset")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. SYSTEM & ABOUT ROWS
// ---------------------------------------------------------------------------

@Composable
private fun AboutRow() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Caster Local Media Server", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    "v1.0",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            "Caster streams media exclusively across your local Wi-Fi network. No cloud, no tracking, and no external relay servers.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EncryptedBackupRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) } // "export" or "import"
    var passphrase by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var pendingImportText by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val pass = passphrase
        passphrase = ""
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bundle = BackupManager.exportBundle(ctx, pass)
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bundle.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to write file")
                }
            }
            Toast.makeText(
                ctx,
                res.fold(
                    onSuccess = { "Encrypted backup saved" },
                    onFailure = { it.message ?: "Export failed" },
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                Toast.makeText(ctx, "Could not read backup file", Toast.LENGTH_SHORT).show()
            } else {
                pendingImportText = text
                pendingMode = "import"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Encrypted config backup", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "Export or restore saved connections, SSH snippets, automations, and TV macros with a passphrase.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    passphrase = ""
                    pendingMode = "export"
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Export")
            }
            FilledTonalButton(
                onClick = {
                    passphrase = ""
                    importLauncher.launch(arrayOf("*/*"))
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Restore")
            }
        }
    }

    if (pendingMode != null) {
        val isExport = pendingMode == "export"
        AlertDialog(
            onDismissRequest = {
                pendingMode = null
                pendingImportText = null
                passphrase = ""
            },
            title = { Text(if (isExport) "Encrypt Backup" else "Decrypt & Restore", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase (min 4 chars)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = passphrase.length >= 4,
                    onClick = {
                        val mode = pendingMode
                        val importText = pendingImportText
                        val pass = passphrase
                        pendingMode = null
                        pendingImportText = null
                        if (mode == "export") {
                            exportLauncher.launch("caster-backup.cstr")
                            passphrase = pass
                        } else if (mode == "import" && importText != null) {
                            passphrase = ""
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching { BackupManager.importBundle(ctx, importText, pass) }
                                }
                                Toast.makeText(
                                    ctx,
                                    res.fold(
                                        onSuccess = { s ->
                                            "Restored ${s.connections} connections, ${s.snippets} snippets, ${s.automations} scenes, ${s.tvMacros} macros"
                                        },
                                        onFailure = { "Restore failed: wrong passphrase or invalid file" },
                                    ),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    },
                ) {
                    Text(if (isExport) "Choose File" else "Restore", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingMode = null
                    pendingImportText = null
                    passphrase = ""
                }) {
                    Text("Cancel")
                }
            },
        )
    }
}
