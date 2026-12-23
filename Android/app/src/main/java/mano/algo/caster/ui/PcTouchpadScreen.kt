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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
    val pcRemoteVm = remember(context) {
        val owner = context as? androidx.lifecycle.ViewModelStoreOwner
        if (owner != null) {
            androidx.lifecycle.ViewModelProvider.create(owner)[mano.algo.caster.ui.viewmodel.PcRemoteViewModel::class.java]
        } else {
            mano.algo.caster.ui.viewmodel.PcRemoteViewModel()
        }
    }
    val btState by BluetoothHidController.state.collectAsStateWithLifecycle()
    val remoteMode by PcRemoteController.mode.collectAsStateWithLifecycle()
    val wifiFileState by PcWifiFileBridge.state.collectAsStateWithLifecycle()
    val pendingPair by PcWifiFileBridge.pendingPair.collectAsStateWithLifecycle()
    val dongleState by PcWifiDongleController.state.collectAsStateWithLifecycle()
    val dongleDevices by PcWifiDongleController.devices.collectAsStateWithLifecycle()
    val serverState by MediaServerService.state.collectAsStateWithLifecycle()
    var textToType by remember { mutableStateOf("") }
    var touchpadOpen by rememberSaveable { mutableStateOf(true) }
    var showBtEnableDialog by remember { mutableStateOf(false) }
    var showDongleIpDialog by remember { mutableStateOf(false) }
    var showPairCodeDialog by remember { mutableStateOf(false) }
    var showEnterCodeDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    var showFileDisconnectDialog by remember { mutableStateOf(false) }
    val micStreaming by mano.algo.caster.remote.PcMicStreamer.streaming.collectAsStateWithLifecycle()
    val reverseScreenOn by mano.algo.caster.remote.PcReverseStream.screenActive.collectAsStateWithLifecycle()
    val reverseAudioOn by mano.algo.caster.remote.PcReverseStream.audioActive.collectAsStateWithLifecycle()
    val reverseFrameTick by mano.algo.caster.remote.PcReverseStream.frameTick.collectAsStateWithLifecycle()
    val micPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) mano.algo.caster.remote.PcMicStreamer.start(context)
        else Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
    }
    val qrScope = rememberCoroutineScope()
    var pcRemoteMinimized by rememberSaveable { mutableStateOf(false) }
    var pcControlMode by rememberSaveable { mutableStateOf(true) }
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
    var manualWindowsOs by rememberSaveable { mutableStateOf(true) }
    val connectedOs = if (remoteMode == PcRemoteController.Mode.WIFI_FILE) {
        (wifiFileState as? PcWifiFileBridge.State.Connected)?.os.orEmpty()
    } else {
        ""
    }
    val isWindowsTarget = if (connectedOs.isNotEmpty()) {
        connectedOs.equals("windows", ignoreCase = true)
    } else {
        manualWindowsOs
    }
    val currentIsWindows by rememberUpdatedState(isWindowsTarget)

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

            // Stylish PC Remote Hero Studio Card
            val activeLabel = when {
                remoteMode == PcRemoteController.Mode.BLUETOOTH && btState is BluetoothHidController.State.Connected ->
                    (btState as BluetoothHidController.State.Connected).device.name
                remoteMode == PcRemoteController.Mode.WIFI_FILE && wifiFileState is PcWifiFileBridge.State.Connected ->
                    (wifiFileState as PcWifiFileBridge.State.Connected).pcName
                remoteMode == PcRemoteController.Mode.WIFI_DONGLE && dongleState is PcWifiDongleController.State.Connected ->
                    (dongleState as PcWifiDongleController.State.Connected).host
                else -> null
            }
            Surface(
                onClick = { if (isConnected) pcRemoteMinimized = false },
                shape = RoundedCornerShape(26.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    1.dp,
                    if (isConnected) LiveGreen.copy(alpha = 0.55f) else WebDavCyan.copy(alpha = 0.35f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Indigo40, WebDavCyan)))
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.18f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StatusDot(
                                    color = if (isConnected) LiveGreen else Color.White.copy(alpha = 0.8f),
                                    pulsing = isConnected,
                                )
                                Text(
                                    if (isConnected) "CONNECTED" else "PC REMOTE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp,
                                    color = Color.White,
                                )
                            }
                        }
                        if (activeLabel != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                            ) {
                                Text(
                                    "Open $activeLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Indigo40,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (activeLabel != null) activeLabel else "Control Your Computer",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Wireless touchpad, keyboard & media deck over Wi-Fi PC App, Bluetooth, or USB Dongle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
                        )
                    }
                }
            }

            // Pending PC Desktop App authentication request
            pendingPair?.let { req ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Allow PC App Access?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimaryContainer,
                            )
                            Text(
                                "${req.name}${if (req.ip.isNotBlank()) " (${req.ip})" else ""} wants to connect.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { PcWifiFileBridge.denyPair() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text("Deny") }
                            Button(
                                onClick = {
                                    PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                    PcWifiFileBridge.approvePair()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text("Allow") }
                        }
                    }
                }
            }

            Text(
                "CONNECTION METHODS",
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
                    val btPaired = when (val st = btState) {
                        is BluetoothHidController.State.Ready -> st.paired
                        is BluetoothHidController.State.Connecting -> st.paired
                        is BluetoothHidController.State.Connected -> st.paired
                        else -> emptyList()
                    }
                    val btActiveAddress = (btState as? BluetoothHidController.State.Connected)?.device?.address
                    if (btState is BluetoothHidController.State.Ready ||
                        btState is BluetoothHidController.State.Connecting ||
                        btState is BluetoothHidController.State.Connected
                    ) {
                        BtDeviceRow(
                            paired = btPaired,
                            activeAddress = btActiveAddress,
                            onConnect = { dev ->
                                PcRemoteController.setMode(PcRemoteController.Mode.BLUETOOTH)
                                if (dev.address == btActiveAddress) {
                                    pcRemoteMinimized = false
                                } else {
                                    BluetoothHidController.connect(dev.address)
                                }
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
            val runningPcs = when (val st = wifiFileState) {
                is PcWifiFileBridge.State.WaitingForPc -> st.runningDevices
                is PcWifiFileBridge.State.Connected -> st.runningDevices
            }
            val activePcId = (wifiFileState as? PcWifiFileBridge.State.Connected)?.activeId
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
                            Toast.makeText(context, "Open Caster PC Remote on your computer", Toast.LENGTH_SHORT).show()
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
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(FileReceiverIcon, contentDescription = null, tint = WebDavCyan, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi PC App", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val fileSub = when (val st = wifiFileState) {
                                is PcWifiFileBridge.State.WaitingForPc ->
                                    if (serverState !is ServerState.Running) "Starting server…"
                                    else if (st.runningDevices.size > 1) "${st.runningDevices.size} PCs running — pick one below"
                                    else if (st.receiverRunning) "1 PC running — tap to connect"
                                    else "Enter PC code or scan PC QR to connect"
                                is PcWifiFileBridge.State.Connected ->
                                    if (st.runningDevices.size > 1) "${st.pcName} · ${st.runningDevices.size} running"
                                    else "${st.pcName} · Tap to open remote"
                            }
                            Text(fileSub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PcActionTile(
                            label = "Enter Code",
                            icon = EnterCodeIcon,
                            accent = Indigo40,
                            onClick = {
                                PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                if (serverState !is ServerState.Running) {
                                    MediaServerService.start(context)
                                }
                                codeInput = ""
                                showEnterCodeDialog = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PcActionTile(
                            label = "Scan QR",
                            icon = QrScanIcon,
                            accent = WebDavCyan,
                            onClick = {
                                PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                if (serverState !is ServerState.Running) {
                                    MediaServerService.start(context)
                                }
                                showQrScanner = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PcActionTile(
                            label = "My Code",
                            icon = MyCodeIcon,
                            accent = LiveGreen,
                            onClick = {
                                PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                if (serverState !is ServerState.Running) {
                                    MediaServerService.start(context)
                                }
                                showPairCodeDialog = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (runningPcs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "RUNNING DEVICES (${runningPcs.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = scheme.onSurfaceVariant,
                            )
                            runningPcs.forEach { pc ->
                                val isActive = pc.id == activePcId && wifiFileState is PcWifiFileBridge.State.Connected
                                Surface(
                                    onClick = {
                                        PcRemoteController.setMode(PcRemoteController.Mode.WIFI_FILE)
                                        if (isActive) {
                                            pcRemoteMinimized = false
                                        } else {
                                            PcWifiFileBridge.selectDevice(pc.id)
                                            pcRemoteMinimized = false
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isActive) LiveGreen.copy(alpha = 0.16f) else scheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActive) LiveGreen.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        StatusDot(color = LiveGreen, pulsing = isActive)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                pc.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (pc.ip.isNotBlank()) {
                                                Text(
                                                    pc.ip,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Wi-Fi USB Dongle Card
            val dongleConnected = remoteMode == PcRemoteController.Mode.WIFI_DONGLE && dongleState is PcWifiDongleController.State.Connected
            val activeDongle = dongleState as? PcWifiDongleController.State.Connected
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
                                PcWifiDongleController.State.Searching -> "Searching for dongles…"
                                is PcWifiDongleController.State.Connected -> "${st.host} · Connected (Tap to open)"
                                is PcWifiDongleController.State.Error -> st.message
                            }
                            Text(dSub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    if (dongleDevices.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "DONGLES (${dongleDevices.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = scheme.onSurfaceVariant,
                            )
                            dongleDevices.forEach { dev ->
                                val isActive = activeDongle != null && activeDongle.host == dev.host && activeDongle.port == dev.port
                                Surface(
                                    onClick = {
                                        PcRemoteController.setMode(PcRemoteController.Mode.WIFI_DONGLE)
                                        if (isActive) {
                                            pcRemoteMinimized = false
                                        } else {
                                            PcWifiDongleController.connect(context, dev.address, dev.name)
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isActive) LiveGreen.copy(alpha = 0.16f) else scheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActive) LiveGreen.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        StatusDot(
                                            color = if (isActive || dev.online) LiveGreen else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            pulsing = isActive,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                dev.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (dev.name != dev.address) {
                                                Text(
                                                    dev.address,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Text(
                                            when {
                                                isActive -> "Active"
                                                dev.online -> "Online"
                                                else -> "Saved"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isActive) LiveGreen else scheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PcActionTile(
                            label = "Scan Dongles",
                            icon = ScanRadarIcon,
                            accent = Indigo40,
                            onClick = {
                                PcRemoteController.setMode(PcRemoteController.Mode.WIFI_DONGLE)
                                PcWifiDongleController.discover(context)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PcActionTile(
                            label = "Enter IP",
                            icon = IpEditIcon,
                            accent = WebDavCyan,
                            onClick = {
                                PcRemoteController.setMode(PcRemoteController.Mode.WIFI_DONGLE)
                                showDongleIpDialog = true
                            },
                            modifier = Modifier.weight(1f),
                        )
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

        // Floating Remote Header: [PC Name]   [View] [PC Audio] [Mic] [Switch Mode]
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
                    if (remoteMode == PcRemoteController.Mode.WIFI_FILE) {
                        showFileDisconnectDialog = true
                    }
                },
                shape = RoundedCornerShape(50),
                color = scheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.45f)),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .height(36.dp),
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

            Spacer(Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (remoteMode == PcRemoteController.Mode.WIFI_FILE) {
                    Surface(
                        onClick = { mano.algo.caster.remote.PcReverseStream.setScreenActive(!reverseScreenOn, context) },
                        shape = CircleShape,
                        color = if (reverseScreenOn) LiveGreen.copy(alpha = 0.22f) else scheme.surfaceContainerHighest,
                        border = if (reverseScreenOn) BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)) else null,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                ScreenViewIcon,
                                contentDescription = if (reverseScreenOn) "Live View On" else "Live View Off",
                                tint = if (reverseScreenOn) LiveGreen else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = { mano.algo.caster.remote.PcReverseStream.setAudioActive(!reverseAudioOn) },
                        shape = CircleShape,
                        color = if (reverseAudioOn) LiveGreen.copy(alpha = 0.22f) else scheme.surfaceContainerHighest,
                        border = if (reverseAudioOn) BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)) else null,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                PcAudioIcon,
                                contentDescription = if (reverseAudioOn) "PC Audio On" else "PC Audio Off",
                                tint = if (reverseAudioOn) LiveGreen else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            if (micStreaming) {
                                mano.algo.caster.remote.PcMicStreamer.stop()
                            } else if (!mano.algo.caster.remote.PcMicStreamer.start(context)) {
                                micPermLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = CircleShape,
                        color = if (micStreaming) LiveGreen.copy(alpha = 0.22f) else scheme.surfaceContainerHighest,
                        border = if (micStreaming) BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)) else null,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                MicIcon,
                                contentDescription = if (micStreaming) "Mic On" else "Mic Off",
                                tint = if (micStreaming) LiveGreen else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Surface(
                    onClick = { pcControlMode = !pcControlMode },
                    shape = CircleShape,
                    color = if (!pcControlMode) scheme.primaryContainer else scheme.surfaceContainerHighest,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            SwitchModeIcon,
                            contentDescription = if (pcControlMode) "Switch to Media Control" else "Switch to PC Control",
                            tint = if (!pcControlMode) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
                        }

        // 2. Layout-Based Media Control Console (shown in Media Control mode)
        if (!pcControlMode) {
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
        }

        // 3. PC Control Mode: Precision Trackpad + Shortcuts + Live Keyboard
        if (pcControlMode) {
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (connectedOs.isEmpty()) {
                            Surface(
                                onClick = { manualWindowsOs = !manualWindowsOs },
                                shape = RoundedCornerShape(50),
                                color = scheme.surfaceContainerHighest,
                                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                            ) {
                                Text(
                                    if (isWindowsTarget) "Win" else "Linux",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Icon(
                            imageVector = if (touchpadOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (touchpadOpen) "Hide Touchpad" else "Show Touchpad",
                            tint = scheme.onSurfaceVariant,
                        )
                    }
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
                                        val touchLevel = context.getSharedPreferences("caster_touch", android.content.Context.MODE_PRIVATE)
                                            .getInt("speed_level", 1)
                                        val touchScale = when (touchLevel) {
                                            0 -> 0.7f
                                            2 -> 1.5f
                                            else -> 1.0f
                                        }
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
                                                                if (currentIsWindows) {
                                                                    PcRemoteController.sendKey(HidReports.MOD_LGUI, HidReports.KEY_TAB)
                                                                } else {
                                                                    PcRemoteController.sendKey(HidReports.MOD_LGUI, 0)
                                                                }
                                                            } else {
                                                                PcRemoteController.sendKey(HidReports.MOD_LGUI, 0x07)
                                                            }
                                                        } else {
                                                            val navMod = if (currentIsWindows) {
                                                                HidReports.MOD_LCTRL or HidReports.MOD_LGUI
                                                            } else {
                                                                HidReports.MOD_LCTRL or HidReports.MOD_LALT
                                                            }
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
                                                val stepsX = (scrollAccumX / 28f).toInt()
                                                val stepsY = (scrollAccumY / 28f).toInt()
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
                                                accumX += dx * 1.65f * touchScale
                                                accumY += dy * 1.65f * touchScale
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
                            val liveBmp = if (reverseScreenOn) mano.algo.caster.remote.PcReverseStream.latestFrame else null
                            if (liveBmp != null) {
                                @Suppress("UNUSED_VARIABLE")
                                val tick = reverseFrameTick
                                androidx.compose.foundation.Image(
                                    bitmap = remember(liveBmp) { liveBmp.asImageBitmap() },
                                    contentDescription = "PC Screen",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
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
                                    if (reverseScreenOn) "Waiting for PC screen…" else "Touchpad Area",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                                )
                            }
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

        // 4. Swipeable Remote-Style Shortcut Deck (General / Browser) + Nav Row
        val profileList = listOf(
            "General" to listOf(
                Triple("Esc", 0, HidReports.KEY_ESC),
                Triple("Tab", 0, HidReports.KEY_TAB),
                Triple("Alt+Tab", HidReports.MOD_LALT, HidReports.KEY_TAB),
                Triple("Win", HidReports.MOD_LGUI, 0),
                Triple("Undo", HidReports.MOD_LCTRL, 0x1D),
                Triple("F5", 0, HidReports.KEY_F5),
            ),
            "Browser" to listOf(
                Triple("New Tab", HidReports.MOD_LCTRL, 0x17),
                Triple("Close", HidReports.MOD_LCTRL, 0x1A),
                Triple("Reopen", HidReports.MOD_LCTRL or HidReports.MOD_LSHIFT, 0x17),
                Triple("URL Bar", HidReports.MOD_LCTRL, 0x0F),
                Triple("Reload", HidReports.MOD_LCTRL, 0x15),
                Triple("Next Tab", HidReports.MOD_LCTRL, HidReports.KEY_TAB),
            ),
        )
        val pagerState = rememberPagerState(pageCount = { profileList.size })
        val wsMod = if (isWindowsTarget) {
            HidReports.MOD_LCTRL or HidReports.MOD_LGUI
        } else {
            HidReports.MOD_LCTRL or HidReports.MOD_LALT
        }
        val overviewKey = if (isWindowsTarget) HidReports.KEY_TAB else 0
        val navShortcuts = listOf(
            Triple("WS ◀", wsMod, HidReports.KEY_LEFT),
            Triple("Overview", HidReports.MOD_LGUI, overviewKey),
            Triple("Desktop", HidReports.MOD_LGUI, 0x07),
            Triple("WS ▶", wsMod, HidReports.KEY_RIGHT),
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    profileList[pagerState.currentPage].first,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(profileList.size) { idx ->
                        val active = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f),
                                ),
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                pageSpacing = 12.dp,
            ) { page ->
                val shortcuts = profileList[page].second
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    shortcuts.chunked(3).forEach { rowItems ->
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
                                    shape = RoundedCornerShape(22.dp),
                                    color = scheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    ) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                navShortcuts.forEach { (label, mod, key) ->
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            PcRemoteController.sendKey(mod, key)
                        },
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.surfaceContainer,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 5. Live Keyboard Input (sends characters & backspace directly to PC in real time)
        OutlinedTextField(
            value = textToType,
            onValueChange = { next ->
                if (!isConnected) {
                    textToType = next
                    return@OutlinedTextField
                }
                val common = textToType.commonPrefixWith(next).length
                val deleted = textToType.length - common
                val added = next.substring(common)
                repeat(deleted) {
                    PcRemoteController.sendKey(0, HidReports.KEY_BACKSPACE)
                }
                if (added.isNotEmpty()) {
                    if (added.contains('\n')) {
                        val parts = added.split('\n')
                        parts.forEachIndexed { idx, part ->
                            if (part.isNotEmpty()) PcRemoteController.typeText(part)
                            if (idx < parts.lastIndex) PcRemoteController.sendKey(0, HidReports.KEY_ENTER)
                        }
                    } else {
                        PcRemoteController.typeText(added)
                    }
                }
                textToType = if (next.length > 80) next.takeLast(40) else next
            },
            enabled = isConnected,
            placeholder = { Text(if (isConnected) "Type live to PC…" else "Connect to type…") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (isConnected) {
                        PcRemoteController.sendKey(0, HidReports.KEY_ENTER)
                    }
                },
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { ev ->
                    if (isConnected && ev.type == KeyEventType.KeyDown) {
                        when (ev.key) {
                            Key.Backspace if textToType.isEmpty() -> {
                                PcRemoteController.sendKey(0, HidReports.KEY_BACKSPACE)
                                true
                            }
                            Key.Enter -> {
                                PcRemoteController.sendKey(0, HidReports.KEY_ENTER)
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
        )
        }
        if (remoteMode == PcRemoteController.Mode.WIFI_FILE) {
            Spacer(Modifier.height(10.dp))
            PcPresentationAndSystemCard(viewModel = pcRemoteVm, isConnected = isConnected)
            Spacer(Modifier.height(10.dp))
            PcToolsCard(isConnected = isConnected)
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

    if (showEnterCodeDialog) {
        AlertDialog(
            onDismissRequest = { showEnterCodeDialog = false },
            title = { Text("Enter PC Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Click this phone in the Caster PC app, then enter the 6-digit code shown on your computer.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { if (it.length <= 6) codeInput = it.filter { ch -> ch.isDigit() } },
                        placeholder = { Text("6-digit code") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (PcWifiFileBridge.approveWithCode(codeInput)) {
                            showEnterCodeDialog = false
                            Toast.makeText(context, "PC approved — connecting…", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Code didn't match a waiting PC", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showEnterCodeDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onDismiss = { showQrScanner = false },
            onResult = { raw ->
                showQrScanner = false
                qrScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull()
                    val host = uri?.getQueryParameter("host")?.takeIf { it.isNotBlank() }
                    val port = uri?.getQueryParameter("port")?.toIntOrNull()
                    val secret = uri?.getQueryParameter("secret")?.takeIf { it.isNotBlank() }
                    val baseUrl = (serverState as? ServerState.Running)?.baseUrl
                    if (uri?.scheme == "caster-pc" && host != null && port != null && secret != null && baseUrl != null) {
                        val key = PcWifiFileBridge.authKey(context)
                        val q = "phone=" + java.net.URLEncoder.encode(Build.MODEL ?: "Android", "UTF-8") +
                            "&key=" + java.net.URLEncoder.encode(key, "UTF-8") +
                            "&server=" + java.net.URLEncoder.encode(baseUrl, "UTF-8") +
                            "&secret=" + java.net.URLEncoder.encode(secret, "UTF-8")
                        // The PC may have several addresses (Ethernet, Wi-Fi, ...): use the first one that answers.
                        val hosts = host.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(4)
                        val ok = hosts.any { h ->
                            runCatching {
                                val conn = java.net.URL("http://$h:$port/pair?$q").openConnection() as java.net.HttpURLConnection
                                conn.connectTimeout = 3000
                                conn.readTimeout = 3000
                                val code = conn.responseCode
                                conn.disconnect()
                                code == 200
                            }.getOrDefault(false)
                        }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                if (ok) "QR scanned — connecting…" else "Could not reach PC over Wi-Fi",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    } else {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(context, "Invalid Caster PC QR code", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
        )
    }

    if (showPairCodeDialog) {
        val code = remember { PcWifiFileBridge.pairCode(context) }
        AlertDialog(
            onDismissRequest = { showPairCodeDialog = false },
            title = { Text("Link PC Desktop App") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Install and open Caster PC Remote on Windows (.exe) or Linux (.deb), then enter this access code or send a pair request:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            code.chunked(3).joinToString(" "),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 3.sp,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPairCodeDialog = false },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Done") }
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
private fun BtDeviceRow(
    paired: List<BondedBtDevice>,
    activeAddress: String?,
    onConnect: (BondedBtDevice) -> Unit,
    onPairNew: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (paired.isNotEmpty()) {
            Text(
                "PAIRED DEVICES (${paired.size})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = scheme.onSurfaceVariant,
            )
            paired.forEach { dev ->
                val isActive = dev.address == activeAddress
                Surface(
                    onClick = { onConnect(dev) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isActive) LiveGreen.copy(alpha = 0.16f) else scheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) LiveGreen.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatusDot(
                            color = if (isActive) LiveGreen else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                            pulsing = isActive,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                dev.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                dev.address,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            if (isActive) "Active" else "Connect",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isActive) LiveGreen else scheme.primary,
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = onPairNew, shape = RoundedCornerShape(12.dp)) {
            Text(if (paired.isEmpty()) "Pair PC" else "+ Pair Another PC")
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

@Composable
private fun PcActionTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.2f),
                modifier = Modifier.size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val EnterCodeIcon: ImageVector by lazy {
    ImageVector.Builder("EnterCode", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(20f, 5f)
            horizontalLineTo(4f)
            curveTo(2.9f, 5f, 2.01f, 5.9f, 2.01f, 7f)
            lineTo(2f, 17f)
            curveTo(2f, 18.1f, 2.9f, 19f, 4f, 19f)
            horizontalLineTo(20f)
            curveTo(21.1f, 19f, 22f, 18.1f, 22f, 17f)
            verticalLineTo(7f)
            curveTo(22f, 5.9f, 21.1f, 5f, 20f, 5f)
            close()
            moveTo(11f, 8f)
            horizontalLineTo(13f)
            verticalLineTo(10f)
            horizontalLineTo(11f)
            verticalLineTo(8f)
            close()
            moveTo(11f, 11f)
            horizontalLineTo(13f)
            verticalLineTo(13f)
            horizontalLineTo(11f)
            verticalLineTo(11f)
            close()
            moveTo(8f, 8f)
            horizontalLineTo(10f)
            verticalLineTo(10f)
            horizontalLineTo(8f)
            verticalLineTo(8f)
            close()
            moveTo(8f, 11f)
            horizontalLineTo(10f)
            verticalLineTo(13f)
            horizontalLineTo(8f)
            verticalLineTo(11f)
            close()
            moveTo(16f, 17f)
            horizontalLineTo(8f)
            verticalLineTo(15f)
            horizontalLineTo(16f)
            verticalLineTo(17f)
            close()
            moveTo(16f, 13f)
            horizontalLineTo(14f)
            verticalLineTo(11f)
            horizontalLineTo(16f)
            verticalLineTo(13f)
            close()
            moveTo(16f, 10f)
            horizontalLineTo(14f)
            verticalLineTo(8f)
            horizontalLineTo(16f)
            verticalLineTo(10f)
            close()
        }
    }.build()
}

internal val QrScanIcon: ImageVector by lazy {
    ImageVector.Builder("QrScan", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 11f)
            horizontalLineTo(11f)
            verticalLineTo(3f)
            horizontalLineTo(3f)
            verticalLineTo(11f)
            close()
            moveTo(5f, 5f)
            horizontalLineTo(9f)
            verticalLineTo(9f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            close()
            moveTo(3f, 21f)
            horizontalLineTo(11f)
            verticalLineTo(13f)
            horizontalLineTo(3f)
            verticalLineTo(21f)
            close()
            moveTo(5f, 15f)
            horizontalLineTo(9f)
            verticalLineTo(19f)
            horizontalLineTo(5f)
            verticalLineTo(15f)
            close()
            moveTo(13f, 3f)
            verticalLineTo(11f)
            horizontalLineTo(21f)
            verticalLineTo(3f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 9f)
            horizontalLineTo(15f)
            verticalLineTo(5f)
            horizontalLineTo(19f)
            verticalLineTo(9f)
            close()
            moveTo(13f, 13f)
            horizontalLineTo(15f)
            verticalLineTo(15f)
            horizontalLineTo(13f)
            verticalLineTo(13f)
            close()
            moveTo(15f, 15f)
            horizontalLineTo(17f)
            verticalLineTo(17f)
            horizontalLineTo(15f)
            verticalLineTo(15f)
            close()
            moveTo(17f, 17f)
            horizontalLineTo(19f)
            verticalLineTo(19f)
            horizontalLineTo(17f)
            verticalLineTo(17f)
            close()
            moveTo(19f, 19f)
            horizontalLineTo(21f)
            verticalLineTo(21f)
            horizontalLineTo(19f)
            verticalLineTo(21f)
            close()
            moveTo(19f, 13f)
            horizontalLineTo(21f)
            verticalLineTo(15f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            close()
        }
    }.build()
}

private val MyCodeIcon: ImageVector by lazy {
    ImageVector.Builder("MyCode", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.65f, 10f)
            curveTo(11.83f, 7.67f, 9.61f, 6f, 7f, 6f)
            curveTo(3.69f, 6f, 1f, 8.69f, 1f, 12f)
            reflectiveCurveTo(3.69f, 18f, 7f, 18f)
            curveTo(9.61f, 18f, 11.83f, 16.33f, 12.65f, 14f)
            horizontalLineTo(17f)
            verticalLineTo(18f)
            horizontalLineTo(21f)
            verticalLineTo(14f)
            horizontalLineTo(23f)
            verticalLineTo(10f)
            horizontalLineTo(12.65f)
            close()
            moveTo(7f, 14f)
            curveTo(5.9f, 14f, 5f, 13.1f, 5f, 12f)
            reflectiveCurveTo(5.9f, 10f, 7f, 10f)
            reflectiveCurveTo(9f, 10.9f, 9f, 12f)
            reflectiveCurveTo(8.1f, 14f, 7f, 14f)
            close()
        }
    }.build()
}

private val ScanRadarIcon: ImageVector by lazy {
    ImageVector.Builder("ScanRadar", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveTo(6.48f, 22f, 12f, 22f)
            reflectiveCurveTo(22f, 17.52f, 22f, 12f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 20f)
            curveTo(7.59f, 20f, 4f, 16.41f, 4f, 12f)
            reflectiveCurveTo(7.59f, 4f, 12f, 4f)
            reflectiveCurveTo(20f, 7.59f, 20f, 12f)
            reflectiveCurveTo(16.41f, 20f, 12f, 20f)
            close()
            moveTo(12f, 7f)
            curveTo(9.24f, 7f, 7f, 9.24f, 7f, 12f)
            reflectiveCurveTo(9.24f, 17f, 12f, 17f)
            reflectiveCurveTo(17f, 14.76f, 17f, 12f)
            reflectiveCurveTo(14.76f, 7f, 12f, 7f)
            close()
            moveTo(12f, 14f)
            curveTo(10.9f, 14f, 10f, 13.1f, 10f, 12f)
            reflectiveCurveTo(10.9f, 10f, 12f, 10f)
            reflectiveCurveTo(14f, 10.9f, 14f, 12f)
            reflectiveCurveTo(13.1f, 14f, 12f, 14f)
            close()
        }
    }.build()
}

private val IpEditIcon: ImageVector by lazy {
    ImageVector.Builder("IpEdit", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 17.25f)
            verticalLineTo(21f)
            horizontalLineTo(6.75f)
            lineTo(17.81f, 9.94f)
            lineTo(14.06f, 6.19f)
            lineTo(3f, 17.25f)
            close()
            moveTo(20.71f, 7.04f)
            curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f)
            curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f)
            lineTo(18.88f, 8.87f)
            lineTo(20.71f, 7.04f)
            close()
        }
    }.build()
}

private val SwitchModeIcon: ImageVector by lazy {
    ImageVector.Builder("SwitchMode", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6.99f, 11f)
            lineTo(3f, 15f)
            lineTo(6.99f, 19f)
            verticalLineTo(16f)
            horizontalLineTo(14f)
            verticalLineTo(14f)
            horizontalLineTo(6.99f)
            verticalLineTo(11f)
            close()
            moveTo(21f, 9f)
            lineTo(17.01f, 5f)
            verticalLineTo(8f)
            horizontalLineTo(10f)
            verticalLineTo(10f)
            horizontalLineTo(17.01f)
            verticalLineTo(13f)
            lineTo(21f, 9f)
            close()
        }
    }.build()
}

private val MicIcon: ImageVector by lazy {
    ImageVector.Builder("MicIcon", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            verticalLineTo(11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
            moveTo(17.3f, 11f)
            curveTo(17.3f, 14f, 14.76f, 16.1f, 12f, 16.1f)
            curveTo(9.24f, 16.1f, 6.7f, 14f, 6.7f, 11f)
            horizontalLineTo(5f)
            curveTo(5f, 14.41f, 7.72f, 17.23f, 11f, 17.72f)
            verticalLineTo(21f)
            horizontalLineTo(13f)
            verticalLineTo(17.72f)
            curveTo(16.28f, 17.23f, 19f, 14.41f, 19f, 11f)
            horizontalLineTo(17.3f)
            close()
        }
    }.build()
}

private val ScreenViewIcon: ImageVector by lazy {
    ImageVector.Builder("ScreenViewIcon", 24.dp, 24.dp, 24f, 24f).apply {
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
        }
    }.build()
}

private val PcAudioIcon: ImageVector by lazy {
    ImageVector.Builder("PcAudioIcon", 24.dp, 24.dp, 24f, 24f).apply {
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
