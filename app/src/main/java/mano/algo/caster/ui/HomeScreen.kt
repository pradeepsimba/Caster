package mano.algo.caster.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.cast.CastController
import mano.algo.caster.server.CameraMirrorController
import mano.algo.caster.server.FileDropManager
import mano.algo.caster.server.KnownDevice
import mano.algo.caster.server.LiveMirrorServer
import mano.algo.caster.server.PairRequest
import mano.algo.caster.server.PairedDevice
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.PlaylistStore
import mano.algo.caster.server.RemoteControl
import mano.algo.caster.server.ScreenMirrorService
import mano.algo.caster.server.ServerState
import mano.algo.caster.server.ShareSelection
import mano.algo.caster.server.SleepTimer
import mano.algo.caster.server.WatchPartyManager
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.WarnAmber
import mano.algo.caster.ui.theme.WebDavCyan

/**
 * The Home page, kept to what matters: whether sharing is on, one big button, how many screens are watching, and the
 * Chromecast. The address and the QR code are one tap away behind "Connect a screen", not on the page.
 */
@Composable
fun HomeScreen(
    state: ServerState,
    request: PairRequest?,
    batteryUnrestricted: Boolean,
    warnings: List<SetupWarning>,
    devices: List<PairedDevice>,
    known: List<KnownDevice>,
    selection: ShareSelection,
    hasStorage: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onApprove: (durationMs: Long, videoMode: mano.algo.caster.server.ShareMode, photoMode: mano.algo.caster.server.ShareMode?, musicMode: mano.algo.caster.server.ShareMode?) -> Unit,
    onDeny: () -> Unit,
    onAllowBackground: () -> Unit,
    onAppSettings: () -> Unit,
    onCastChoose: () -> Unit,
    onDisconnect: (String) -> Unit,
    onDisconnectAll: () -> Unit,
    onClearScreens: () -> Unit,
    onAll: () -> Unit,
    onSelected: () -> Unit,
    onChoose: () -> Unit,
    onRemoveChosen: (Long) -> Unit,
    onPlayChosen: (id: Long, name: String) -> Unit,
    onFoldersMode: () -> Unit,
    onSaveFolders: (Set<Long>) -> Unit,
    onAllowAccess: () -> Unit,
    onLimitScreen: (KnownDevice) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    onPhotoFoldersMode: () -> Unit = {},
    onPhotoSelectedMode: () -> Unit = {},
    onChoosePhotos: () -> Unit = {},
    onRemovePhoto: (Long) -> Unit = {},
    onPlayPhoto: (id: Long, name: String) -> Unit = { _, _ -> },
    onSavePhotoFolders: (Set<Long>) -> Unit = {},
    onMusicFoldersMode: () -> Unit = {},
    onMusicSelectedMode: () -> Unit = {},
    onChooseMusic: () -> Unit = {},
    onRemoveMusic: (Long) -> Unit = {},
    onPlayMusic: (id: Long, name: String) -> Unit = { _, _ -> },
    onSaveMusicFolders: (Set<Long>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val running = state is ServerState.Running
    var showConnect by rememberSaveable { mutableStateOf(false) }
    var mirrorCardOpen by rememberSaveable { mutableStateOf(false) }
    val mirrorOn by LiveMirrorServer.active.collectAsStateWithLifecycle()

    LaunchedEffect(running) {
        if (!running) {
            showConnect = false
            mirrorCardOpen = false
            CameraMirrorController.stop()
            ScreenMirrorService.stop(context)
        }
    }
    if (showConnect && state is ServerState.Running) {
        ConnectScreenDialog(state) { showConnect = false }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Error banner only when needed
        if (state is ServerState.Error) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = scheme.errorContainer,
                contentColor = scheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(state.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onStart) { Text("Retry") }
                }
            }
        }

        // Pending pairing request only when a device asks to connect
        if (running && request != null) {
            AnimatedVisibility(
                visible = true,
                enter = expandVertically() + fadeIn(),
            ) { PairingCard(request, selection, onApprove, onDeny) }
        }

        // Sharing choose area with integrated compact Start / Stop sharing control
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (running) Color.Transparent else scheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (running) WebDavCyan.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (running) Modifier.background(HeroBrush) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (running) "Media Sharing is On" else "Share Media over Wi-Fi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (running) Color.White else scheme.onSurface,
                    )
                    Text(
                        if (running) "Choose what TVs & browsers can play below" else "Tap Start to share videos, photos or music",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (running) Color.White.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                    )
                }
                if (running) {
                    Surface(
                        onClick = { showConnect = true },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Info, contentDescription = "Connect a screen", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                when (state) {
                    ServerState.Stopped, is ServerState.Error -> Button(
                        onClick = onStart,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start")
                    }
                    is ServerState.Running -> Button(
                        onClick = onStop,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                    ServerState.Starting -> OutlinedButton(
                        onClick = onStop,
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Cancel") }
                }
            }
        }

        // Quick Hub Grid placed right below "Share Media over Wi-Fi"
        QuickHubGrid(
            running = running,
            mirrorCardOpen = mirrorCardOpen || mirrorOn,
            onToggleMirrorCard = {
                if (mirrorCardOpen || mirrorOn) {
                    CameraMirrorController.stop()
                    ScreenMirrorService.stop(context)
                    mirrorCardOpen = false
                } else {
                    mirrorCardOpen = true
                }
            },
            onStop = onStop,
        )

        AnimatedVisibility(
            visible = running && (mirrorCardOpen || mirrorOn),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically(),
        ) {
            if (state is ServerState.Running) {
                LiveMirrorCard(
                    baseUrl = state.baseUrl,
                    onClose = {
                        CameraMirrorController.stop()
                        ScreenMirrorService.stop(context)
                        mirrorCardOpen = false
                    },
                )
            }
        }

        LibrarySection(
            selection = selection,
            hasStorageAccess = hasStorage,
            onAll = onAll,
            onSelected = onSelected,
            onChoose = onChoose,
            onRemove = onRemoveChosen,
            onPlay = onPlayChosen,
            onFoldersMode = onFoldersMode,
            onSaveFolders = onSaveFolders,
            onAllowAccess = onAllowAccess,
            onPhotoFoldersMode = onPhotoFoldersMode,
            onPhotoSelectedMode = onPhotoSelectedMode,
            onChoosePhotos = onChoosePhotos,
            onRemovePhoto = onRemovePhoto,
            onPlayPhoto = onPlayPhoto,
            onSavePhotoFolders = onSavePhotoFolders,
            onMusicFoldersMode = onMusicFoldersMode,
            onMusicSelectedMode = onMusicSelectedMode,
            onChooseMusic = onChooseMusic,
            onRemoveMusic = onRemoveMusic,
            onPlayMusic = onPlayMusic,
            onSaveMusicFolders = onSaveMusicFolders,
        )

        if (known.isNotEmpty() || devices.any { it.label != PairingManager.CHROMECAST_LABEL }) {
            YourScreensSection(
                known = known,
                devices = devices,
                running = running,
                onTap = {
                    when (state) {
                        ServerState.Stopped, is ServerState.Error -> onStart()
                        is ServerState.Running -> showConnect = true
                        ServerState.Starting -> Unit
                    }
                },
                onDisconnect = onDisconnect,
                onDisconnectAll = onDisconnectAll,
                onClear = onClearScreens,
                onLimit = onLimitScreen,
            )
        }

        if (running) CastCard(onChooseVideo = onCastChoose)

        warnings.forEach { SetupWarningCard(it) }
        if (!batteryUnrestricted) BatteryCard(onAllowBackground, onAppSettings)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LiveMirrorCard(
    baseUrl: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val screenActive by LiveMirrorServer.screenActive.collectAsStateWithLifecycle()
    val cameraRunning by CameraMirrorController.running.collectAsStateWithLifecycle()
    val cameraLens by CameraMirrorController.lens.collectAsStateWithLifecycle()
    val tvState by TvRemote.state.collectAsStateWithLifecycle()
    val castState by CastController.state.collectAsStateWithLifecycle()

    val screenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            CameraMirrorController.stop()
            ScreenMirrorService.start(context, res.resultCode, data)
        } else {
            Toast.makeText(context, "Screen capture permission cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    var pendingLens by remember { mutableStateOf(CameraMirrorController.Lens.BACK) }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            ScreenMirrorService.stop(context)
            CameraMirrorController.start(context, pendingLens)
        } else {
            Toast.makeText(context, "Camera permission is required for Camera stream", Toast.LENGTH_LONG).show()
        }
    }

    fun startCamera(lens: CameraMirrorController.Lens) {
        pendingLens = lens
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            ScreenMirrorService.stop(context)
            CameraMirrorController.start(context, lens)
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, WebDavCyan.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Mirror", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            screenActive -> "Streaming Screen · Live on Web & Cast"
                            cameraRunning -> "Streaming ${if (cameraLens == CameraMirrorController.Lens.FRONT) "Front" else "Back"} Camera · Live"
                            else -> "Choose Screen or Camera to start live feed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (screenActive || cameraRunning) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Stop Live Mirror")
                }
            }

            // Source selector chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = screenActive,
                    onClick = {
                        val mgr = context.getSystemService(MediaProjectionManager::class.java)
                        screenLauncher.launch(mgr.createScreenCaptureIntent())
                    },
                    label = { Text("Screen") },
                )
                FilterChip(
                    selected = cameraRunning && cameraLens == CameraMirrorController.Lens.BACK,
                    onClick = { startCamera(CameraMirrorController.Lens.BACK) },
                    label = { Text("Back Camera") },
                )
                FilterChip(
                    selected = cameraRunning && cameraLens == CameraMirrorController.Lens.FRONT,
                    onClick = { startCamera(CameraMirrorController.Lens.FRONT) },
                    label = { Text("Front Camera") },
                )
            }

            // Feed destinations: Chromecast & Connected TV/Web
            if (screenActive || cameraRunning) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            CastController.init(context)
                            if (castState.device == null) {
                                CastController.requestChooser()
                            } else {
                                val token = PairingManager.issueLocal(PairingManager.CHROMECAST_LABEL)
                                val url = "$baseUrl/api/live.mjpeg?t=$token"
                                if (CastController.castExternalUrl(url, "Caster Live Mirror", "multipart/x-mixed-replace")) {
                                    Toast.makeText(context, "Streaming live feed to ${castState.device}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (castState.device != null) "Cast Live" else "Pick Chromecast")
                    }
                    if (tvState is TvRemote.State.Connected) {
                        OutlinedButton(
                            onClick = {
                                val token = PairingManager.issueLocal(PairingManager.CHROMECAST_LABEL)
                                TvRemote.openUrl("$baseUrl/mirror?t=$token")
                                Toast.makeText(context, "Opened Live Mirror on TV", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Show on TV") }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickHubGrid(
    running: Boolean,
    mirrorCardOpen: Boolean,
    onToggleMirrorCard: () -> Unit,
    onStop: () -> Unit,
) {
    val sleepMs by SleepTimer.remainingMs.collectAsStateWithLifecycle()
    val mirrorOn by LiveMirrorServer.active.collectAsStateWithLifecycle()
    val partyState by WatchPartyManager.state.collectAsStateWithLifecycle()
    val playlists by PlaylistStore.playlists.collectAsStateWithLifecycle()
    val uploads by FileDropManager.recent.collectAsStateWithLifecycle()

    var showSleepDialog by remember { mutableStateOf(false) }
    var showPlaylistsDialog by remember { mutableStateOf(false) }
    var showUploadsDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HubGridTile(
                title = "Live Mirror",
                subtitle = if (mirrorOn) "Streaming" else if (running) "Screen / Cam" else "Start share first",
                active = mirrorCardOpen || mirrorOn,
                enabled = running,
                onClick = onToggleMirrorCard,
                modifier = Modifier.weight(1f),
            )
            HubGridTile(
                title = "Sleep Timer",
                subtitle = sleepMs?.let { "${(it / 60_000L) + 1}m left" } ?: "Off",
                active = sleepMs != null,
                enabled = true,
                onClick = { showSleepDialog = true },
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HubGridTile(
                title = "Watch Party",
                subtitle = if (partyState.active) "Live sync" else "Sync browsers",
                active = partyState.active,
                enabled = running,
                onClick = {
                    if (partyState.active) WatchPartyManager.stop()
                    else WatchPartyManager.start(0L, "v", "Watch Party", "Host")
                },
                modifier = Modifier.weight(1f),
            )
            HubGridTile(
                title = "Playlists",
                subtitle = "${playlists.size} saved",
                active = playlists.isNotEmpty(),
                enabled = true,
                onClick = { showPlaylistsDialog = true },
                modifier = Modifier.weight(1f),
            )
            HubGridTile(
                title = "Uploads",
                subtitle = "${uploads.size} received",
                active = uploads.isNotEmpty(),
                enabled = true,
                onClick = { showUploadsDialog = true },
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pause playback and stop sharing after:")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { mins ->
                            OutlinedButton(onClick = {
                                SleepTimer.start(mins) {
                                    if (CastController.state.value.playing) CastController.togglePlayback()
                                    RemoteControl.all.value.forEach { RemoteControl.send(it.deviceId, "pause") }
                                    onStop()
                                }
                                showSleepDialog = false
                            }) { Text("${mins}m") }
                        }
                    }
                }
            },
            confirmButton = {
                if (sleepMs != null) {
                    TextButton(onClick = {
                        SleepTimer.cancel()
                        showSleepDialog = false
                    }) { Text("Turn off") }
                }
            },
            dismissButton = { TextButton(onClick = { showSleepDialog = false }) { Text("Close") } },
        )
    }

    if (showPlaylistsDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlaylistsDialog = false },
            title = { Text("Playlists") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = { Text("New playlist") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = {
                            if (newName.isNotBlank()) {
                                PlaylistStore.create(newName)
                                newName = ""
                            }
                        }) { Text("Add") }
                    }
                    if (playlists.isEmpty()) {
                        Text("No playlists yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${pl.name} (${pl.items.size})", modifier = Modifier.weight(1f))
                                TextButton(onClick = { PlaylistStore.delete(pl.id) }) { Text("Delete") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlaylistsDialog = false }) { Text("Done") } },
        )
    }

    if (showUploadsDialog) {
        AlertDialog(
            onDismissRequest = { showUploadsDialog = false },
            title = { Text("Received uploads") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uploads.isEmpty()) {
                        Text("No files uploaded from paired screens yet. Use 'Upload to phone' in the web player.")
                    } else {
                        uploads.take(10).forEach { rec ->
                            Text(
                                "${rec.fileName} (${formatBytes(rec.sizeBytes)}) · ${rec.fromDevice}\n${rec.savedLocation}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploadsDialog = false }) { Text("Done") } },
            dismissButton = {
                if (uploads.isNotEmpty()) {
                    TextButton(onClick = { FileDropManager.clearRecent() }) { Text("Clear") }
                }
            },
        )
    }
}

@Composable
private fun HubGridTile(
    title: String,
    subtitle: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = if (active) WebDavCyan.copy(alpha = 0.14f) else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (active) WebDavCyan.copy(alpha = 0.6f) else scheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (active) {
                    Box(Modifier.size(7.dp).background(LiveGreen, CircleShape))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.45f),
                    maxLines = 1,
                )
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                maxLines = 1,
            )
        }
    }
}
