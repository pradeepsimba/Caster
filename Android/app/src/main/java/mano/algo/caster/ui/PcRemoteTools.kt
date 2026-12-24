package mano.algo.caster.ui

import android.content.Context
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcReverseStream
import mano.algo.caster.remote.PcTools
import mano.algo.caster.remote.PcWifiFileBridge
import mano.algo.caster.remote.TiltPointer

/**
 * "PC tools" panel of the PC touchpad screen (Wi-Fi mode): tilt-to-move mouse, PC camera view, blank screen,
 * brightness, task manager and app launcher.
 */
@Composable
fun PcToolsCard(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var showTasks by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    var showGamepad by remember { mutableStateOf(false) }
    val gamepadCapable by PcWifiFileBridge.gamepadCapable.collectAsStateWithLifecycle()
    var tiltOn by remember { mutableStateOf(false) }
    var tiltLevel by remember { mutableIntStateOf(1) }
    var recenterTick by remember { mutableIntStateOf(0) }
    var tiltMissing by remember { mutableStateOf(false) }
    val source by PcReverseStream.screenSource.collectAsStateWithLifecycle()
    val liveOn by PcReverseStream.screenActive.collectAsStateWithLifecycle()

    TiltMouseEffect(
        enabled = tiltOn && isConnected,
        sensitivity = TILT_LEVELS[tiltLevel].second,
        recenterTick = recenterTick,
        onUnavailable = {
            tiltOn = false
            tiltMissing = true
        },
    )

    // Felt at once, before the PC has had time to react.
    fun system(action: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        PcRemoteController.sendSystemAction(action)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text("PC tools", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (isConnected) "Control and look after the computer" else "Connect to a computer to use these",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(
                    icon = DeckIcons.tilt,
                    title = "Tilt mouse",
                    detail = if (tiltOn) "On" else "Move by tilting",
                    enabled = isConnected,
                    selected = tiltOn,
                    modifier = Modifier.weight(1f),
                    onClick = { tiltOn = !tiltOn; tiltMissing = false },
                )
                ToolTile(
                    icon = DeckIcons.camera,
                    title = "PC camera",
                    detail = if (source == "webcam") "On" else "See the webcam",
                    enabled = isConnected,
                    selected = source == "webcam",
                    modifier = Modifier.weight(1f),
                    onClick = { PcReverseStream.setScreenSource(if (source == "webcam") "screen" else "webcam") },
                )
                ToolTile(
                    icon = DeckIcons.blank,
                    title = "Blank screen",
                    detail = "Turn display off",
                    enabled = isConnected,
                    modifier = Modifier.weight(1f),
                    onClick = { system("blank") },
                )
            }

            if (tiltOn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TILT_LEVELS.forEachIndexed { i, (label, _) ->
                        FilterChip(selected = tiltLevel == i, onClick = { tiltLevel = i }, label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { recenterTick++ }) { Text("Recenter") }
                }
            }
            if (tiltMissing) {
                Text(
                    "This phone has no rotation sensor, so tilt control is not available.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            }
            if (source == "webcam") {
                Text(
                    if (liveOn) "Showing the PC's camera in the live view." else "Turn on Live View (the screen icon at the top) to see the PC's camera.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHigh) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(DeckIcons.brightness, contentDescription = null, modifier = Modifier.size(22.dp), tint = scheme.primary)
                    Text("Brightness", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    FilledTonalButton(
                        enabled = isConnected,
                        onClick = { system("brightness_down") },
                        modifier = Modifier.semantics { contentDescription = "Brightness down" },
                    ) { Text("−", style = MaterialTheme.typography.titleMedium) }
                    FilledTonalButton(
                        enabled = isConnected,
                        onClick = { system("brightness_up") },
                        modifier = Modifier.semantics { contentDescription = "Brightness up" },
                    ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(
                    icon = DeckIcons.tasks,
                    title = "Task manager",
                    detail = "Close programs",
                    enabled = isConnected,
                    modifier = Modifier.weight(1f),
                    onClick = { showTasks = true },
                )
                ToolTile(
                    icon = DeckIcons.overview,
                    title = "Apps",
                    detail = "Start a program",
                    enabled = isConnected,
                    modifier = Modifier.weight(1f),
                    onClick = { showApps = true },
                )
                ToolTile(
                    icon = DeckIcons.gamepad,
                    title = "Gamepad",
                    detail = "Game controller",
                    enabled = isConnected && gamepadCapable,
                    modifier = Modifier.weight(1f),
                    onClick = { showGamepad = true },
                )
            }
            if (isConnected && !gamepadCapable) {
                Text(
                    "The game controller needs the latest Caster PC app.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showTasks) TaskManagerDialog(onDismiss = { showTasks = false })
    if (showApps) AppsDialog(onDismiss = { showApps = false })
    if (showGamepad) PcGamepadScreen(onClose = { showGamepad = false })
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    title: String,
    detail: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        modifier = modifier.alpha(if (enabled) 1f else 0.45f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (selected) scheme.onPrimaryContainer else scheme.primary,
            )
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val TILT_LEVELS = listOf("Low" to 0.6f, "Medium" to 1.0f, "High" to 1.8f)

/** Listens to the phone's orientation while [enabled] and sends the pointer movement it implies. */
@Composable
private fun TiltMouseEffect(enabled: Boolean, sensitivity: Float, recenterTick: Int, onUnavailable: () -> Unit) {
    val context = LocalContext.current
    val pointer = remember { TiltPointer() }
    pointer.sensitivity = sensitivity
    LaunchedEffect(recenterTick) { pointer.recenter() }
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (manager == null || sensor == null) {
            onUnavailable()
            return@DisposableEffect onDispose { }
        }
        pointer.recenter()
        val q = FloatArray(4)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getQuaternionFromVector(q, event.values)
                val (dx, dy) = pointer.step(q)
                if (dx != 0 || dy != 0) PcRemoteController.sendMouseMove(dx, dy)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
}

private enum class TaskSort(val label: String) { CPU("CPU"), MEMORY("Memory"), NAME("Name") }

@Composable
private fun TaskManagerDialog(onDismiss: () -> Unit) {
    DisposableEffect(Unit) {
        PcTools.setWantTasks(true)
        PcRemoteController.sendToolsNow()
        onDispose { PcTools.setWantTasks(false) }
    }
    val procs by PcTools.processes.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(TaskSort.CPU) }
    var toKill by remember { mutableStateOf<PcTools.Proc?>(null) }
    val shown = remember(procs, query, sort) {
        val found = if (query.isBlank()) procs else procs.filter { it.name.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            TaskSort.CPU -> found.sortedByDescending { it.cpu }
            TaskSort.MEMORY -> found.sortedByDescending { it.mem }
            TaskSort.NAME -> found.sortedBy { it.name.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(DeckIcons.tasks, contentDescription = null) },
        title = { Text("Task manager") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchField(query, "Search programs") { query = it }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskSort.entries.forEach { s ->
                        FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                    }
                }
                if (procs.isEmpty()) Waiting("Reading the running programs…")
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                    items(shown, key = { it.pid }) { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Initial(p.name)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "CPU ${"%.1f".format(p.cpu)}% · RAM ${"%.1f".format(p.mem)}% · PID ${p.pid}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { toKill = p }) {
                                Icon(DeckIcons.close, contentDescription = "Close ${p.name}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
    toKill?.let { p ->
        AlertDialog(
            onDismissRequest = { toKill = null },
            title = { Text("Close ${p.name}?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("The PC will force-close this program (PID ${p.pid}). Unsaved work in it is lost.") },
            confirmButton = {
                TextButton(onClick = { PcTools.killOnPc(p.pid); toKill = null }) {
                    Text("Close it", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { toKill = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AppsDialog(onDismiss: () -> Unit) {
    DisposableEffect(Unit) {
        PcTools.setWantApps(true)
        PcRemoteController.sendToolsNow()
        onDispose { PcTools.setWantApps(false) }
    }
    val apps by PcTools.apps.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(DeckIcons.overview, contentDescription = null) },
        title = { Text("Start an app on the PC", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchField(query, "Search apps") { query = it }
                if (apps.isEmpty()) {
                    Waiting("Reading the app list…")
                } else {
                    Text(
                        "${shown.size} apps · tap to start",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(shown, key = { it }) { name ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    PcTools.launchOnPc(name)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Initial(name)
                            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SearchField(query: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Clear search") } }
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Waiting(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The first letter of a program's name, in place of an icon the phone does not have. */
@Composable
private fun Initial(name: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(
            name.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private enum class InputMode { TYPE, COMMAND, LINK }

/**
 * The text field under the shortcut deck. It types live on the PC ([liveField]) unless one of the buttons below turns it
 * into a command line or a link box, whose text stays on the phone until it is sent.
 */
@Composable
fun PcInputBar(pcApp: Boolean, isConnected: Boolean, liveField: @Composable () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(InputMode.TYPE) }
    var command by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    val log by PcTools.runLog.collectAsStateWithLifecycle()
    // Commands and links need the PC app.
    val shown = if (pcApp) mode else InputMode.TYPE
    val validLink = PcTools.validWebLink(link) != null

    fun send() {
        if (!isConnected) return
        if (shown == InputMode.COMMAND && command.isNotBlank()) {
            if (PcTools.runOnPc(command) != null) command = ""
        } else if (shown == InputMode.LINK && validLink) {
            if (PcTools.openLinkOnPc(link)) link = ""
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (shown == InputMode.TYPE) {
            liveField()
        } else {
            val isCommand = shown == InputMode.COMMAND
            val badLink = !isCommand && link.isNotBlank() && !validLink
            OutlinedTextField(
                value = if (isCommand) command else link,
                onValueChange = { if (isCommand) command = it else link = it },
                singleLine = true,
                enabled = isConnected,
                isError = badLink,
                placeholder = { Text(if (isCommand) "Command to run on the PC" else "https://… to open on the PC", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingText = if (badLink) {
                    { Text("Only http:// and https:// links can be opened.", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    imeAction = if (isCommand) ImeAction.Send else ImeAction.Go,
                    keyboardType = if (isCommand) KeyboardType.Ascii else KeyboardType.Uri,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onSend = { send() }, onGo = { send() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = isConnected && if (isCommand) command.isNotBlank() else validLink,
                onClick = { send() },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(if (isCommand) DeckIcons.terminal else DeckIcons.link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isCommand) "Run on PC" else "Open on PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (pcApp) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeButton(
                    icon = DeckIcons.terminal,
                    title = "Run command",
                    selected = shown == InputMode.COMMAND,
                    modifier = Modifier.weight(1f),
                    onClick = { mode = if (shown == InputMode.COMMAND) InputMode.TYPE else InputMode.COMMAND },
                )
                ModeButton(
                    icon = DeckIcons.link,
                    title = "Open link",
                    selected = shown == InputMode.LINK,
                    modifier = Modifier.weight(1f),
                    onClick = { mode = if (shown == InputMode.LINK) InputMode.TYPE else InputMode.LINK },
                )
            }
        }

        if (shown == InputMode.COMMAND) {
            Text(
                "Runs once and shows what it prints (30 s limit). The PC app must have \"Allow the phone to run commands\" switched on.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (log.isNotEmpty()) {
                TextButton(onClick = { PcTools.clearRunLog() }) { Text("Clear output") }
                RunLog(log)
            }
        }
    }
}

/** Switches the text field to [title]; tapping the selected one goes back to live typing. */
@Composable
private fun ModeButton(icon: ImageVector, title: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val content = if (selected) scheme.onPrimaryContainer else scheme.onSurface
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.height(56.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = if (selected) content else scheme.primary)
            Text(title, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RunLog(log: List<PcTools.RunEntry>) {
    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
        items(log, key = { it.id }) { e ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("> ${e.command}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        !e.done -> "Running…"
                        e.output.isBlank() -> if (e.error) "(no output)" else "(no output) exit ${e.exit}"
                        else -> e.output
                    } + when {
                        e.timedOut -> "\n[stopped after 30 s]"
                        e.truncated -> "\n[output cut]"
                        e.done && !e.error && e.exit != 0 && e.output.isNotBlank() -> "\n[exit ${e.exit}]"
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (e.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
