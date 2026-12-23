package mano.algo.caster.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcReverseStream
import mano.algo.caster.remote.PcTools
import mano.algo.caster.remote.TiltPointer

/**
 * "PC tools" panel of the PC touchpad screen (Wi-Fi mode): tilt-to-move mouse, PC camera view, brightness,
 * blank screen, open a link on the PC, task manager, app launcher and run-a-command.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PcToolsCard(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var showLink by remember { mutableStateOf(false) }
    var showTasks by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    var showRun by remember { mutableStateOf(false) }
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

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("PC tools", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = tiltOn,
                    enabled = isConnected,
                    onClick = { tiltOn = !tiltOn; tiltMissing = false },
                    label = { Text(if (tiltOn) "Tilt mouse: ON" else "Tilt mouse") },
                )
                if (tiltOn) {
                    TILT_LEVELS.forEachIndexed { i, (label, _) ->
                        FilterChip(selected = tiltLevel == i, onClick = { tiltLevel = i }, label = { Text(label) })
                    }
                    OutlinedButton(shape = RoundedCornerShape(12.dp), onClick = { recenterTick++ }) { Text("Recenter") }
                }
                FilterChip(
                    selected = source == "webcam",
                    enabled = isConnected,
                    onClick = { PcReverseStream.setScreenSource(if (source == "webcam") "screen" else "webcam") },
                    label = { Text(if (source == "webcam") "PC camera view: ON" else "PC camera view") },
                )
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
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendSystemAction("brightness_down") },
                ) { Text("Brightness −") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendSystemAction("brightness_up") },
                ) { Text("Brightness +") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendSystemAction("blank") },
                ) { Text("Blank screen") }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(enabled = isConnected, shape = RoundedCornerShape(12.dp), onClick = { showLink = true }) { Text("Open link on PC") }
                OutlinedButton(enabled = isConnected, shape = RoundedCornerShape(12.dp), onClick = { showTasks = true }) { Text("Task manager") }
                OutlinedButton(enabled = isConnected, shape = RoundedCornerShape(12.dp), onClick = { showApps = true }) { Text("Apps") }
                OutlinedButton(enabled = isConnected, shape = RoundedCornerShape(12.dp), onClick = { showRun = true }) { Text("Run command") }
            }
        }
    }

    if (showLink) OpenLinkDialog(onDismiss = { showLink = false })
    if (showTasks) TaskManagerDialog(onDismiss = { showTasks = false })
    if (showApps) AppsDialog(onDismiss = { showApps = false })
    if (showRun) RunCommandDialog(onDismiss = { showRun = false })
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

@Composable
private fun OpenLinkDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val valid = PcTools.validWebLink(text) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open a link on the PC") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("https://…") },
                    isError = text.isNotBlank() && !valid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (text.isNotBlank() && !valid) {
                    Text("Only http:// and https:// links can be opened.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { if (PcTools.openLinkOnPc(text)) onDismiss() }) { Text("Open on PC") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TaskManagerDialog(onDismiss: () -> Unit) {
    DisposableEffect(Unit) {
        PcTools.setWantTasks(true)
        onDispose { PcTools.setWantTasks(false) }
    }
    val procs by PcTools.processes.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var toKill by remember { mutableStateOf<PcTools.Proc?>(null) }
    val shown = remember(procs, query) {
        if (query.isBlank()) procs else procs.filter { it.name.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Task manager") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Search") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (procs.isEmpty()) {
                    Text("Waiting for the PC…", style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(shown, key = { it.pid }) { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(
                                    "PID ${p.pid} · CPU ${"%.1f".format(p.cpu)}% · RAM ${"%.1f".format(p.mem)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { toKill = p }) { Text("Close", color = MaterialTheme.colorScheme.error) }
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
            title = { Text("Close ${p.name}?") },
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
        onDispose { PcTools.setWantApps(false) }
    }
    val apps by PcTools.apps.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start an app on the PC") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Search") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (apps.isEmpty()) {
                    Text("Waiting for the PC's app list…", style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(shown, key = { it }) { name ->
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    PcTools.launchOnPc(name)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun RunCommandDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val log by PcTools.runLog.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run a command on the PC") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Runs once and shows what it prints (30 s limit). The PC app must have \"Allow the phone to run commands\" switched on.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Command") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = text.isNotBlank(),
                        onClick = { if (PcTools.runOnPc(text) != null) text = "" },
                    ) { Text("Run") }
                    TextButton(enabled = log.isNotEmpty(), onClick = { PcTools.clearRunLog() }) { Text("Clear") }
                }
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
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
