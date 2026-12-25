package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import mano.algo.caster.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.cast.CastController
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.RemoteControl
import mano.algo.caster.server.ShareMode
import mano.algo.caster.server.ServerState
import mano.algo.caster.server.ShareSettings
import mano.algo.caster.tv.TvRemote
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import mano.algo.caster.ui.theme.LiveGreen
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import mano.algo.caster.security.PinLock
import mano.algo.caster.server.ResumeStore
import mano.algo.caster.server.WatchLog
import mano.algo.caster.server.NetworkUtils
import mano.algo.caster.server.WifiWatcher
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import mano.algo.caster.cast.ShareIntake
import mano.algo.caster.quick.QuickActionActivity
import mano.algo.caster.remote.BluetoothHidController
import mano.algo.caster.remote.ConnectionStore
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcWifiDongleController
import mano.algo.caster.remote.PcWifiFileBridge
import mano.algo.caster.remote.RdpSession
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import mano.algo.caster.ui.theme.WarnAmber
import mano.algo.caster.ui.theme.Indigo40
import mano.algo.caster.ui.theme.WebDavCyan
import mano.algo.caster.remote.SshSession
import mano.algo.caster.remote.TelnetSession
import mano.algo.caster.remote.VncSession
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppTab(val label: String) {
    SHARE("Share"),
    REMOTE("Remote"),
    CONNECT("Connect"),
    TOOLS("Tools"),
}

private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
private const val LOCAL_NETWORK_SDK = 37 // Android 17

/** Every permission worth asking for when the app opens, for the Android version it is running on. */
private fun startupPermissionList(): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.READ_MEDIA_VIDEO)
        // (Photos and music are asked for when the owner turns that switch on, not before.)
        add(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_SDK) add(LOCAL_NETWORK_PERMISSION)
}

private val STORAGE_PERMISSION =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private val EXTRAS_PERMISSIONS =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun isIgnoringBatteryOptimizations(context: Context): Boolean =
    runCatching {
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }.getOrDefault(true)

private fun requestBatteryExemption(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    try {
        context.startActivity(request)
    } catch (e: ActivityNotFoundException) {
        openAppSettings(context)
    }
}

/** ColorOS / OxygenOS keep their own per-app power screen; try the known ones, then Android's app settings. */
private fun openBatteryScreen(context: Context) {
    val screens = listOf(
        "com.oplus.battery" to "com.oplus.powermanager.fuelgaue.PowerConsumptionActivity",
        "com.coloros.oppoguardelf" to "com.coloros.powermanager.fuelgaue.PowerConsumptionActivity",
        "com.coloros.oppoguardelf" to "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity",
    )
    for ((pkg, cls) in screens) {
        val intent = Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return
        } catch (e: ActivityNotFoundException) {
        } catch (e: SecurityException) {
        }
    }
    openAppSettings(context)
}

private fun openNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    openAppSettings(context)
}

private fun openAppSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
}

private fun shareAddress(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Watch my videos on your screen: $url")
    }
    context.startActivity(Intent.createChooser(send, "Share Caster address"))
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Caster address", text))
    // Android 13+ shows its own "copied" confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

/**
 * A screen shown instead of the main page. It paints the page colour (otherwise the dark theme would show black text on the
 * light window) and stays clear of the status bar, the navigation bar and the keyboard.
 */
@Composable
private fun FullScreenPage(content: @Composable () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.safeDrawingPadding()) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CasterApp(
    pendingQrScan: Boolean = false,
    onQrScanHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by MediaServerService.state.collectAsStateWithLifecycle()
    val request by PairingManager.pending.collectAsStateWithLifecycle()
    val devices by PairingManager.devices.collectAsStateWithLifecycle()
    val knownScreens by PairingManager.known.collectAsStateWithLifecycle()
    val selection by ShareSettings.state.collectAsStateWithLifecycle()
    val remotes by RemoteControl.all.collectAsStateWithLifecycle()
    val tvState by TvRemote.state.collectAsStateWithLifecycle()
    val tvHost by TvRemote.savedHost.collectAsStateWithLifecycle()
    val tvSaved by TvRemote.saved.collectAsStateWithLifecycle()

    // The PIN: asked when the app opens, and again after it has been out of sight for a while.
    var pinSet by remember { mutableStateOf(runCatching { PinLock.isSet(context) }.getOrDefault(false)) }
    var unlocked by remember { mutableStateOf(PinLock.unlocked) }   // from memory, never from a saved state
    var pinDialog by remember { mutableStateOf<String?>(null) }   // "set", "change" (asks the old PIN), "new" or "remove"
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var limitFor by rememberSaveable { mutableStateOf<String?>(null) }     // clientId of the screen being limited
    var limitPickingKind by rememberSaveable { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { PinLock.leftAt = android.os.SystemClock.elapsedRealtime() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        val left = PinLock.leftAt
        if (left != 0L && android.os.SystemClock.elapsedRealtime() - left > PinLock.RELOCK_AFTER_MS) {
            PinLock.unlocked = false
            unlocked = false
            pinDialog = null // a PIN dialog left open must not come back after the next unlock
            limitFor = null
            limitPickingKind = null
        }
        PinLock.leftAt = 0L
    }
    // Load preferences, encrypted stores, and system Wi-Fi callback concurrently off the main thread for faster cold start.
    // Guard each task so a single corrupted store or Keystore error can't cancel siblings or crash startup.
    LaunchedEffect(context) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            coroutineScope {
                launch { runCatching { ShareSettings.init(app) } }
                launch { runCatching { PairingManager.init(app) } }
                launch { runCatching { TvRemote.init(app) } }
                launch { runCatching { ResumeStore.init(app) } }
                launch { runCatching { WatchLog.init(app) } }
                launch { runCatching { ConnectionStore.init(app) } }
                launch { runCatching { mano.algo.caster.server.PlaylistStore.init(app) } }
                launch { runCatching { mano.algo.caster.tv.TvMacroStore.init(app) } }
                launch { runCatching { WifiWatcher.refresh(app) } }
            }
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(AppTab.SHARE) }
    var remoteMode by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) } // 0 = TV Remote, 1 = PC Touchpad
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var photoPicking by rememberSaveable { mutableStateOf(false) }
    var musicPicking by rememberSaveable { mutableStateOf(false) }
    var castPicking by rememberSaveable { mutableStateOf(false) }
    var showHotspotDialog by rememberSaveable { mutableStateOf(false) }
    var openQrFromShortcut by rememberSaveable { mutableStateOf(false) }

    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    var hasStorage by remember { mutableStateOf(granted(STORAGE_PERMISSION)) }

    /** Said when access to the videos is refused. Once Android stops asking, the only way back is the app's settings, so they open. */
    fun storageDenied() {
        Toast.makeText(context, "Caster needs access to your videos to share them. Allow it in the app's permissions.", Toast.LENGTH_LONG).show()
        val activity = context as? android.app.Activity
        val stoppedAsking = activity != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, STORAGE_PERMISSION)
        if (stoppedAsking) openAppSettings(context)
    }

    // Android 17+ keeps every app away from other devices on the home network until the user allows it: without this
    // the web page can't reach the phone and the TV and Chromecast can't be found.
    fun needsLocalNetwork() = Build.VERSION.SDK_INT >= LOCAL_NETWORK_SDK && !granted(LOCAL_NETWORK_PERMISSION)
    var afterLocalNetwork by remember { mutableStateOf<(() -> Unit)?>(null) }
    var runEvenIfDenied by remember { mutableStateOf(true) }
    val localNetworkPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val next = afterLocalNetwork
        afterLocalNetwork = null
        if (!ok) {
            Toast.makeText(
                context,
                "Local network access is off, so other devices can't reach Caster. Turn it on in the app's permissions.",
                Toast.LENGTH_LONG,
            ).show()
            val activity = context as? android.app.Activity
            if (activity != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, LOCAL_NETWORK_PERMISSION)) {
                openAppSettings(context) // Android won't ask again: the settings screen is the only way
            }
        }
        if (ok || runEvenIfDenied) next?.invoke()
    }
    /** Runs [next] once local network access is allowed (at once when it already is, or isn't needed on this Android). */
    fun withLocalNetwork(runIfDenied: Boolean, next: () -> Unit) {
        if (needsLocalNetwork()) {
            afterLocalNetwork = next
            runEvenIfDenied = runIfDenied
            localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            next()
        }
    }

    // Notification permission only affects whether the notification is visible; the server starts either way.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        MediaServerService.start(context)
    }
    fun startAfterLocalNetwork() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            MediaServerService.start(context)
        }
    }
    fun startAfterStorage() {
        if (NetworkUtils.resolveLocalIpv4(context) == null) {
            showHotspotDialog = true
        } else {
            withLocalNetwork(runIfDenied = true) { startAfterLocalNetwork() }
        }
    }

    // Everything the app can use is asked for as soon as it opens, so nothing fails later for a missing permission:
    // videos, photos and music (or the single storage permission on older Android), notifications, and the local network.
    val startupPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasStorage = granted(STORAGE_PERMISSION)
    }
    var askedAtStart by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (askedAtStart) return@LaunchedEffect
        askedAtStart = true
        val missing = startupPermissionList().filter { !granted(it) }
        if (missing.isNotEmpty()) startupPermissions.launch(missing.toTypedArray())
    }
    // Without storage access the page would pair fine and then show an empty gallery, so ask first.
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasStorage = ok
        if (ok) startAfterStorage() else storageDenied()
    }
    // The picker lists the gallery, so it needs the same storage permission as sharing does.
    val pickerPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasStorage = ok
        // (Asked from the "Only some" chip or from a screen's own limit: open the one that asked.)
        if (ok) { if (limitFor != null) limitPickingKind = "v" else picking = true } else storageDenied()
    }
    // Only the permission, nothing opens afterwards (the library card's "Allow video access").
    val accessPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasStorage = ok
        if (!ok) storageDenied()
    }
    // Photos and music need their own permissions on Android 13+ (older versions use the one storage permission).
    // The microphone, asked for the first time the voice button of an Android TV remote is held.
    val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) {
            Toast.makeText(context, "Voice needs the microphone. Allow it in the app's permissions.", Toast.LENGTH_LONG).show()
            val activity = context as? android.app.Activity
            if (activity != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)) {
                openAppSettings(context) // Android won't ask again
            }
        }
    }
    val extrasPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.isNotEmpty() && results.values.none { it }) {
            // Everything refused: the switch must not stay on while nothing can be listed. (Allowing only one of the two is fine.)
            ShareSettings.setShareExtras(false)
            Toast.makeText(context, "Photos and music need access to them. Allow it in the app's permissions to share them.", Toast.LENGTH_LONG).show()
        }
    }
    fun openPicker() {
        if (granted(STORAGE_PERMISSION)) picking = true else pickerPermission.launch(STORAGE_PERMISSION)
    }

    // Re-read on every resume: the user changes this in a system screen and comes back.
    var unrestricted by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var notificationsOn by remember { mutableStateOf(runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)) }
    var localNetworkOk by remember { mutableStateOf(!needsLocalNetwork()) }
    LifecycleResumeEffect(Unit) {
        unrestricted = isIgnoringBatteryOptimizations(context)
        notificationsOn = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
        localNetworkOk = !needsLocalNetwork()
        hasStorage = granted(STORAGE_PERMISSION)
        onPauseOrDispose { }
    }

    LaunchedEffect(hasStorage) {
        mano.algo.caster.server.FileDropManager.ensureLoaded(context, force = hasStorage)
    }

    // A cast picker restored after the app was killed would open with nothing shared: it only makes sense while sharing runs.
    LaunchedEffect(state) { if (state !is ServerState.Running) castPicking = false }

    // Notification dropdown is opened only when the user clicks the notification icon.
    var showAlertsMenu by remember { mutableStateOf(false) }

    // Locked: when "Connect-only" is off, block the entire app until unlocked.
    if (pinSet && !unlocked && !PinLock.isConnectOnly(context)) {
        FullScreenPage { LockScreen(attempt = { PinLock.attempt(context, it) }, onUnlocked = { PinLock.unlocked = true; unlocked = true }) }
        return
    }

    LaunchedEffect(pendingQrScan) {
        if (pendingQrScan) {
            showSettings = false
            showHistory = false
            picking = false
            photoPicking = false
            musicPicking = false
            castPicking = false
            activeTab = AppTab.TOOLS
            openQrFromShortcut = true
            onQrScanHandled()
        }
    }

    when (pinDialog) {
        "set", "new" -> SetPinDialog(
            title = if (pinDialog == "set") "Set a PIN" else "Choose the new PIN",
            onDone = { pin ->
                PinLock.set(context, pin)
                pinSet = true
                PinLock.unlocked = true
                unlocked = true
                pinDialog = null
            },
            onDismiss = { pinDialog = null },
        )
        // Changing or removing the PIN needs the PIN that is set now.
        "change" -> VerifyPinDialog(
            title = "Change the PIN",
            attempt = { PinLock.attempt(context, it) },
            onOk = { pinDialog = "new" },
            onDismiss = { pinDialog = null },
        )
        "remove" -> VerifyPinDialog(
            title = "Remove the PIN",
            attempt = { PinLock.attempt(context, it) },
            onOk = { PinLock.clear(context); pinSet = false; pinDialog = null },
            onDismiss = { pinDialog = null },
        )
    }

    // A video sent here from the gallery with "Share": start sharing if needed, then play it once a Chromecast is connected.
    val incoming by ShareIntake.pending.collectAsStateWithLifecycle()
    val incomingUrl by ShareIntake.pendingUrl.collectAsStateWithLifecycle()
    val castNow by CastController.state.collectAsStateWithLifecycle()

    var lastCastItem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(castNow.device, castNow.title) {
        if (castNow.device != null && castNow.title != null) {
            val key = "${castNow.device}:${castNow.title}"
            if (lastCastItem != key) {
                lastCastItem = key
                activeTab = AppTab.REMOTE
                remoteMode = 0
            }
        } else {
            lastCastItem = null
        }
    }
    LaunchedEffect(incoming, state, castNow.device, castNow.connecting) {
        val item = incoming ?: return@LaunchedEffect
        CastController.init(context)
        if (!CastController.state.value.available) { // no Google Play services: a Chromecast can never be connected
            Toast.makeText(context, "Chromecast needs Google Play services, which this phone doesn't have.", Toast.LENGTH_LONG).show()
            ShareIntake.clear()
            return@LaunchedEffect
        }
        when (val s = state) {
            // (Sharing is started from the dialog below, by the owner, never by another app on its own.)
            ServerState.Stopped, ServerState.Starting -> Unit
            is ServerState.Error -> {
                Toast.makeText(context, "Sharing couldn't start.", Toast.LENGTH_LONG).show()
                ShareIntake.clear()
            }
            is ServerState.Running -> if (!ShareSettings.isAllowed(item.id)) {
                Toast.makeText(context, "This video isn't one of the videos to share. Add it under \"Videos to share\" first.", Toast.LENGTH_LONG).show()
                ShareIntake.clear()
            } else if (!item.fromOutside && castNow.device != null && !castNow.connecting && CastController.cast(context, item.id, item.name, s.baseUrl)) {
                Toast.makeText(context, "Playing ${item.name} on ${castNow.device}", Toast.LENGTH_SHORT).show()
                ShareIntake.clear()
            }
        }
    }
    incoming?.let { item ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ShareIntake.clear() },
            title = { Text("Play on a Chromecast", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    if (state is ServerState.Running && item.fromOutside && castNow.device != null) {
                        "Play \"${item.name}\" on ${castNow.device}?"
                    } else if (state is ServerState.Running || state == ServerState.Starting) {
                        "\"${item.name}\" will start as soon as a Chromecast is connected. Choose one in the Chromecast card."
                    } else {
                        "\"${item.name}\" needs sharing to be on, so the Chromecast can fetch it from this phone over your Wi-Fi."
                    },
                )
            },
            confirmButton = {
                val running = state as? ServerState.Running
                if (running != null && item.fromOutside && castNow.device != null) {
                    TextButton(onClick = {
                        if (CastController.cast(context, item.id, item.name, running.baseUrl)) ShareIntake.clear()
                    }) { Text("Play") }
                }
                if (state is ServerState.Stopped) {
                    TextButton(onClick = {
                        if (QuickActionActivity.canStartHere(context)) {
                            MediaServerService.start(context)
                        } else {
                            Toast.makeText(context, "Allow Caster to read your videos first (open its permissions).", Toast.LENGTH_LONG).show()
                            ShareIntake.clear()
                        }
                    }) { Text("Start sharing") }
                }
            },
            dismissButton = { TextButton(onClick = { ShareIntake.clear() }) { Text("Cancel") } },
        )
    }
    incomingUrl?.let { shared ->
        val tvConnected = tvState is mano.algo.caster.tv.TvRemote.State.Connected
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ShareIntake.clearUrl() },
            title = { Text("Shared Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(shared.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        shared.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                CastController.init(context)
                                val ok = CastController.castExternalUrl(shared.url, shared.title)
                                Toast.makeText(
                                    context,
                                    if (ok) "Casting link…" else "Connect a Chromecast first",
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (ok) ShareIntake.clearUrl()
                            },
                        ) { Text("Cast") }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                if (tvConnected) {
                                    TvRemote.openUrl(shared.url)
                                    Toast.makeText(context, "Sent to TV", Toast.LENGTH_SHORT).show()
                                    ShareIntake.clearUrl()
                                } else {
                                    Toast.makeText(context, "Connect a TV remote first", Toast.LENGTH_SHORT).show()
                                }
                            },
                        ) { Text("Open on TV") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mano.algo.caster.server.ClipboardSync.push(shared.url, "Share")
                        Toast.makeText(context, "Copied to Clipboard Sync", Toast.LENGTH_SHORT).show()
                        ShareIntake.clearUrl()
                    },
                ) { Text("Clipboard Sync") }
            },
            dismissButton = { TextButton(onClick = { ShareIntake.clearUrl() }) { Text("Cancel") } },
        )
    }

    // The media one screen may see: chosen like "Only some", but kept with that screen.
    val limitTarget = knownScreens.firstOrNull { it.clientId == limitFor }
    LaunchedEffect(limitTarget == null) { if (limitTarget == null) { limitPickingKind = null; limitFor = null } } // the screen is gone: nothing to pick for
    if (limitPickingKind != null && limitTarget != null) {
        FullScreenPage {
            when (limitPickingKind) {
                "i" -> PhotoPickerScreen(
                    initialSelection = limitTarget.photoLimit.orEmpty(),
                    onlyShared = true,
                    onCancel = { limitPickingKind = null },
                    onDone = { ids ->
                        PairingManager.setPhotoLimit(limitTarget.clientId, ids)
                        limitPickingKind = null
                    },
                )
                "a" -> MusicPickerScreen(
                    initialSelection = limitTarget.musicLimit.orEmpty(),
                    onlyShared = true,
                    onCancel = { limitPickingKind = null },
                    onDone = { ids ->
                        PairingManager.setMusicLimit(limitTarget.clientId, ids)
                        limitPickingKind = null
                    },
                )
                else -> VideoPickerScreen(
                    initialSelection = limitTarget.limit.orEmpty(),
                    onlyShared = true,
                    onCancel = { limitPickingKind = null },
                    onDone = { ids ->
                        PairingManager.setLimit(limitTarget.clientId, ids)
                        limitPickingKind = null
                    },
                )
            }
        }
        return
    }
    if (limitTarget != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { limitFor = null },
            title = { Text("Limit ${limitTarget.label}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Videos", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (limitTarget.limit == null) "None chosen" else "${limitTarget.limit.size} chosen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { if (granted(STORAGE_PERMISSION)) limitPickingKind = "v" else pickerPermission.launch(STORAGE_PERMISSION) }) {
                            Text("Choose")
                        }
                    }
                    if (selection.shareExtras) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Photos", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (limitTarget.photoLimit == null) "None chosen" else "${limitTarget.photoLimit.size} chosen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { limitPickingKind = "i" }) {
                                Text("Choose")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Music", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (limitTarget.musicLimit == null) "None chosen" else "${limitTarget.musicLimit.size} chosen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { limitPickingKind = "a" }) {
                                Text("Choose")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { limitFor = null }) { Text("Done") } },
            dismissButton = {
                if (limitTarget.hasAnyLimit()) {
                    TextButton(onClick = { PairingManager.clearLimit(limitTarget.clientId); limitFor = null }) { Text("Remove limit") }
                }
            },
        )
    }

    if (picking) {
        FullScreenPage {
            VideoPickerScreen(
                initialSelection = selection.ids,
                onCancel = { picking = false },
                onDone = { ids ->
                    ShareSettings.setSelected(ids)
                    ShareSettings.setMode(ShareMode.SELECTED)
                    picking = false
                },
            )
        }
        return
    }

    if (photoPicking) {
        FullScreenPage {
            PhotoPickerScreen(
                initialSelection = selection.photoIds,
                onCancel = { photoPicking = false },
                onDone = { ids ->
                    ShareSettings.setPhotoSelected(ids)
                    ShareSettings.setPhotoMode(ShareMode.SELECTED)
                    photoPicking = false
                },
            )
        }
        return
    }

    if (musicPicking) {
        FullScreenPage {
            MusicPickerScreen(
                initialSelection = selection.musicIds,
                onCancel = { musicPicking = false },
                onDone = { ids ->
                    ShareSettings.setMusicSelected(ids)
                    ShareSettings.setMusicMode(ShareMode.SELECTED)
                    musicPicking = false
                },
            )
        }
        return
    }

    if (castPicking) {
        FullScreenPage {
            CastPickerScreen(
                onCancel = { castPicking = false },
                onPick = { id, name, kind ->
                    val running = state as? ServerState.Running
                    if (running != null) {
                        CastController.cast(context, id, name, running.baseUrl, kind)
                        activeTab = AppTab.REMOTE
                        remoteMode = 0
                    } else {
                        Toast.makeText(context, "Sharing has stopped. Start sharing, then choose again.", Toast.LENGTH_LONG).show()
                    }
                    castPicking = false
                },
                onPlayAll = { items, shuffle ->
                    val running = state as? ServerState.Running
                    if (running != null) {
                        val list = if (shuffle) items.shuffled() else items
                        CastController.castPlaylist(context, list, 0, running.baseUrl)
                        activeTab = AppTab.REMOTE
                        remoteMode = 0
                    } else {
                        Toast.makeText(context, "Sharing has stopped. Start sharing, then choose again.", Toast.LENGTH_LONG).show()
                    }
                    castPicking = false
                },
            )
        }
        return
    }

    val sshState by SshSession.state.collectAsStateWithLifecycle()
    val rdpState by RdpSession.state.collectAsStateWithLifecycle()
    val vncState by VncSession.state.collectAsStateWithLifecycle()
    val telnetState by TelnetSession.state.collectAsStateWithLifecycle()
    var fileSessionActive by remember { mutableStateOf(false) }
    val fullScreenSession = activeTab == AppTab.CONNECT && (
        sshState !is SshSession.State.Idle ||
            rdpState !is RdpSession.State.Idle ||
            vncState !is VncSession.State.Idle ||
            telnetState !is TelnetSession.State.Idle ||
            fileSessionActive
        )

    fun castMediaItem(id: Long, name: String, kind: String) {
        val running = state as? ServerState.Running
        CastController.init(context)
        when {
            !CastController.state.value.available ->
                Toast.makeText(context, "Chromecast needs Google Play services, which this phone doesn't have.", Toast.LENGTH_LONG).show()
            running == null -> Toast.makeText(context, "Start sharing first.", Toast.LENGTH_SHORT).show()
            castNow.device == null -> {
                if (kind == "v") ShareIntake.offer(id, name)
                CastController.requestChooser()
            }
            CastController.cast(context, id, name, running.baseUrl, kind) -> {
                val verb = if (kind == "i") "Showing" else "Playing"
                Toast.makeText(context, "$verb $name on ${castNow.device}", Toast.LENGTH_SHORT).show()
                activeTab = AppTab.REMOTE
                remoteMode = 0
            }
        }
    }

    if (activeTab != AppTab.SHARE && !fullScreenSession) {
        BackHandler { activeTab = AppTab.SHARE }
    }

    if (showHistory) {
        BackHandler { showHistory = false }
        FullScreenPage {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showHistory = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Watch history", style = MaterialTheme.typography.headlineMedium)
                }
                val history by WatchLog.entries.collectAsStateWithLifecycle()
                val historyOn by WatchLog.enabled.collectAsStateWithLifecycle()
                HistoryScreen(history, historyOn, WatchLog::setEnabled, WatchLog::clear, Modifier.weight(1f))
            }
        }
        return
    }

    // Settings has a page of its own, opened by the gear on Home; the back gesture comes back to Home.
    if (showSettings) {
        BackHandler { showSettings = false }
        FullScreenPage {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showSettings = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                }
                SettingsScreen(
                    state = state,
                    preferredPort = selection.port,
                    onSavePort = ShareSettings::setPort,
                    preferredName = selection.hostname,
                    onSaveName = ShareSettings::setHostname,
                    shareExtras = selection.shareExtras,
                    onShareExtras = { on ->
                        ShareSettings.setShareExtras(on)
                        val needed = EXTRAS_PERMISSIONS.filter { !granted(it) }
                        if (on && needed.isNotEmpty()) extrasPermission.launch(needed.toTypedArray())
                    },
                    autoStopMinutes = selection.autoStopMinutes,
                    onAutoStop = ShareSettings::setAutoStopMinutes,
                    onCopy = { copyToClipboard(context, it) },
                    onShare = { shareAddress(context, it) },
                    lockOn = pinSet,
                    onSetPin = { pinDialog = if (pinSet) "change" else "set" },
                    onRemovePin = { pinDialog = "remove" },
                    onClearResume = {
                        ResumeStore.clear()
                        Toast.makeText(context, "Resume points forgotten", Toast.LENGTH_SHORT).show()
                    },
                    wifiOffer = selection.wifiOffer,
                    onWifiOffer = { on ->
                        ShareSettings.setWifiOffer(on)
                        WifiWatcher.refresh(context)
                    },
                    stopOnWifiLost = selection.stopOnWifiLost,
                    onStopOnWifiLost = { on ->
                        ShareSettings.setStopOnWifiLost(on)
                        WifiWatcher.refresh(context)
                    },
                    password = selection.password,
                    onSetPassword = ShareSettings::setPassword,
                    modifier = Modifier.weight(1f).imePadding(),
                )
            }
        }
        return
    }

    val pagerState = rememberPagerState(initialPage = activeTab.ordinal) { AppTab.entries.size }

    LaunchedEffect(activeTab) {
        if (pagerState.currentPage != activeTab.ordinal) {
            pagerState.animateScrollToPage(activeTab.ordinal)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { settled ->
                val target = AppTab.entries[settled]
                if (activeTab != target) activeTab = target
            }
    }

    val sharingLive = state is ServerState.Running
    val tvConnected = tvState is TvRemote.State.Connected
    val pcRemoteMode by PcRemoteController.mode.collectAsStateWithLifecycle()
    val btHidState by BluetoothHidController.state.collectAsStateWithLifecycle()
    val wifiFileState by PcWifiFileBridge.state.collectAsStateWithLifecycle()
    val dongleState by PcWifiDongleController.state.collectAsStateWithLifecycle()
    val pcConnected = when (pcRemoteMode) {
        PcRemoteController.Mode.BLUETOOTH -> btHidState is BluetoothHidController.State.Connected
        PcRemoteController.Mode.WIFI_FILE -> wifiFileState is PcWifiFileBridge.State.Connected
        PcRemoteController.Mode.WIFI_DONGLE -> dongleState is PcWifiDongleController.State.Connected
    }
    val nowMs = System.currentTimeMillis()
    val tvOrCastConnected = tvConnected || castNow.device != null || remotes.any { nowMs - it.reportedAt < RemoteControl.FRESH_MS * 2 }
    var remoteOverlayOpen by remember { mutableStateOf(false) }
    val serverConnected = sshState is SshSession.State.Connected ||
        rdpState is RdpSession.State.Connected ||
        vncState is VncSession.State.Connected ||
        telnetState is TelnetSession.State.Connected

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.displayCutout),
        topBar = {
            if (!fullScreenSession) {
                val scheme = MaterialTheme.colorScheme
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.background)
                        .windowInsetsPadding(
                            WindowInsets.statusBars.union(
                                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                            ),
                        )
                        .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Brush.linearGradient(listOf(Indigo40, WebDavCyan))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_caster_logo),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        "Caster",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    val alerts = remember(notificationsOn, localNetworkOk) {
                        buildList {
                            if (!notificationsOn) {
                                add(
                                    SetupWarning(
                                        title = "Notifications are off",
                                        text = "Without them you won't see a TV asking to connect while another app is open, and the request runs out.",
                                        button = "Turn on",
                                        onClick = { openNotificationSettings(context) },
                                    ),
                                )
                            }
                            if (!localNetworkOk) {
                                add(
                                    SetupWarning(
                                        title = "Local network access is off",
                                        text = "Android is blocking this phone from other devices on your Wi-Fi, so TVs and Chromecasts can't reach it.",
                                        button = "Allow",
                                        onClick = { openAppSettings(context) },
                                    ),
                                )
                            }
                        }
                    }
                    val hasAlerts = (sharingLive && request != null) || alerts.isNotEmpty() || !unrestricted

                    when (state) {
                        is ServerState.Running -> StatusPill("Live", LiveGreen, pulsing = true)
                        is ServerState.Error -> StatusPill("Problem", scheme.error, pulsing = false)
                        ServerState.Starting -> StatusPill("Starting", WarnAmber, pulsing = true)
                        ServerState.Stopped -> StatusPill("Off", scheme.outline, pulsing = false)
                    }
                    Box {
                        Surface(
                            onClick = { showAlertsMenu = true },
                            shape = CircleShape,
                            color = scheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = "Alerts",
                                    tint = if (hasAlerts) WarnAmber else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                                if (hasAlerts) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(7.dp)
                                            .size(7.dp)
                                            .background(scheme.error, CircleShape),
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = showAlertsMenu,
                            onDismissRequest = { showAlertsMenu = false },
                            modifier = Modifier.widthIn(min = 280.dp, max = 340.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!hasAlerts) {
                                    Text(
                                        "No alerts — everything is ready.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    if (sharingLive) {
                                        request?.let { req ->
                                            PairingCard(
                                                request = req,
                                                onApprove = {
                                                    showAlertsMenu = false
                                                    PairingManager.approve()
                                                },
                                                onDeny = {
                                                    showAlertsMenu = false
                                                    PairingManager.deny()
                                                },
                                            )
                                        }
                                    }
                                    alerts.forEach { warning ->
                                        key(warning.title) {
                                            SetupWarningCard(
                                                SetupWarning(
                                                    title = warning.title,
                                                    text = warning.text,
                                                    button = warning.button,
                                                    onClick = {
                                                        showAlertsMenu = false
                                                        warning.onClick()
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                    if (!unrestricted) {
                                        BatteryCard(
                                            onAllow = {
                                                showAlertsMenu = false
                                                requestBatteryExemption(context)
                                            },
                                            onSettings = {
                                                showAlertsMenu = false
                                                openBatteryScreen(context)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(
                        onClick = { showSettings = true },
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (!fullScreenSession && !(activeTab == AppTab.REMOTE && remoteOverlayOpen)) {
                val scheme = MaterialTheme.colorScheme
                val haptic = LocalHapticFeedback.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.navigationBars.union(
                                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                            ),
                        )
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.surfaceContainerHigh.copy(alpha = 0.96f),
                        border = BorderStroke(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(
                                    Indigo40.copy(alpha = 0.32f),
                                    WebDavCyan.copy(alpha = 0.32f),
                                ),
                            ),
                        ),
                        shadowElevation = 18.dp,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val showDot = when (tab) {
                                    AppTab.SHARE -> sharingLive
                                    AppTab.REMOTE -> tvOrCastConnected || pcConnected
                                    AppTab.CONNECT -> serverConnected
                                    AppTab.TOOLS -> false
                                }
                                val icon = when (tab) {
                                    AppTab.SHARE -> Icons.Filled.Home
                                    AppTab.REMOTE -> RemoteIcon
                                    AppTab.CONNECT -> Icons.AutoMirrored.Filled.List
                                    AppTab.TOOLS -> Icons.Filled.Build
                                }
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected) 1.05f else 0.96f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "footerIconScale",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(if (selected) 1.45f else 1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .then(
                                            if (selected) {
                                                Modifier.background(Brush.horizontalGradient(listOf(Indigo40, WebDavCyan)))
                                            } else Modifier,
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            activeTab = tab
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                    ) {
                                        Box {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = tab.label,
                                                tint = if (selected) Color.White else scheme.onSurfaceVariant.copy(alpha = 0.78f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                            if (showDot && !selected) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(6.dp)
                                                        .background(LiveGreen, CircleShape),
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !fullScreenSession,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        ) { page ->
            when (AppTab.entries[page]) {
                AppTab.SHARE -> HomeScreen(
                    state = state,
                    devices = devices,
                    known = knownScreens,
                    selection = selection,
                    hasStorage = hasStorage,
                    onStart = { if (granted(STORAGE_PERMISSION)) startAfterStorage() else storagePermission.launch(STORAGE_PERMISSION) },
                    onStop = { MediaServerService.stop(context) },
                    onCastChoose = { withLocalNetwork(runIfDenied = true) { castPicking = true } },
                    onDisconnect = PairingManager::revoke,
                    onDisconnectAll = PairingManager::revokeAll,
                    onClearScreens = PairingManager::clearUnlimited,
                    onAll = { ShareSettings.setMode(ShareMode.ALL) },
                    onSelected = {
                        if (selection.ids.isEmpty()) openPicker() else ShareSettings.setMode(ShareMode.SELECTED)
                    },
                    onChoose = { openPicker() },
                    onRemoveChosen = { id -> ShareSettings.setSelected(selection.ids - id) },
                    onPlayChosen = { id, name -> castMediaItem(id, name, "v") },
                    onFoldersMode = { ShareSettings.setMode(ShareMode.FOLDERS) },
                    onAllowAccess = { if (!granted(STORAGE_PERMISSION)) accessPermission.launch(STORAGE_PERMISSION) },
                    onSaveFolders = { ids ->
                        ShareSettings.setFolders(ids)
                        ShareSettings.setMode(ShareMode.FOLDERS)
                    },
                    onPhotoFoldersMode = { ShareSettings.setPhotoMode(ShareMode.FOLDERS) },
                    onPhotoSelectedMode = {
                        if (selection.photoIds.isEmpty()) photoPicking = true else ShareSettings.setPhotoMode(ShareMode.SELECTED)
                    },
                    onChoosePhotos = { photoPicking = true },
                    onRemovePhoto = { id -> ShareSettings.setPhotoSelected(selection.photoIds - id) },
                    onPlayPhoto = { id, name -> castMediaItem(id, name, "i") },
                    onSavePhotoFolders = { ids ->
                        ShareSettings.setPhotoFolders(ids)
                        ShareSettings.setPhotoMode(ShareMode.FOLDERS)
                    },
                    onMusicFoldersMode = { ShareSettings.setMusicMode(ShareMode.FOLDERS) },
                    onMusicSelectedMode = {
                        if (selection.musicIds.isEmpty()) musicPicking = true else ShareSettings.setMusicMode(ShareMode.SELECTED)
                    },
                    onChooseMusic = { musicPicking = true },
                    onRemoveMusic = { id -> ShareSettings.setMusicSelected(selection.musicIds - id) },
                    onPlayMusic = { id, name -> castMediaItem(id, name, "a") },
                    onSaveMusicFolders = { ids ->
                        ShareSettings.setMusicFolders(ids)
                        ShareSettings.setMusicMode(ShareMode.FOLDERS)
                    },
                    onLimitScreen = { limitFor = it.clientId },
                )

                AppTab.REMOTE -> Column(modifier = Modifier.fillMaxSize()) {
                    LaunchedEffect(activeTab) {
                        if (activeTab == AppTab.REMOTE) {
                            if (BluetoothHidController.hasConnectPermission(context)) {
                                BluetoothHidController.init(context)
                            }
                        } else {
                            remoteOverlayOpen = false
                        }
                    }
                    val modeSwitcher: (@Composable () -> Unit) = {
                        RemoteModePill(
                            remoteMode = remoteMode,
                            onSelect = { remoteMode = it },
                        )
                    }
                    if (remoteMode == 0) {
                        val tvFound by TvRemote.found.collectAsStateWithLifecycle()
                        val tvScanning by TvRemote.scanning.collectAsStateWithLifecycle()
                        val tvVolume by TvRemote.volume.collectAsStateWithLifecycle()
                        val tvVoiceError by TvRemote.voiceError.collectAsStateWithLifecycle()
                        RemoteScreen(
                            state = tvState,
                            savedHost = tvHost,
                            found = tvFound,
                            saved = tvSaved,
                            scanning = tvScanning,
                            shareUrl = (state as? ServerState.Running)?.baseUrl,
                            remotes = remotes,
                            onRemote = RemoteControl::send,
                            onWake = { address, mac ->
                                withLocalNetwork(runIfDenied = false) {
                                    if (TvRemote.wake(context, address, mac)) {
                                        Toast.makeText(context, "Sent the turn-on signal to $address", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "The TV's MAC address isn't known yet.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onForget = { address -> TvRemote.forget(context, address) },
                            onConnect = { host -> withLocalNetwork(runIfDenied = false) { TvRemote.connect(context, host) } },
                            onConnectAdb = { host -> withLocalNetwork(runIfDenied = false) { TvRemote.connectAdb(context, host) } },
                            onSubmitPin = { pin -> TvRemote.submitPin(context, pin) },
                            onDisconnect = TvRemote::disconnect,
                            onScan = { withLocalNetwork(runIfDenied = false) { TvRemote.scan(context) } },
                            onOpenBrowser = TvRemote::openBrowser,
                            volume = tvVolume,
                            onEnableVolume = { TvRemote.enableVolume(context) },
                            onKey = TvRemote::key,
                            onTyped = TvRemote::typed,
                            onOpenCaster = TvRemote::openUrl,
                            voiceError = tvVoiceError,
                            onVoiceStart = {
                                if (granted(Manifest.permission.RECORD_AUDIO)) {
                                    TvRemote.voiceStart()
                                } else {
                                    recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                                    false
                                }
                            },
                            onVoiceEnd = TvRemote::voiceEnd,
                            modeSwitcher = modeSwitcher,
                            onOverlayOpenChange = { remoteOverlayOpen = it },
                            modifier = Modifier.weight(1f).imePadding(),
                        )
                    } else {
                        PcTouchpadScreen(
                            modeSwitcher = modeSwitcher,
                            onOverlayOpenChange = { remoteOverlayOpen = it },
                            modifier = Modifier.weight(1f).imePadding(),
                        )
                    }
                }

                AppTab.CONNECT -> {
                    if (pinSet && !unlocked && PinLock.isConnectOnly(context)) {
                        LockScreen(
                            attempt = { PinLock.attempt(context, it) },
                            onUnlocked = { PinLock.unlocked = true; unlocked = true },
                        )
                    } else {
                        ConnectionsScreen(
                            onBack = null,
                            onFileSessionChange = { fileSessionActive = it },
                        )
                    }
                }

                AppTab.TOOLS -> ToolsScreen(
                    onOpenSettings = { showSettings = true },
                    onOpenHistory = { showHistory = true },
                    onSavedToConnect = { activeTab = AppTab.CONNECT },
                    autoOpenQrScanner = openQrFromShortcut,
                    onAutoOpenQrScannerHandled = { openQrFromShortcut = false },
                )
            }
        }
    }

    if (showHotspotDialog) {
        AlertDialog(
            onDismissRequest = { showHotspotDialog = false },
            title = { Text("No Wi-Fi or hotspot", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("Connect to a Wi-Fi network, or turn on Mobile Hotspot so other devices can reach Caster.") },
            confirmButton = {
                TextButton(onClick = {
                    showHotspotDialog = false
                    try {
                        context.startActivity(Intent("android.settings.TETHER_SETTINGS"))
                    } catch (e: ActivityNotFoundException) {
                        context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                    }
                }) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = { showHotspotDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun RemoteModePill(
    remoteMode: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth().height(42.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val activePillBrush = remember { Brush.horizontalGradient(listOf(Indigo40, WebDavCyan)) }
            val modeLabels = remember { listOf("TV Remote", "PC Remote") }
            modeLabels.forEachIndexed { idx, label ->
                val isSel = remoteMode == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .then(
                            if (isSel) {
                                Modifier.background(activePillBrush)
                            } else Modifier,
                        )
                        .clickable { onSelect(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSel) Color.White else scheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
