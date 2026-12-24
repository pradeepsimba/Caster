package mano.algo.caster.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.cast.CastController
import mano.algo.caster.server.CameraMirrorController
import mano.algo.caster.server.FileDropManager
import mano.algo.caster.server.KnownDevice
import mano.algo.caster.server.LiveMirrorServer
import mano.algo.caster.server.PairedDevice
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ScreenMirrorService
import mano.algo.caster.server.ServerState
import mano.algo.caster.server.ShareSelection
import mano.algo.caster.server.UploadRecord
import mano.algo.caster.server.WatchPartyManager
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.ui.theme.Indigo40
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.VncViolet
import mano.algo.caster.ui.theme.WebDavCyan

/**
 * The Home page, kept to what matters: whether sharing is on, one big button, how many screens are watching, and the
 * Chromecast. The address and the QR code are one tap away behind "Connect a screen", not on the page.
 */
@Composable
fun HomeScreen(
    state: ServerState,
    devices: List<PairedDevice>,
    known: List<KnownDevice>,
    selection: ShareSelection,
    hasStorage: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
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

    val screenActive by LiveMirrorServer.screenActive.collectAsStateWithLifecycle()
    val cameraRunning by CameraMirrorController.running.collectAsStateWithLifecycle()

    LaunchedEffect(running) {
        if (!running) {
            showConnect = false
            mirrorCardOpen = false
            if (cameraRunning) CameraMirrorController.stop()
            if (screenActive) ScreenMirrorService.stop(context)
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

        // Hero Broadcast Studio Card (compact height, smooth GPU crossfade)
        val connectedCount = remember(devices) { devices.count { it.label != PairingManager.CHROMECAST_LABEL } }
        val idleBorderColor = remember { Indigo40.copy(alpha = 0.35f) }
        val idleBgBrush = remember {
            Brush.linearGradient(listOf(Indigo40.copy(alpha = 0.10f), WebDavCyan.copy(alpha = 0.06f)))
        }
        val heroAlpha by animateFloatAsState(
            targetValue = if (running) 1f else 0f,
            animationSpec = tween(durationMillis = 280),
            label = "heroBgAlpha",
        )
        val cardBorderColor by animateColorAsState(
            targetValue = if (running) WebDavCyan.copy(alpha = 0.55f) else idleBorderColor,
            animationSpec = tween(durationMillis = 280),
            label = "heroBorderColor",
        )
        val titleColor by animateColorAsState(
            targetValue = if (running) Color.White else scheme.onSurface,
            animationSpec = tween(durationMillis = 220),
            label = "heroTitleColor",
        )
        val subtitleColor by animateColorAsState(
            targetValue = if (running) Color.White.copy(alpha = 0.84f) else scheme.onSurfaceVariant,
            animationSpec = tween(durationMillis = 220),
            label = "heroSubtitleColor",
        )
        val pillBgColor by animateColorAsState(
            targetValue = if (running) Color.White.copy(alpha = 0.16f) else scheme.surfaceContainerHighest,
            animationSpec = tween(durationMillis = 220),
            label = "heroPillBgColor",
        )
        val pillTextColor by animateColorAsState(
            targetValue = if (running) Color.White else scheme.onSurfaceVariant,
            animationSpec = tween(durationMillis = 220),
            label = "heroPillTextColor",
        )
        val dotColor by animateColorAsState(
            targetValue = if (running) LiveGreen else scheme.onSurfaceVariant.copy(alpha = 0.55f),
            animationSpec = tween(durationMillis = 220),
            label = "heroDotColor",
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, cardBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(idleBgBrush),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = heroAlpha }
                        .background(HeroBrush),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = pillBgColor,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                StatusDot(
                                    color = dotColor,
                                    pulsing = running,
                                )
                                Text(
                                    if (running) "BROADCASTING" else "STUDIO IDLE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = pillTextColor,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = running,
                            enter = fadeIn(tween(220)),
                            exit = fadeOut(tween(150)),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    if (connectedCount == 0) "Waiting for screens"
                                    else "$connectedCount screen${if (connectedCount == 1) "" else "s"} live",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (running) "Media Sharing is On" else "Share Media over Wi-Fi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (running) "TVs and browsers on your Wi-Fi can stream your library."
                            else "Stream videos, photos, and music to any TV or browser.",
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    AnimatedContent(
                        targetState = when (state) {
                            ServerState.Stopped, is ServerState.Error -> 0
                            ServerState.Starting -> 1
                            is ServerState.Running -> 2
                        },
                        transitionSpec = {
                            (fadeIn(tween(200)) togetherWith fadeOut(tween(140)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "heroActions",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                    ) { mode ->
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when (mode) {
                                0 -> Button(
                                    onClick = onStart,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Indigo40,
                                        contentColor = Color.White,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Sharing", fontWeight = FontWeight.SemiBold)
                                }
                                2 -> {
                                    Button(
                                        onClick = { showConnect = true },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = Indigo40,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                    ) {
                                        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Connect Screen", fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = onStop,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White.copy(alpha = 0.18f),
                                            contentColor = Color.White,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier.height(40.dp),
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stop", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                else -> OutlinedButton(
                                    onClick = onStop,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp),
                                ) { Text("Starting… Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                }
            }
        }

        HomeSectionLabel("STUDIO TOOLS")

        // Stylish Bento Quick Hub Grid placed right below the Hero Broadcast card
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

        HomeSectionLabel("MEDIA LIBRARY")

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

        AnimatedVisibility(
            visible = running,
            enter = expandVertically(tween(240)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            CastCard(onChooseVideo = onCastChoose)
        }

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
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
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
                            if (castState.device == null || castState.connecting) {
                                CastController.requestChooser()
                            } else {
                                val token = PairingManager.issueLocal(PairingManager.CHROMECAST_LABEL)
                                val url = "${baseUrl.trimEnd('/')}/api/live.mjpeg?t=$token"
                                if (CastController.castExternalUrl(url, "Caster Live Mirror", "multipart/x-mixed-replace")) {
                                    Toast.makeText(context, "Streaming live feed to ${castState.device}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (castState.device != null && !castState.connecting) "Cast Live" else "Pick Chromecast", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (tvState is TvRemote.State.Connected) {
                        OutlinedButton(
                            onClick = {
                                val token = PairingManager.issueLocal(PairingManager.CHROMECAST_LABEL)
                                TvRemote.openUrl("${baseUrl.trimEnd('/')}/mirror?t=$token")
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
) {
    val mirrorOn by LiveMirrorServer.active.collectAsStateWithLifecycle()
    val partyState by WatchPartyManager.state.collectAsStateWithLifecycle()
    val uploads by FileDropManager.recent.collectAsStateWithLifecycle()

    var showUploadsDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HubGridTile(
                title = "Live Mirror",
                subtitle = if (mirrorOn) "Streaming now" else if (running) "Screen or cam" else "Start share first",
                icon = HubMirrorIcon,
                accent = WebDavCyan,
                active = mirrorCardOpen || mirrorOn,
                enabled = running,
                onClick = onToggleMirrorCard,
                modifier = Modifier.weight(1f),
            )
            HubGridTile(
                title = "Watch Party",
                subtitle = if (partyState.active) "Live sync on" else "Sync browsers",
                icon = HubPartyIcon,
                accent = VncViolet,
                active = partyState.active,
                enabled = running,
                onClick = {
                    if (partyState.active) WatchPartyManager.stop()
                    else WatchPartyManager.start(0L, "v", "Watch Party", "Host")
                },
                modifier = Modifier.weight(1f),
            )
        }
        Surface(
            onClick = { showUploadsDialog = true },
            shape = RoundedCornerShape(18.dp),
            color = if (uploads.isNotEmpty()) Indigo40.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (uploads.isNotEmpty()) Indigo40.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Indigo40.copy(alpha = 0.16f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(HubUploadIcon, contentDescription = null, tint = Indigo40, modifier = Modifier.size(18.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Received Uploads",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (uploads.isEmpty()) "Files sent from paired browsers appear here"
                        else "${uploads.size} file${if (uploads.size == 1) "" else "s"} received · Tap to view",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (uploads.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Indigo40.copy(alpha = 0.18f),
                    ) {
                        Text(
                            "${uploads.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Indigo40,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (showUploadsDialog) {
        val dialogContext = LocalContext.current
        val scope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { showUploadsDialog = false },
            title = { Text("Received uploads", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (uploads.isEmpty()) {
                        Text("No files uploaded from paired screens yet. Use 'Upload to phone' in the web player.")
                    } else {
                        uploads.take(20).forEach { rec ->
                            key(rec.id) {
                                UploadListRow(
                                    record = rec,
                                    onDelete = {
                                        scope.launch {
                                            val deleted = FileDropManager.deleteUpload(dialogContext, rec)
                                            Toast.makeText(
                                                dialogContext,
                                                if (deleted) "Deleted from storage" else "Removed from list",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploadsDialog = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun UploadListRow(
    record: UploadRecord,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, record.id, record.contentUri) {
        val uriStr = record.contentUri ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriStr)
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { context.contentResolver.loadThumbnail(uri, Size(160, 160), null) }.getOrNull()
                } else {
                    null
                } ?: when {
                    record.mimeType.startsWith("image/") -> {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                    }
                    record.mimeType.startsWith("video/") -> {
                        MediaMetadataRetriever().run {
                            try {
                                setDataSource(context, uri)
                                getFrameAtTime(0)
                            } finally {
                                release()
                            }
                        }
                    }
                    else -> null
                }
                bmp?.asImageBitmap()
            }.getOrNull()
        }
    }
    val ext = record.fileName.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "FILE" }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    val img = thumb
                    if (img != null) {
                        Image(
                            bitmap = img,
                            contentDescription = record.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                        )
                    } else if (record.mimeType.startsWith("video/")) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = record.fileName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = ext,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = formatBytes(record.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = record.fromDevice,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = { shareUpload(context, record) },
                enabled = !record.contentUri.isNullOrBlank(),
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun shareUpload(context: android.content.Context, record: UploadRecord) {
    val uriStr = record.contentUri
    if (uriStr.isNullOrBlank()) {
        Toast.makeText(context, "File URI unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = Uri.parse(uriStr)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = record.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share ${record.fileName}"))
    }.onFailure {
        Toast.makeText(context, "Unable to share file", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun HomeSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 2.dp),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun HubGridTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = if (active) accent.copy(alpha = 0.14f) else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.6f) else scheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = accent.copy(alpha = if (enabled) 0.16f else 0.08f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (enabled) accent else accent.copy(alpha = 0.45f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                if (active) {
                    StatusDot(color = LiveGreen, pulsing = true)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.45f),
                    maxLines = 1,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val HubMirrorIcon: ImageVector by lazy {
    ImageVector.Builder("HubMirror", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(21f, 3f)
            horizontalLineTo(3f)
            curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f)
            verticalLineTo(8f)
            horizontalLineTo(3f)
            verticalLineTo(5f)
            horizontalLineTo(21f)
            verticalLineTo(19f)
            horizontalLineTo(14f)
            verticalLineTo(21f)
            horizontalLineTo(21f)
            curveTo(22.1f, 21f, 23f, 20.1f, 23f, 19f)
            verticalLineTo(5f)
            curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f)
            close()
            moveTo(1f, 18f)
            verticalLineTo(21f)
            horizontalLineTo(4f)
            curveTo(4f, 19.34f, 2.66f, 18f, 1f, 18f)
            close()
            moveTo(1f, 14f)
            verticalLineTo(16f)
            curveTo(3.76f, 16f, 6f, 18.24f, 6f, 21f)
            horizontalLineTo(8f)
            curveTo(8f, 17.13f, 4.87f, 14f, 1f, 14f)
            close()
            moveTo(1f, 10f)
            verticalLineTo(12f)
            curveTo(5.97f, 12f, 10f, 16.03f, 10f, 21f)
            horizontalLineTo(12f)
            curveTo(12f, 14.92f, 7.07f, 10f, 1f, 10f)
            close()
        }
    }.build()
}

private val HubPartyIcon: ImageVector by lazy {
    ImageVector.Builder("HubParty", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(16f, 11f)
            curveTo(17.66f, 11f, 18.99f, 9.66f, 18.99f, 8f)
            reflectiveCurveTo(17.66f, 5f, 16f, 5f)
            curveTo(14.34f, 5f, 13f, 6.34f, 13f, 8f)
            reflectiveCurveTo(14.34f, 11f, 16f, 11f)
            close()
            moveTo(8f, 11f)
            curveTo(9.66f, 11f, 10.99f, 9.66f, 10.99f, 8f)
            reflectiveCurveTo(9.66f, 5f, 8f, 5f)
            curveTo(6.34f, 5f, 5f, 6.34f, 5f, 8f)
            reflectiveCurveTo(6.34f, 11f, 8f, 11f)
            close()
            moveTo(8f, 13f)
            curveTo(5.67f, 13f, 1f, 14.17f, 1f, 16.5f)
            verticalLineTo(19f)
            horizontalLineTo(15f)
            verticalLineTo(16.5f)
            curveTo(15f, 14.17f, 10.33f, 13f, 8f, 13f)
            close()
            moveTo(16f, 13f)
            curveTo(15.71f, 13f, 15.38f, 13.02f, 15.03f, 13.05f)
            curveTo(16.19f, 13.89f, 17f, 15.02f, 17f, 16.5f)
            verticalLineTo(19f)
            horizontalLineTo(23f)
            verticalLineTo(16.5f)
            curveTo(23f, 14.17f, 18.33f, 13f, 16f, 13f)
            close()
        }
    }.build()
}

private val HubUploadIcon: ImageVector by lazy {
    ImageVector.Builder("HubUpload", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 9f)
            horizontalLineTo(15f)
            verticalLineTo(3f)
            horizontalLineTo(9f)
            verticalLineTo(9f)
            horizontalLineTo(5f)
            lineTo(12f, 16f)
            lineTo(19f, 9f)
            close()
            moveTo(5f, 18f)
            verticalLineTo(20f)
            horizontalLineTo(19f)
            verticalLineTo(18f)
            horizontalLineTo(5f)
            close()
        }
    }.build()
}
