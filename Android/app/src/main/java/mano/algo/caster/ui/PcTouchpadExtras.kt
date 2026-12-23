package mano.algo.caster.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcReverseStream
import mano.algo.caster.ui.viewmodel.PcRemoteViewModel
import org.json.JSONObject

/**
 * Modular panel for [PcTouchpadScreen] providing:
 * - Drag-and-drop lock & middle-click
 * - Presentation / slideshow remote controls
 * - PC Power & Window Switcher actions
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PcPresentationAndSystemCard(
    viewModel: PcRemoteViewModel,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val statsRaw by PcReverseStream.pcStatsJson.collectAsStateWithLifecycle()
    val statsSummary = androidx.compose.runtime.remember(statsRaw) {
        if (statsRaw.isBlank()) null else runCatching {
            val o = JSONObject(statsRaw)
            val parts = mutableListOf<String>()
            if (!o.isNull("cpu_pct")) parts.add("CPU ${o.optDouble("cpu_pct").toInt()}%")
            if (!o.isNull("mem_pct")) parts.add("RAM ${o.optDouble("mem_pct").toInt()}%")
            if (!o.isNull("disk_free_gb")) parts.add("Disk ${o.optDouble("disk_free_gb").toInt()} GB free")
            if (!o.isNull("battery_pct")) parts.add("Bat ${o.optDouble("battery_pct").toInt()}%")
            parts.joinToString(" · ").takeIf { it.isNotEmpty() }
        }.getOrNull()
    }
    val scheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Mouse, Presentation & Macro Deck",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )

            if (statsSummary != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        statsSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            // Drag-lock, middle click, and Presentation mode toggle
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = ui.dragLocked,
                    enabled = isConnected,
                    onClick = {
                        val next = !ui.dragLocked
                        viewModel.setDragLocked(next)
                        if (next) PcRemoteController.sendMouseDown(1) else PcRemoteController.sendMouseUp(1)
                    },
                    label = { Text(if (ui.dragLocked) "Drag Lock: ON" else "Drag Lock") },
                )
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendMouseClick(3) },
                ) { Text("Middle Click") }
                FilterChip(
                    selected = ui.presentationMode,
                    enabled = isConnected,
                    onClick = { viewModel.togglePresentationMode() },
                    label = { Text("Presentation") },
                )
            }

            if (ui.presentationMode) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        enabled = isConnected,
                        onClick = { PcRemoteController.sendKey(0, 0x3E) }, // F5
                        modifier = Modifier.weight(1f),
                    ) { Text("Start (F5)") }
                    Button(
                        enabled = isConnected,
                        onClick = { PcRemoteController.sendKey(0, 0x50) }, // Left arrow
                        modifier = Modifier.weight(1f),
                    ) { Text("◀ Prev") }
                    Button(
                        enabled = isConnected,
                        onClick = { PcRemoteController.sendKey(0, 0x4F) }, // Right arrow
                        modifier = Modifier.weight(1f),
                    ) { Text("Next ▶") }
                    OutlinedButton(
                        enabled = isConnected,
                        onClick = { PcRemoteController.sendKey(0, 0x29) }, // Esc
                        modifier = Modifier.weight(1f),
                    ) { Text("Esc") }
                    OutlinedButton(
                        enabled = isConnected,
                        onClick = { PcRemoteController.sendKey(0, 0x05) }, // B = Black screen
                        modifier = Modifier.weight(1f),
                    ) { Text("Black") }
                }
            }

            // Quick Macro Deck
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendKey(0x01, 0x06) }, // Ctrl+C
                ) { Text("Copy") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendKey(0x01, 0x19) }, // Ctrl+V
                ) { Text("Paste") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendKey(0x01, 0x1D) }, // Ctrl+Z
                ) { Text("Undo") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendKey(0, 0x46) }, // PrintScreen
                ) { Text("Shot") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendSystemAction("mute") },
                ) { Text("Mute") }
            }

            // System & Power Actions
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendSystemAction("alt_tab") },
                ) { Text("Alt+Tab") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { PcRemoteController.sendSystemAction("lock") },
                ) { Text("Lock PC") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    onClick = { viewModel.askPowerAction("sleep") },
                ) { Text("Sleep") }
                OutlinedButton(
                    enabled = isConnected,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                    onClick = { viewModel.askPowerAction("shutdown") },
                ) { Text("Shutdown") }
            }

            // Simple Screen Quality Presets (Light / Balanced / Sharp)
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val qPrefs = androidx.compose.runtime.remember(ctx) {
                ctx.getSharedPreferences("pc_remote_prefs", android.content.Context.MODE_PRIVATE)
            }
            val selectedPreset = androidx.compose.runtime.remember {
                val saved = qPrefs.getString("quality_preset", mano.algo.caster.remote.RemoteQualityPreset.BALANCED.name)
                androidx.compose.runtime.mutableStateOf(
                    mano.algo.caster.remote.RemoteQualityPreset.entries.firstOrNull { it.name == saved }
                        ?: mano.algo.caster.remote.RemoteQualityPreset.BALANCED,
                )
            }
            val selectedMonitor = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableIntStateOf(qPrefs.getInt("monitor_index", 1))
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                mano.algo.caster.remote.RemoteQualityPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset.value == preset,
                        onClick = {
                            selectedPreset.value = preset
                            qPrefs.edit().putString("quality_preset", preset.name).apply()
                            PcReverseStream.updateScreenConfig(
                                maxWidth = preset.maxWidth,
                                quality = preset.quality,
                                fps = preset.targetFps,
                                monitor = selectedMonitor.value,
                            )
                        },
                        label = { Text(preset.label) },
                    )
                }
                FilterChip(
                    selected = selectedMonitor.value == 2,
                    onClick = {
                        val nextMon = if (selectedMonitor.value == 1) 2 else 1
                        selectedMonitor.value = nextMon
                        qPrefs.edit().putInt("monitor_index", nextMon).apply()
                        val p = selectedPreset.value
                        PcReverseStream.updateScreenConfig(
                            maxWidth = p.maxWidth,
                            quality = p.quality,
                            fps = p.targetFps,
                            monitor = nextMon,
                        )
                    },
                    label = { Text("Screen ${selectedMonitor.value}") },
                )
            }
        }
    }

    ui.confirmPowerAction?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.askPowerAction(null) },
            title = { Text("Confirm PC ${action.replaceFirstChar { it.uppercase() }}?") },
            text = { Text("This will immediately send '$action' to your connected PC.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        PcRemoteController.sendSystemAction(action)
                        viewModel.askPowerAction(null)
                    },
                ) { Text("Confirm", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.askPowerAction(null) }) { Text("Cancel") }
            },
        )
    }
}
