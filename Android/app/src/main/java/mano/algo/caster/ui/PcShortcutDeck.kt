package mano.algo.caster.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.HidReports
import mano.algo.caster.remote.PcOutbox
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcReverseStream
import mano.algo.caster.remote.RemoteQualityPreset
import mano.algo.caster.ui.viewmodel.PcRemoteViewModel
import org.json.JSONObject

private class DeckButton(
    val name: String,
    val icon: ImageVector,
    val selected: Boolean = false,
    val danger: Boolean = false,
    val label: String = name,
    val onClick: () -> Unit,
)

/**
 * The swipeable deck under the touchpad: one page per group, each action once. Buttons show only an icon; holding one
 * says what it does.
 */
@Composable
fun PcShortcutDeck(
    viewModel: PcRemoteViewModel,
    isWindowsTarget: Boolean,
    pcApp: Boolean,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    fun key(name: String, icon: ImageVector, mod: Int, code: Int, label: String = name) =
        DeckButton(name, icon, label = label) { PcRemoteController.sendKey(mod, code) }

    val pages = mutableListOf<Pair<String, List<DeckButton>>>()
    pages += "Keys" to listOf(
        key("Escape", DeckIcons.escape, 0, HidReports.KEY_ESC),
        key("Tab", DeckIcons.tab, 0, HidReports.KEY_TAB),
        key("Alt+Tab", DeckIcons.windows, HidReports.MOD_LALT, HidReports.KEY_TAB),
        key("Start menu", DeckIcons.start, HidReports.MOD_LGUI, 0, label = "Start"),
        key("Copy", DeckIcons.copy, HidReports.MOD_LCTRL, 0x06),
        key("Paste", DeckIcons.paste, HidReports.MOD_LCTRL, 0x19),
        key("Undo", DeckIcons.undo, HidReports.MOD_LCTRL, 0x1D),
        key("Screenshot", DeckIcons.screenshot, 0, 0x46),
    )
    pages += "Browser" to listOf(
        key("New tab", DeckIcons.newTab, HidReports.MOD_LCTRL, 0x17),
        key("Close tab", DeckIcons.close, HidReports.MOD_LCTRL, 0x1A),
        key("Reopen tab", DeckIcons.reopen, HidReports.MOD_LCTRL or HidReports.MOD_LSHIFT, 0x17),
        key("Next tab", DeckIcons.nextTab, HidReports.MOD_LCTRL, HidReports.KEY_TAB),
        key("Address bar", DeckIcons.link, HidReports.MOD_LCTRL, 0x0F, label = "Address"),
        key("Reload", DeckIcons.reload, HidReports.MOD_LCTRL, 0x15),
    )
    // What only the PC app understands.
    val qualityPrefs = remember(context) { context.getSharedPreferences("pc_remote_prefs", Context.MODE_PRIVATE) }
    var preset by remember {
        val saved = qualityPrefs.getString("quality_preset", null)
        mutableStateOf(RemoteQualityPreset.entries.firstOrNull { it.name == saved } ?: RemoteQualityPreset.BALANCED)
    }
    var monitor by remember { mutableIntStateOf(qualityPrefs.getInt("monitor_index", 1)) }
    val stats by PcReverseStream.pcStatsJson.collectAsStateWithLifecycle()
    // Older PC apps don't say how many screens there are: keep the button then.
    val monitorCount = remember(stats) { runCatching { JSONObject(stats).optInt("monitors", 2) }.getOrDefault(2) }
    fun applyScreen() = PcReverseStream.updateScreenConfig(
        maxWidth = preset.maxWidth,
        quality = preset.quality,
        fps = preset.targetFps,
        monitor = monitor,
    )
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val count = PcOutbox.add(context, uris)
            Toast.makeText(context, "Sending $count file(s) to the PC…", Toast.LENGTH_SHORT).show()
        }
    }

    if (pcApp) {
        pages += "Mouse & screen" to listOfNotNull(
            DeckButton("Middle click", DeckIcons.mouse) { PcRemoteController.sendMouseClick(3) },
            DeckButton("Drag lock", DeckIcons.drag, selected = ui.dragLocked) {
                val next = !ui.dragLocked
                viewModel.setDragLocked(next)
                if (next) PcRemoteController.sendMouseDown(1) else PcRemoteController.sendMouseUp(1)
            },
            if (monitorCount < 2) null else DeckButton("Show screen ${if (monitor == 1) 2 else 1}", DeckIcons.monitor, label = "To screen ${if (monitor == 1) 2 else 1}") {
                monitor = if (monitor == 1) 2 else 1
                qualityPrefs.edit().putInt("monitor_index", monitor).apply()
                applyScreen()
            },
        ) + RemoteQualityPreset.entries.mapIndexed { index, option ->
            val icon = listOf(DeckIcons.fast, DeckIcons.balanced, DeckIcons.sharp)[index.coerceAtMost(2)]
            DeckButton("${option.label} picture", icon, label = option.label, selected = preset == option) {
                preset = option
                qualityPrefs.edit().putString("quality_preset", option.name).apply()
                applyScreen()
                // Nothing to see otherwise: the quality is that of the PC screen view.
                if (!PcReverseStream.screenActive.value) {
                    Toast.makeText(context, "${option.label} picture: used when the PC screen is shown", Toast.LENGTH_SHORT).show()
                }
            }
        }
        pages += "System" to listOf(
            DeckButton("Mute", DeckIcons.mute) { PcRemoteController.sendSystemAction("mute") },
            DeckButton("Send files to PC", DeckIcons.sendFile, label = "Send files") { pickFiles.launch(arrayOf("*/*")) },
            DeckButton("Lock PC", DeckIcons.lock) { PcRemoteController.sendSystemAction("lock") },
            DeckButton("Sleep", DeckIcons.sleep) { viewModel.askPowerAction("sleep") },
            DeckButton("Shut down", DeckIcons.power, danger = true) { viewModel.askPowerAction("shutdown") },
        )
    }

    val wsMod = if (isWindowsTarget) HidReports.MOD_LCTRL or HidReports.MOD_LGUI else HidReports.MOD_LCTRL or HidReports.MOD_LALT
    val navButtons = listOfNotNull(
        key("Previous workspace", DeckIcons.workspaceLeft, wsMod, HidReports.KEY_LEFT, label = "Prev space"),
        // Elsewhere the overview is the Start key alone, which the Keys page already has.
        if (isWindowsTarget) key("Task view", DeckIcons.overview, HidReports.MOD_LGUI, HidReports.KEY_TAB) else null,
        key("Show desktop", DeckIcons.desktop, HidReports.MOD_LGUI, 0x07, label = "Desktop"),
        key("Next workspace", DeckIcons.workspaceRight, wsMod, HidReports.KEY_RIGHT, label = "Next space"),
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val page = pagerState.currentPage.coerceAtMost(pages.lastIndex)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                pages[page].first,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size) { index ->
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (index == page) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (index == page) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f)),
                    )
                }
            }
        }

        if (pcApp) PcStatsLine()

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
        ) { index ->
            // Two rows on every page, so the keyboard field below doesn't move while swiping.
            Column(
                modifier = Modifier.fillMaxWidth().height(124.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pages[index].second.chunked(4).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { DeckKey(it, Modifier.weight(1f).height(58.dp)) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            navButtons.forEach { DeckKey(it, Modifier.weight(1f).height(54.dp)) }
        }
    }

    ui.confirmPowerAction?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.askPowerAction(null) },
            title = { Text("Confirm PC ${action.replaceFirstChar { it.uppercase() }}?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckKey(button: DeckButton, modifier: Modifier) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val tint = when {
        button.selected -> scheme.onPrimaryContainer
        button.danger -> scheme.error
        else -> scheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (button.selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.combinedClickable(
                onLongClick = { Toast.makeText(context, button.name, Toast.LENGTH_SHORT).show() },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    button.onClick()
                },
            ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(button.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Text(
                    button.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

/** The PC's load, as the PC app last reported it. */
@Composable
private fun PcStatsLine() {
    val raw by PcReverseStream.pcStatsJson.collectAsStateWithLifecycle()
    val summary = remember(raw) {
        runCatching {
            val o = JSONObject(raw)
            buildList {
                if (!o.isNull("cpu_pct")) add("CPU ${o.optDouble("cpu_pct").toInt()}%")
                if (!o.isNull("mem_pct")) add("RAM ${o.optDouble("mem_pct").toInt()}%")
                if (!o.isNull("disk_free_gb")) add("Disk ${o.optDouble("disk_free_gb").toInt()} GB free")
                if (!o.isNull("battery_pct")) add("Bat ${o.optDouble("battery_pct").toInt()}%")
            }.joinToString(" · ")
        }.getOrDefault("")
    }
    if (summary.isNotEmpty()) {
        Text(
            summary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

internal object DeckIcons {
    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val tilt = icon("tilt", "M16.48,2.52c3.27,1.55 5.61,4.72 5.97,8.48h1.5C23.44,4.84 18.29,0 12,0l-0.66,0.03 3.81,3.81zM10.23,1.75c-0.59,-0.59 -1.54,-0.59 -2.12,0L1.75,8.11c-0.59,0.59 -0.59,1.54 0,2.12l12.02,12.02c0.59,0.59 1.54,0.59 2.12,0l6.36,-6.36c0.59,-0.59 0.59,-1.54 0,-2.12zM14.83,21.19L2.81,9.17l6.36,-6.36 12.02,12.02zM7.52,21.48C4.25,19.94 1.91,16.76 1.55,13H0.05C0.56,19.16 5.71,24 12,24l0.66,-0.03 -3.81,-3.81z")
    val camera = icon("camera", "M17,10.5V7c0,-0.55 -0.45,-1 -1,-1H4C3.45,6 3,6.45 3,7v10c0,0.55 0.45,1 1,1h12c0.55,0 1,-0.45 1,-1v-3.5l4,4v-11z")
    val brightness = icon("brightness", "M20,8.69V4h-4.69L12,0.69 8.69,4H4v4.69L0.69,12 4,15.31V20h4.69L12,23.31 15.31,20H20v-4.69L23.31,12 20,8.69zM12,18c-3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6 6,2.69 6,6 -2.69,6 -6,6z")
    val blank = icon("blank", "M21,2H3C1.9,2 1,2.9 1,4v12c0,1.1 0.9,2 2,2h7v2H8v2h8v-2h-2v-2h7c1.1,0 2,-0.9 2,-2V4C23,2.9 22.1,2 21,2z")
    val tasks = icon("tasks", "M3,5h2v2H3zM7,5h14v2H7zM3,11h2v2H3zM7,11h14v2H7zM3,17h2v2H3zM7,17h14v2H7z")
    val gamepad = icon("gamepad", "M21,6H3C1.9,6 1,6.9 1,8v8c0,1.1 0.9,2 2,2h18c1.1,0 2,-0.9 2,-2V8C23,6.9 22.1,6 21,6zM11,13H8v3H6v-3H3v-2h3V8h2v3h3zM15.5,15c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM19.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S18.67,9 19.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z")
    val terminal = icon("terminal", "M20,4H4C2.89,4 2,4.9 2,6v12c0,1.1 0.89,2 2,2h16c1.1,0 2,-0.9 2,-2V6C22,4.9 21.11,4 20,4zM20,18H4V8h16zM18,17h-6v-2h6zM7.5,17l-1.41,-1.41L8.67,13l-2.59,-2.59L7.5,9l4,4z")
    val escape = icon("escape", "M21,5H3C1.9,5 1,5.9 1,7v10c0,1.1 0.9,2 2,2h18c1.1,0 2,-0.9 2,-2V7C23,5.9 22.1,5 21,5zM16,14.6L14.6,16 12,13.4 9.4,16 8,14.6 10.6,12 8,9.4 9.4,8 12,10.6 14.6,8 16,9.4 13.4,12z")
    val tab = icon("tab", "M11.59,7.41L15.17,11H1v2h14.17l-3.59,3.59L13,18l6,-6 -6,-6zM20,6v12h2V6z")
    val windows = icon("windows", "M4,6H2v14c0,1.1 0.9,2 2,2h14v-2H4zM20,2H8C6.9,2 6,2.9 6,4v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V4C22,2.9 21.1,2 20,2z")
    val start = icon("start", "M3,5.5L10.5,4.4V11.5H3zM11.5,4.3L21,3v8.5h-9.5zM3,12.5h7.5v7.1L3,18.5zM11.5,12.5H21V21l-9.5,-1.3z")
    val copy = icon("copy", "M16,1H4C2.9,1 2,1.9 2,3v14h2V3h12zM19,5H8C6.9,5 6,5.9 6,7v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7C21,5.9 20.1,5 19,5zM19,21H8V7h11z")
    val paste = icon("paste", "M19,2h-4.18C14.4,0.84 13.3,0 12,0S9.6,0.84 9.18,2H5C3.9,2 3,2.9 3,4v16c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V4C21,2.9 20.1,2 19,2zM12,2c0.55,0 1,0.45 1,1s-0.45,1 -1,1 -1,-0.45 -1,-1 0.45,-1 1,-1zM19,20H5V4h2v3h10V4h2z")
    val undo = icon("undo", "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z")
    val screenshot = icon("screenshot", "M9,2L7.17,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z")
    val newTab = icon("newTab", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6z")
    val close = icon("close", "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z")
    val reopen = icon("reopen", "M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8z")
    val nextTab = icon("nextTab", "M6,6l1.4,-1.4L14.8,12l-7.4,7.4L6,18l6,-6zM17,5h2v14h-2z")
    val link = icon("link", "M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4V7H7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9H7c-1.71,0 -3.1,-1.39 -3.1,-3.1zM8,13h8v-2H8zM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4V17h4c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5z")
    val reload = icon("reload", "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4z")
    val mouse = icon("mouse", "M13,1.07V9h7c0,-4.08 -3.05,-7.44 -7,-7.93zM4,15c0,4.42 3.58,8 8,8s8,-3.58 8,-8v-4H4zM11,1.07C7.05,1.56 4,4.92 4,9h7z")
    val drag = icon("drag", "M10,9h4V6h3l-5,-5 -5,5h3zM9,10H6V7l-5,5 5,5v-3h3zM23,12l-5,-5v3h-3v4h3v3zM14,15h-4v3H7l5,5 5,-5h-3z")
    val monitor = icon("monitor", "M21,2H3C1.9,2 1,2.9 1,4v12c0,1.1 0.9,2 2,2h7l-2,3v1h8v-1l-2,-3h7c1.1,0 2,-0.9 2,-2V4C23,2.9 22.1,2 21,2zM21,14H3V4h18z")
    val fast = icon("fast", "M7,2v11h3v9l7,-12h-4l4,-8z")
    val balanced = icon("balanced", "M3,17v2h6v-2zM3,5v2h10V5zM13,21v-2h8v-2h-8v-2h-2v6zM7,9v2H3v2h4v2h2V9zM21,13v-2H11v2zM15,9h2V7h4V5h-4V3h-2z")
    val sharp = icon("sharp", "M19,5H5C3.9,5 3,5.9 3,7v10c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V7C21,5.9 20.1,5 19,5zM11,15H9.5v-2h-2v2H6V9h1.5v2.5h2V9H11zM13,9h4c0.55,0 1,0.45 1,1v4c0,0.55 -0.45,1 -1,1h-4zM14.5,13.5h2v-3h-2z")
    val mute = icon("mute", "M16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v2.21l2.45,2.45c0.03,-0.2 0.05,-0.41 0.05,-0.63zM4.27,3L3,4.27 7.73,9H3v6h4l5,5v-6.73l4.25,4.25c-0.67,0.52 -1.42,0.93 -2.25,1.18v2.06c1.38,-0.31 2.63,-0.95 3.69,-1.81L19.73,21 21,19.73l-9,-9zM12,4L9.91,6.09 12,8.18z")
    val sendFile = icon("sendFile", "M9,16h6v-6h4l-7,-7 -7,7h4zM5,18h14v2H5z")
    val lock = icon("lock", "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10C20,8.9 19.1,8 18,8zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1s3.1,1.39 3.1,3.1z")
    val sleep = icon("sleep", "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z")
    val power = icon("power", "M13,3h-2v10h2zM17.83,5.17l-1.42,1.42C17.99,7.86 19,9.81 19,12c0,3.87 -3.13,7 -7,7s-7,-3.13 -7,-7c0,-2.19 1.01,-4.14 2.58,-5.42L6.17,5.17C4.23,6.82 3,9.26 3,12c0,4.97 4.03,9 9,9s9,-4.03 9,-9c0,-2.74 -1.23,-5.18 -3.17,-6.83z")
    val workspaceLeft = icon("workspaceLeft", "M11,18V6l-8.5,6zM11.5,12l8.5,6V6z")
    val workspaceRight = icon("workspaceRight", "M4,18l8.5,-6L4,6zM13,6v12l8.5,-6z")
    val overview = icon("overview", "M3,3h8v8H3zM13,3h8v8h-8zM3,13h8v8H3zM13,13h8v8h-8z")
    val desktop = icon("desktop", "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z")
}
