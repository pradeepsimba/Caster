package mano.algo.caster.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import mano.algo.caster.remote.BluetoothHidController
import mano.algo.caster.remote.BondedBtDevice
import mano.algo.caster.remote.HidReports
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcWifiDongleController
import mano.algo.caster.remote.PcWifiFileBridge
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.ServerState
import mano.algo.caster.ui.theme.Indigo40
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.WebDavCyan
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val KEY_F = 0x09

/**
 * Bluetooth HID Combo Mouse, Keyboard & Layout-Based Media Console.
 * Pairs directly with any Windows, macOS, or Linux computer over Bluetooth — no PC app required.
 */
@Composable
fun PcTouchpadScreen(
    modeSwitcher: (@Composable () -> Unit)? = null,
    onOverlayOpenChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val btState by BluetoothHidController.state.collectAsStateWithLifecycle()
    val remoteMode by PcRemoteController.mode.collectAsStateWithLifecycle()
    val wifiFileState by PcWifiFileBridge.state.collectAsStateWithLifecycle()
    val dongleState by PcWifiDongleController.state.collectAsStateWithLifecycle()
    val serverState by MediaServerService.state.collectAsStateWithLifecycle()
    var textToType by remember { mutableStateOf("") }
    var touchpadOpen by rememberSaveable { mutableStateOf(true) }
    var showBtEnableDialog by remember { mutableStateOf(false) }
    var showDongleIpDialog by remember { mutableStateOf(false) }
    var showFileDownloadDialog by remember { mutableStateOf(false) }
    var showFileDisconnectDialog by remember { mutableStateOf(false) }
    var pcRemoteMinimized by rememberSaveable { mutableStateOf(false) }
    var autoOpenedRemote by rememberSaveable { mutableStateOf(false) }
    var dongleIpInput by remember { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        BluetoothHidController.init(context)
        PcWifiDongleController.init(context)
    }

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        BluetoothHidController.init(context)
    }
    val btEnableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        BluetoothHidController.init(context)
    }

    val isConnected = when (remoteMode) {
        PcRemoteController.Mode.BLUETOOTH -> btState is BluetoothHidController.State.Connected
        PcRemoteController.Mode.WIFI_FILE -> wifiFileState is PcWifiFileBridge.State.Connected
        PcRemoteController.Mode.WIFI_DONGLE -> dongleState is PcWifiDongleController.State.Connected
    }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            if (!autoOpenedRemote) {
                pcRemoteMinimized = false
                autoOpenedRemote = true
            }
        } else {
            autoOpenedRemote = false
        }
    }
    LaunchedEffect(isConnected, pcRemoteMinimized) {
        onOverlayOpenChange(isConnected && !pcRemoteMinimized)
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Base layer: always keeps the PC Remote connection page visible underneath
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (modeSwitcher != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    modeSwitcher.invoke()
                }
            }

            // SSH-style Hero Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Indigo40, WebDavCyan)))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "PC Remote",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        "Control your computer's mouse, keyboard, and media over Bluetooth or Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }

            Text(
                "CONNECT OPTIONS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = scheme.primary,
            )

            // 1. Bluetooth HID Card
            val btConnected = remoteMode == PcRemoteController.Mode.BLUETOOTH && btState is BluetoothHidController.State.Connected
            Surface(
                onClick = {
                    PcRemoteController.setMode(PcRemoteController.Mode.BLUETOOTH)
                    if (btConnected) {
                        pcRemoteMinimized = false
                    } else {
                        when (btState) {
                            BluetoothHidController.State.NeedsPermission -> {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermLauncher.launch(
                                        arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE),
                                    )
                                }
                            }
                            BluetoothHidController.State.BluetoothOff -> showBtEnableDialog = true
                            is BluetoothHidController.State.Ready -> BluetoothHidController.refreshDevices()
                            else -> BluetoothHidController.init(context)
                        }
                    }
                },
                shape = RoundedCornerShape(18.dp),
                color = if (btConnected) LiveGreen.copy(alpha = 0.12f) else scheme.surfaceContainerHigh,
                border = BorderStroke(
                    if (btConnected) 1.5.dp else 1.dp,
                    if (btConnected) LiveGreen.copy(alpha = 0.65f)
                    else if (remoteMode == PcRemoteController.Mode.BLUETOOTH) scheme.primary.copy(alpha = 0.55f)
                    else scheme.outlineVariant.copy(alpha = 0.45f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(BluetoothModeIcon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bluetooth HID", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val btSub = when (val st = btState) {
                                BluetoothHidController.State.Unsupported -> "Not supported on this phone"
                                BluetoothHidController.State.NeedsPermission -> "Tap to allow Bluetooth permission"
                                BluetoothHidController.State.BluetoothOff -> "Tap to turn on Bluetooth"
                                BluetoothHidController.State.Registering -> "Starting HID…"
                                is BluetoothHidController.State.Ready ->
                                    if (st.paired.isEmpty()) "Pair a PC to connect" else "Select a paired PC below"
                                is BluetoothHidController.State.Connecting -> "Connecting to ${st.device.name}…"
                                is BluetoothHidController.State.Connected -> "${st.device.name} · Connected (Tap to open)"
                                is BluetoothHidController.State.Error -> st.message
                            }
                            Text(btSub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (btState is BluetoothHidController.State.Ready) {
                        val st = btState as BluetoothHidController.State.Ready
                        BtDeviceRow(
                            paired = st.paired,
                            onConnect = {
                                PcRemoteController.setMode(PcRemoteController.Mode.BLUETOOTH)
                                BluetoothHidController.connect(it.address)
                            },
                            onPairNew = {
                                runCatching {
                                    context.startActivity(
                                        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                                            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120),
                                    )
                                }.onFailure {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                }
                            },
                        )
                    }
                }
            }

            // 2. Wi-Fi Receiver File Card
            val fileConnected = remoteMode == PcRemoteController.Mode.WIFI_FILE && wifiFileState is PcWifiFileBridge.State.Connected
            Surface(
                onClick = {
                    PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                    if (fileConnected) {
                        pcRemoteMinimized = false
                    } else {
                        if (serverState !is ServerState.Running) {
                            MediaServerService.start(context)
                        }
                        if (!PcWifiFileBridge.tryReconnect()) {
                            Toast.makeText(context, "Run the receiver file on your PC", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                shape = RoundedCornerShape(18.dp),
                color = if (fileConnected) LiveGreen.copy(alpha = 0.12f) else scheme.surfaceContainerHigh,
                border = BorderStroke(
                    if (fileConnected) 1.5.dp else 1.dp,
                    if (fileConnected) LiveGreen.copy(alpha = 0.65f)
                    else if (remoteMode == PcRemoteController.Mode.WIFI_FILE) scheme.primary.copy(alpha = 0.55f)
                    else scheme.outlineVariant.copy(alpha = 0.45f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(FileReceiverIcon, contentDescription = null, tint = WebDavCyan, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wi-Fi Receiver (.sh / .bat)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        val fileSub = when (val st = wifiFileState) {
                            is PcWifiFileBridge.State.WaitingForPc ->
                                if (serverState !is ServerState.Running) "Starting server…"
                                else if (st.receiverRunning) "Receiver running — tap Reconnect"
                                else "Run file on PC to connect"
                            is PcWifiFileBridge.State.Connected -> "${st.pcName} · Tap to open remote"
                        }
                        Text(fileSub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    when (val st = wifiFileState) {
                        is PcWifiFileBridge.State.Connected -> {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = LiveGreen.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.5f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    StatusDot(color = LiveGreen, pulsing = true)
                                    Text(
                                        "Connected",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LiveGreen,
                                    )
                                }
                            }
                        }
                        is PcWifiFileBridge.State.WaitingForPc -> {
                            if (st.receiverRunning) {
                                Button(
                                    onClick = {
                                        PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                        PcWifiFileBridge.tryReconnect()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Reconnect")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                        if (serverState !is ServerState.Running) {
                                            MediaServerService.start(context)
                                        }
                                        showFileDownloadDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Get File")
                                }
                            }
                        }
                    }
                }
            }

            // 3. Wi-Fi USB Dongle Card
            val dongleConnected = remoteMode == PcRemoteController.Mode.WIFI_DONGLE && dongleState is PcWifiDongleController.State.Connected
            Surface(
                onClick = {
                    PcRemoteController.setMode(PcRemoteController.Mode.WIFI_DONGLE)
                    if (dongleConnected) {
                        pcRemoteMinimized = false
                    } else {
                        PcWifiDongleController.init(context)
                        if (dongleState is PcWifiDongleController.State.Unconfigured) {
                            PcWifiDongleController.discover(context)
                        }
                    }
                },
                shape = RoundedCornerShape(18.dp),
                color = if (dongleConnected) LiveGreen.copy(alpha = 0.12f) else scheme.surfaceContainerHigh,
                border = BorderStroke(
                    if (dongleConnected) 1.5.dp else 1.dp,
                    if (dongleConnected) LiveGreen.copy(alpha = 0.65f)
                    else if (remoteMode == PcRemoteController.Mode.WIFI_DONGLE) scheme.primary.copy(alpha = 0.55f)
                    else scheme.outlineVariant.copy(alpha = 0.45f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(PlugDongleIcon, contentDescription = null, tint = Indigo40, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi USB Dongle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val dSub = when (val st = dongleState) {
                                PcWifiDongleController.State.Unconfigured -> "ESP32-S3 / Pico W over Wi-Fi"
                                PcWifiDongleController.State.Searching -> "Searching for dongle…"
                                is PcWifiDongleController.State.Connected -> "${st.host} · Connected (Tap to open)"
                                is PcWifiDongleController.State.Error -> st.message
                            }
                            Text(dSub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    if (dongleConnected) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = LiveGreen.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                StatusDot(color = LiveGreen, pulsing = true)
                                Text("Connected", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = LiveGreen)
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(
                                onClick = {
                                    PcRemoteController.setMode(PcRemoteController.Mode.WIFI_DONGLE)
                                    PcWifiDongleController.discover(context)
                                },
                                label = { Text("Scan Dongle") },
                            )
                            OutlinedButton(
                                onClick = {
                                    PcRemoteController.setMode(PcRemoteController.Mode.WIFI_DONGLE)
                                    showDongleIpDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Enter IP")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(64.dp))
        }

        // Floating LG ThinQ-style PC Remote overlay when connected
        AnimatedVisibility(
            visible = isConnected && !pcRemoteMinimized,
            enter = fadeIn(androidx.compose.animation.core.tween(180)) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(androidx.compose.animation.core.tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier.matchParentSize(),
        ) {
            val dragAnim = remember { androidx.compose.animation.core.Animatable(0f) }
            val dragScope = rememberCoroutineScope()
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable { pcRemoteMinimized = true },
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .graphicsLayer { translationY = dragAnim.value.coerceAtLeast(0f) },
                    shape = RoundedCornerShape(32.dp),
                    color = scheme.surfaceContainerHigh,
                    shadowElevation = 20.dp,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Drag handle + header with smooth pull-down-to-hide gesture
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragEnd = {
                                            if (dragAnim.value > 80f) {
                                                pcRemoteMinimized = true
                                            } else {
                                                dragScope.launch { dragAnim.animateTo(0f, androidx.compose.animation.core.spring()) }
                                            }
                                        },
                                        onDragCancel = {
                                            dragScope.launch { dragAnim.animateTo(0f, androidx.compose.animation.core.spring()) }
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragScope.launch { dragAnim.snapTo((dragAnim.value + dragAmount).coerceAtLeast(0f)) }
                                        },
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(scheme.onSurfaceVariant.copy(alpha = 0.35f)),
                            )

        // Floating Remote Header: [Disconnect]   [PC Name]   [Shortcuts/Settings]
        var showPcShortcuts by rememberSaveable { mutableStateOf(false) }
        val connectedName = when (remoteMode) {
            PcRemoteController.Mode.BLUETOOTH -> (btState as? BluetoothHidController.State.Connected)?.device?.name ?: "PC"
            PcRemoteController.Mode.WIFI_FILE -> (wifiFileState as? PcWifiFileBridge.State.Connected)?.pcName ?: "PC"
            PcRemoteController.Mode.WIFI_DONGLE -> (dongleState as? PcWifiDongleController.State.Connected)?.host ?: "Dongle"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                onClick = {
                    when (remoteMode) {
                        PcRemoteController.Mode.BLUETOOTH -> BluetoothHidController.disconnect()
                        PcRemoteController.Mode.WIFI_FILE -> showFileDisconnectDialog = true
                        PcRemoteController.Mode.WIFI_DONGLE -> PcWifiDongleController.disconnect()
                    }
                },
                shape = CircleShape,
                color = Color(0xFFE53935),
                contentColor = Color.White,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(PlugDongleIcon, contentDescription = "Disconnect", modifier = Modifier.size(18.dp))
                }
            }

            Surface(
                onClick = {
                    if (remoteMode == PcRemoteController.Mode.WIFI_FILE) {
                        showFileDisconnectDialog = true
                    }
                },
                shape = RoundedCornerShape(50),
                color = scheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.45f)),
                modifier = Modifier.height(36.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusDot(color = LiveGreen, pulsing = true)
                    Text(
                        connectedName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                onClick = { showPcShortcuts = !showPcShortcuts },
                shape = CircleShape,
                color = if (showPcShortcuts) scheme.primaryContainer else scheme.surfaceContainerHighest,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Toggle shortcuts",
                        tint = if (showPcShortcuts) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
                        }

        // 2. Layout-Based Media Control Console (Transport + Seek + Volume)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // TV Media Remote Style: Vertical Volume Pill | [Play/Pause + Skip << / >>]
                Row(
                    modifier = Modifier.fillMaxWidth().height(148.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Vertical Volume Pill (Vol + | Mute | Vol -)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.surfaceContainerHighest.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier.width(86.dp).fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        PcRemoteController.sendMediaKey(HidReports.MEDIA_VOL_UP)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(MediaVolUpIcon, contentDescription = "Volume up", modifier = Modifier.size(22.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.75f)
                                    .fillMaxWidth()
                                    .background(scheme.secondaryContainer.copy(alpha = 0.45f))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        PcRemoteController.sendMediaKey(HidReports.MEDIA_MUTE)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    MediaMuteIcon,
                                    contentDescription = "Mute",
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        PcRemoteController.sendMediaKey(HidReports.MEDIA_VOL_DOWN)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(MediaVolDownIcon, contentDescription = "Volume down", modifier = Modifier.size(22.dp))
                            }
                        }
                    }

                    // Right: Top Play/Pause pill + Bottom Skip (<< | >>) pill
                    Column(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(Brush.linearGradient(listOf(Indigo40, WebDavCyan))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    PcRemoteController.sendMediaKey(HidReports.MEDIA_PLAY_PAUSE)
                                },
                                shape = RoundedCornerShape(22.dp),
                                color = Color.Transparent,
                                contentColor = Color.White,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Play / Pause",
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = scheme.surfaceContainerHighest.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            PcRemoteController.sendKey(0, HidReports.KEY_LEFT)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(MediaRewindIcon, contentDescription = "Skip back", modifier = Modifier.size(26.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            PcRemoteController.sendKey(0, HidReports.KEY_RIGHT)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(MediaFastForwardIcon, contentDescription = "Skip forward", modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Collapsible Precision Trackpad Dropdown (collapsed by default)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { touchpadOpen = !touchpadOpen }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Touchpad",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (touchpadOpen) "1-finger move · 2-finger scroll · 3-finger nav" else "Tap to open trackpad & mouse buttons",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = if (touchpadOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (touchpadOpen) "Hide Touchpad" else "Show Touchpad",
                        tint = scheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(
                    visible = touchpadOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(
                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(scheme.surfaceContainer, scheme.surfaceContainerHighest),
                                    ),
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        var trackId = down.id
                                        var last = down.position
                                        var startPos = down.position
                                        var moved = false
                                        var maxPointers = 1
                                        var accumX = 0f
                                        var accumY = 0f
                                        var scrollAccumX = 0f
                                        var scrollAccumY = 0f
                                        var threeX = 0f
                                        var threeY = 0f
                                        var threeTriggered = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val active = event.changes.filter { it.pressed }
                                            if (active.isEmpty()) {
                                                if (!moved) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    PcRemoteController.sendMouseClick(if (maxPointers >= 2) 2 else 1)
                                                }
                                                break
                                            }
                                            if (active.size > maxPointers) {
                                                maxPointers = active.size
                                                if (maxPointers >= 3) {
                                                    scrollAccumX = 0f
                                                    scrollAccumY = 0f
                                                    accumX = 0f
                                                    accumY = 0f
                                                }
                                            }
                                            var change = active.firstOrNull { it.id == trackId }
                                            if (change == null) {
                                                change = active.first()
                                                trackId = change.id
                                                last = change.position
                                                startPos = change.position
                                            }
                                            val dx = change.position.x - last.x
                                            val dy = change.position.y - last.y
                                            if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > 8f) {
                                                moved = true
                                            }
                                            if (maxPointers >= 3) {
                                                if (!threeTriggered && active.size >= 2) {
                                                    threeX += dx
                                                    threeY += dy
                                                    val threshold = 36f
                                                    if (kotlin.math.abs(threeX) >= threshold || kotlin.math.abs(threeY) >= threshold) {
                                                        threeTriggered = true
                                                        moved = true
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        if (kotlin.math.abs(threeY) >= kotlin.math.abs(threeX)) {
                                                            if (threeY < 0f) {
                                                                PcRemoteController.sendKey(HidReports.MOD_LGUI, 0)
                                                            } else {
                                                                PcRemoteController.sendKey(HidReports.MOD_LGUI, 0x07)
                                                            }
                                                        } else {
                                                            val navMod = HidReports.MOD_LCTRL or HidReports.MOD_LALT
                                                            if (threeX < 0f) {
                                                                PcRemoteController.sendKey(navMod, HidReports.KEY_RIGHT)
                                                            } else {
                                                                PcRemoteController.sendKey(navMod, HidReports.KEY_LEFT)
                                                            }
                                                        }
                                                    }
                                                }
                                            } else if (active.size == 2) {
                                                scrollAccumX += dx
                                                scrollAccumY += dy
                                                val stepsX = (scrollAccumX / 28f).roundToInt()
                                                val stepsY = (scrollAccumY / 28f).roundToInt()
                                                if (kotlin.math.abs(scrollAccumX) > kotlin.math.abs(scrollAccumY) && stepsX != 0) {
                                                    PcRemoteController.sendMouseScrollH(stepsX)
                                                    scrollAccumX -= stepsX * 28f
                                                    scrollAccumY = 0f
                                                } else if (stepsY != 0) {
                                                    PcRemoteController.sendMouseScroll(stepsY)
                                                    scrollAccumY -= stepsY * 28f
                                                    scrollAccumX = 0f
                                                }
                                            } else {
                                                accumX += dx * 1.65f
                                                accumY += dy * 1.65f
                                                val sendX = accumX.roundToInt()
                                                val sendY = accumY.roundToInt()
                                                if (kotlin.math.abs(sendX) >= 2 || kotlin.math.abs(sendY) >= 2) {
                                                    PcRemoteController.sendMouseMove(sendX, sendY)
                                                    accumX -= sendX
                                                    accumY -= sendY
                                                }
                                            }
                                            last = change.position
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val dotColor = scheme.onSurfaceVariant.copy(alpha = 0.14f)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val step = 28.dp.toPx()
                                var y = step
                                while (y < size.height - step / 2) {
                                    var x = step
                                    while (x < size.width - step / 2) {
                                        drawCircle(color = dotColor, radius = 1.3.dp.toPx(), center = Offset(x, y))
                                        x += step
                                    }
                                    y += step
                                }
                            }
                            Text(
                                "Touchpad Area",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }

                        // Docked Mouse Click & Arrow Keys Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PadActionButton(
                                label = "Left",
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 16.dp, bottomEnd = 8.dp),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    PcRemoteController.sendMouseClick(1)
                                },
                                modifier = Modifier.weight(1.1f),
                            )
                            PadIconButton(ArrowLeftIcon, "Left Arrow") {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PcRemoteController.sendKey(0, HidReports.KEY_LEFT)
                            }
                            PadIconButton(Icons.Filled.KeyboardArrowUp, "Up Arrow") {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PcRemoteController.sendKey(0, HidReports.KEY_UP)
                            }
                            PadIconButton(Icons.Filled.KeyboardArrowDown, "Down Arrow") {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PcRemoteController.sendKey(0, HidReports.KEY_DOWN)
                            }
                            PadIconButton(ArrowRightIcon, "Right Arrow") {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PcRemoteController.sendKey(0, HidReports.KEY_RIGHT)
                            }
                            PadActionButton(
                                label = "Right",
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 16.dp),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    PcRemoteController.sendMouseClick(2)
                                },
                                modifier = Modifier.weight(1.1f),
                            )
                        }
                    }
                }
            }
        }

        // 4. Keyboard Shortcuts Grid (3x2) + 3-Finger Nav Shortcuts
        val shortcuts = listOf(
            Triple("Esc", 0, HidReports.KEY_ESC),
            Triple("Tab", 0, HidReports.KEY_TAB),
            Triple("Alt+Tab", HidReports.MOD_LALT, HidReports.KEY_TAB),
            Triple("Win", HidReports.MOD_LGUI, 0),
            Triple("Undo", HidReports.MOD_LCTRL, 0x1D),
            Triple("F5", 0, HidReports.KEY_F5),
        )
        val navShortcuts = listOf(
            Triple("WS ◀", HidReports.MOD_LCTRL or HidReports.MOD_LALT, HidReports.KEY_LEFT),
            Triple("Overview", HidReports.MOD_LGUI, 0),
            Triple("Desktop", HidReports.MOD_LGUI, 0x07),
            Triple("WS ▶", HidReports.MOD_LCTRL or HidReports.MOD_LALT, HidReports.KEY_RIGHT),
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (shortcuts.chunked(3) + listOf(navShortcuts)).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { (label, mod, key) ->
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PcRemoteController.sendKey(mod, key)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = scheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Live Keyboard Text Bar + quick Backspace & Enter keys
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = textToType,
                onValueChange = { textToType = it },
                enabled = isConnected,
                placeholder = { Text(if (isConnected) "Type via PC keyboard…" else "Connect to type…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (isConnected && textToType.isNotEmpty()) {
                            PcRemoteController.typeText(textToType)
                            textToType = ""
                        }
                    },
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    PcRemoteController.sendKey(0, HidReports.KEY_BACKSPACE)
                },
                shape = RoundedCornerShape(14.dp),
                color = scheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⌫", style = MaterialTheme.typography.titleMedium)
                }
            }
            Surface(
                onClick = {
                    if (isConnected && textToType.isNotEmpty()) {
                        PcRemoteController.typeText(textToType)
                        textToType = ""
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        PcRemoteController.sendKey(0, HidReports.KEY_ENTER)
                    }
                },
                enabled = isConnected,
                shape = RoundedCornerShape(16.dp),
                color = if (isConnected) scheme.primaryContainer else scheme.surfaceContainerHighest,
                contentColor = if (isConnected) scheme.onPrimaryContainer else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send text", modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    }
    }
        }
    }

    if (showBtEnableDialog) {
        AlertDialog(
            onDismissRequest = { showBtEnableDialog = false },
            title = { Text("Turn on Bluetooth?") },
            text = { Text("Caster needs Bluetooth turned on to connect to your PC as a wireless media remote and touchpad.") },
            confirmButton = {
                Button(
                    onClick = {
                        showBtEnableDialog = false
                        if (!BluetoothHidController.tryEnableBluetooth(context)) {
                            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                            val opts = ActivityOptionsCompat.makeCustomAnimation(context, 0, 0)
                            runCatching {
                                btEnableLauncher.launch(intent, opts)
                            }.onFailure {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Turn on") }
            },
            dismissButton = {
                TextButton(onClick = { showBtEnableDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showFileDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showFileDownloadDialog = false },
            title = { Text("Download PC Receiver?") },
            text = { Text("Send the receiver download prompt to your connected PC browser?") },
            confirmButton = {
                Button(
                    onClick = {
                        showFileDownloadDialog = false
                        if (serverState !is ServerState.Running) {
                            MediaServerService.start(context)
                        }
                        val sent = PcWifiFileBridge.triggerAutoDownloadOnWebClients()
                        val msg = if (sent > 0) {
                            "Download prompt sent to PC browser"
                        } else {
                            "Open Caster on PC browser first"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showFileDownloadDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showFileDisconnectDialog) {
        val pcName = (wifiFileState as? PcWifiFileBridge.State.Connected)?.pcName ?: "PC"
        AlertDialog(
            onDismissRequest = { showFileDisconnectDialog = false },
            title = { Text("Disconnect?") },
            text = { Text("Disconnect from $pcName?") },
            confirmButton = {
                Button(
                    onClick = {
                        showFileDisconnectDialog = false
                        PcWifiFileBridge.disconnect()
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showFileDisconnectDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDongleIpDialog) {
        AlertDialog(
            onDismissRequest = { showDongleIpDialog = false },
            title = { Text("Wi-Fi USB Dongle") },
            text = {
                OutlinedTextField(
                    value = dongleIpInput,
                    onValueChange = { dongleIpInput = it },
                    placeholder = { Text("192.168.1.50 or dongle.local") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (dongleIpInput.isNotBlank()) {
                            PcWifiDongleController.connect(context, dongleIpInput)
                        }
                        showDongleIpDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showDongleIpDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ModeIconChip(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) scheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        modifier = Modifier.size(30.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun MiniPlayerChip(label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = scheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun MediaDeckButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHighest.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.height(54.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SeekPill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceContainer,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.height(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VolumeControlButton(
    icon: ImageVector,
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) scheme.secondaryContainer.copy(alpha = 0.65f) else scheme.surfaceContainer,
        modifier = modifier.height(42.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (highlight) scheme.onSecondaryContainer else scheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (highlight) scheme.onSecondaryContainer else scheme.onSurface,
            )
        }
    }
}

@Composable
private fun BtDeviceRow(
    paired: List<BondedBtDevice>,
    onConnect: (BondedBtDevice) -> Unit,
    onPairNew: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        paired.forEach { dev ->
            AssistChip(
                onClick = { onConnect(dev) },
                label = { Text(dev.name) },
            )
        }
        OutlinedButton(onClick = onPairNew, shape = RoundedCornerShape(12.dp)) {
            Text(if (paired.isEmpty()) "Pair PC" else "+ Pair")
        }
    }
}

@Composable
private fun PadActionButton(
    label: String,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier.height(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PadIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.size(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, modifier = Modifier.size(22.dp))
        }
    }
}

private val BluetoothModeIcon: ImageVector by lazy {
    ImageVector.Builder("BluetoothMode", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(17.71f, 7.71f)
            lineTo(12f, 2f)
            horizontalLineTo(11f)
            verticalLineTo(9.59f)
            lineTo(6.41f, 5f)
            lineTo(5f, 6.41f)
            lineTo(10.59f, 12f)
            lineTo(5f, 17.59f)
            lineTo(6.41f, 19f)
            lineTo(11f, 14.41f)
            verticalLineTo(22f)
            horizontalLineTo(12f)
            lineTo(17.71f, 16.29f)
            lineTo(13.41f, 12f)
            lineTo(17.71f, 7.71f)
            close()
            moveTo(13f, 5.83f)
            lineTo(14.88f, 7.71f)
            lineTo(13f, 9.59f)
            verticalLineTo(5.83f)
            close()
            moveTo(14.88f, 16.29f)
            lineTo(13f, 18.17f)
            verticalLineTo(14.41f)
            lineTo(14.88f, 16.29f)
            close()
        }
    }.build()
}

private val FileReceiverIcon: ImageVector by lazy {
    ImageVector.Builder("FileReceiver", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(14f, 2f)
            horizontalLineTo(6f)
            curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
            verticalLineTo(20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
            horizontalLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
            verticalLineTo(8f)
            lineTo(14f, 2f)
            close()
            moveTo(13f, 9f)
            verticalLineTo(3.5f)
            lineTo(18.5f, 9f)
            horizontalLineTo(13f)
            close()
            moveTo(12f, 19f)
            lineTo(8f, 15f)
            horizontalLineTo(10.5f)
            verticalLineTo(12f)
            horizontalLineTo(13.5f)
            verticalLineTo(15f)
            horizontalLineTo(16f)
            lineTo(12f, 19f)
            close()
        }
    }.build()
}

private val PlugDongleIcon: ImageVector by lazy {
    ImageVector.Builder("PlugDongle", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(16f, 7f)
            verticalLineTo(3f)
            horizontalLineTo(14f)
            verticalLineTo(7f)
            horizontalLineTo(10f)
            verticalLineTo(3f)
            horizontalLineTo(8f)
            verticalLineTo(7f)
            curveTo(6.9f, 7f, 6f, 7.9f, 6f, 9f)
            verticalLineTo(14.5f)
            lineTo(9.5f, 18f)
            verticalLineTo(21f)
            horizontalLineTo(14.5f)
            verticalLineTo(18f)
            lineTo(18f, 14.5f)
            verticalLineTo(9f)
            curveTo(18f, 7.9f, 17.1f, 7f, 16f, 7f)
            close()
        }
    }.build()
}

private val MediaRewindIcon: ImageVector by lazy {
    ImageVector.Builder("MediaRewind", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(11f, 18f)
            verticalLineTo(6f)
            lineTo(2.5f, 12f)
            lineTo(11f, 18f)
            close()
            moveTo(11.5f, 12f)
            lineTo(20f, 18f)
            verticalLineTo(6f)
            lineTo(11.5f, 12f)
            close()
        }
    }.build()
}

private val MediaFastForwardIcon: ImageVector by lazy {
    ImageVector.Builder("MediaFastForward", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 18f)
            lineTo(12.5f, 12f)
            lineTo(4f, 6f)
            verticalLineTo(18f)
            close()
            moveTo(13f, 6f)
            verticalLineTo(18f)
            lineTo(21.5f, 12f)
            lineTo(13f, 6f)
            close()
        }
    }.build()
}

private val ArrowLeftIcon: ImageVector by lazy {
    ImageVector.Builder("ArrowLeft", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(15.41f, 16.59f)
            lineTo(10.83f, 12f)
            lineTo(15.41f, 7.41f)
            lineTo(14f, 6f)
            lineTo(8f, 12f)
            lineTo(14f, 18f)
            close()
        }
    }.build()
}

private val ArrowRightIcon: ImageVector by lazy {
    ImageVector.Builder("ArrowRight", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(8.59f, 16.59f)
            lineTo(13.17f, 12f)
            lineTo(8.59f, 7.41f)
            lineTo(10f, 6f)
            lineTo(16f, 12f)
            lineTo(10f, 18f)
            close()
        }
    }.build()
}

private val MediaSkipPrevIcon: ImageVector by lazy {
    ImageVector.Builder("SkipPrev", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 6f)
            horizontalLineTo(8f)
            verticalLineTo(18f)
            horizontalLineTo(6f)
            close()
            moveTo(9.5f, 12f)
            lineTo(18f, 18f)
            verticalLineTo(6f)
            close()
        }
    }.build()
}

private val MediaSkipNextIcon: ImageVector by lazy {
    ImageVector.Builder("SkipNext", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 18f)
            lineTo(14.5f, 12f)
            lineTo(6f, 6f)
            close()
            moveTo(16f, 6f)
            horizontalLineTo(18f)
            verticalLineTo(18f)
            horizontalLineTo(16f)
            close()
        }
    }.build()
}

private val MediaVolDownIcon: ImageVector by lazy {
    ImageVector.Builder("VolDown", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(18.5f, 12f)
            curveTo(18.5f, 10.23f, 17.48f, 8.71f, 16f, 7.97f)
            verticalLineTo(16.02f)
            curveTo(17.48f, 15.29f, 18.5f, 13.77f, 18.5f, 12f)
            close()
            moveTo(5f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(9f)
            lineTo(14f, 20f)
            verticalLineTo(4f)
            lineTo(9f, 9f)
            horizontalLineTo(5f)
            close()
        }
    }.build()
}

private val MediaVolUpIcon: ImageVector by lazy {
    ImageVector.Builder("VolUp", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(7f)
            lineTo(12f, 20f)
            verticalLineTo(4f)
            lineTo(7f, 9f)
            horizontalLineTo(3f)
            close()
            moveTo(16.5f, 12f)
            curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
            verticalLineTo(16.02f)
            curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
            close()
            moveTo(14f, 3.23f)
            verticalLineTo(5.29f)
            curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
            curveTo(19f, 15.17f, 16.89f, 17.85f, 14f, 18.71f)
            verticalLineTo(20.77f)
            curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
            curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
            close()
        }
    }.build()
}

private val MediaMuteIcon: ImageVector by lazy {
    ImageVector.Builder("Mute", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(16.5f, 12f)
            curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
            verticalLineTo(10.18f)
            lineTo(16.45f, 12.63f)
            curveTo(16.48f, 12.43f, 16.5f, 12.22f, 16.5f, 12f)
            close()
            moveTo(19f, 12f)
            curveTo(19f, 12.94f, 18.8f, 13.82f, 18.46f, 14.64f)
            lineTo(19.97f, 16.15f)
            curveTo(20.63f, 14.91f, 21f, 13.5f, 21f, 12f)
            curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
            verticalLineTo(5.29f)
            curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
            close()
            moveTo(4.27f, 3f)
            lineTo(3f, 4.27f)
            lineTo(7.73f, 9f)
            horizontalLineTo(3f)
            verticalLineTo(15f)
            horizontalLineTo(7f)
            lineTo(12f, 20f)
            verticalLineTo(13.27f)
            lineTo(16.25f, 17.52f)
            curveTo(15.58f, 18.04f, 14.83f, 18.45f, 14f, 18.7f)
            verticalLineTo(20.76f)
            curveTo(15.38f, 20.45f, 16.63f, 19.81f, 17.69f, 18.95f)
            lineTo(19.73f, 21f)
            lineTo(21f, 19.73f)
            lineTo(12f, 10.73f)
            lineTo(4.27f, 3f)
            close()
            moveTo(12f, 4f)
            lineTo(9.91f, 6.09f)
            lineTo(12f, 8.18f)
            verticalLineTo(4f)
            close()
        }
    }.build()
}
