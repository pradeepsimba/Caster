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
import mano.algo.caster.ui.viewmodel.PcRemoteViewModel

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
                "Mouse, Presentation & Power",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )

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
                }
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
