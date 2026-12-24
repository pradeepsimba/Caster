package mano.algo.caster.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mano.algo.caster.remote.SshSession
import java.util.Locale
import kotlin.math.roundToInt

private fun usageColor(percent: Int): Color = when {
    percent >= 90 -> Color(0xFFEF4444)
    percent >= 70 -> Color(0xFFF59E0B)
    else -> Color(0xFF22C55E)
}

// ---------------------------------------------------------------------------
// UI
// ---------------------------------------------------------------------------

private val QuickBg = Color(0xFF0B0E14)
private val QuickCardBg = Color(0xFF131926)
private val QuickCardBorder = Color(0xFF232C3F)
private val QuickChipBg = Color(0xFF1B2232)
private val QuickAccent = Color(0xFF38BDF8)
private val QuickMuted = Color(0xFF94A3B8)
private val QuickText = Color(0xFFE2E8F0)

private fun presetAccent(preset: QuickPreset): Color = when (preset) {
    QuickPreset.SYSTEM_INFO -> Color(0xFF38BDF8)
    QuickPreset.DISK_SPACE -> Color(0xFFA78BFA)
    QuickPreset.DOCKER -> Color(0xFF22C55E)
    QuickPreset.DEPLOY -> Color(0xFFF59E0B)
    QuickPreset.TOP_CPU -> Color(0xFFF472B6)
    QuickPreset.PORTS -> Color(0xFF2DD4BF)
}

private fun presetBadge(preset: QuickPreset): String = when (preset) {
    QuickPreset.SYSTEM_INFO -> "SYS"
    QuickPreset.DISK_SPACE -> "DISK"
    QuickPreset.DOCKER -> "DOCKER"
    QuickPreset.DEPLOY -> "DEPLOY"
    QuickPreset.TOP_CPU -> "CPU"
    QuickPreset.PORTS -> "NET"
}

@Composable
fun ServerDashboardPane(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var selectedPreset by remember { mutableStateOf<QuickPreset?>(null) }
    var rawOutput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var deployRunning by remember { mutableStateOf(false) }
    var showRaw by remember { mutableStateOf(false) }
    var presetJob by remember { mutableStateOf<Job?>(null) }

    BackHandler(enabled = selectedPreset != null && !running && !deployRunning) {
        selectedPreset = null
        rawOutput = ""
        errorMessage = null
    }

    fun runPreset(preset: QuickPreset) {
        presetJob?.cancel()
        presetJob = scope.launch {
            selectedPreset = preset
            running = true
            errorMessage = null
            try {
                val res = SshSession.execCommand(
                    preset.command,
                    timeoutMs = if (preset == QuickPreset.DOCKER) 25_000 else 10_000,
                )
                res.onSuccess {
                    rawOutput = it
                }.onFailure {
                    if (it is CancellationException) throw it
                    errorMessage = it.message ?: "Command failed"
                    rawOutput = ""
                }
            } finally {
                // A newer preset may already be running; its spinner is not ours to stop.
                if (presetJob === coroutineContext[Job]) running = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(QuickBg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Preset selector pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickPreset.entries.forEach { preset ->
                val isSelected = selectedPreset == preset
                val accent = presetAccent(preset)
                Surface(
                    onClick = {
                        if (!deployRunning) {
                            if (preset == QuickPreset.DEPLOY) {
                                presetJob?.cancel()
                                running = false
                                selectedPreset = QuickPreset.DEPLOY
                                errorMessage = null
                            } else {
                                runPreset(preset)
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accent.copy(alpha = 0.18f) else QuickChipBg,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) accent else QuickCardBorder,
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) accent else accent.copy(alpha = 0.55f)),
                        )
                        Text(
                            text = preset.label,
                            color = if (isSelected) accent else Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Toolbar for active preset (title, Raw toggle, Refresh)
        val active = selectedPreset
        val dockerUnifiedHeader = active == QuickPreset.DOCKER && !running && errorMessage == null
        if (active != null && active != QuickPreset.DEPLOY && !dockerUnifiedHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = active.label,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = active.description,
                        color = QuickMuted,
                        fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (active != QuickPreset.DEPLOY) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            onClick = { showRaw = !showRaw },
                            shape = RoundedCornerShape(8.dp),
                            color = if (showRaw) QuickAccent.copy(alpha = 0.18f) else QuickChipBg,
                            border = BorderStroke(1.dp, if (showRaw) QuickAccent else QuickCardBorder),
                        ) {
                            Text(
                                text = if (showRaw) "Structured" else "Raw",
                                color = if (showRaw) QuickAccent else QuickMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { if (!running) runPreset(active) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = QuickMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Main content area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                running -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = QuickCardBg,
                        border = BorderStroke(1.dp, QuickCardBorder),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(
                                color = QuickAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Fetching ${active?.label ?: "data"}…",
                                color = QuickMuted,
                                fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                active == null -> {
                    val presetPairs = QuickPreset.entries.chunked(2)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Quick Server Controls",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Inspect server health, manage Docker, or deploy projects without interrupting your terminal.",
                                    color = QuickMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        presetPairs.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowItems.forEach { preset ->
                                    val accent = presetAccent(preset)
                                    Surface(
                                        onClick = {
                                            if (!running && !deployRunning) {
                                                if (preset == QuickPreset.DEPLOY) {
                                                    selectedPreset = QuickPreset.DEPLOY
                                                    errorMessage = null
                                                } else {
                                                    runPreset(preset)
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = QuickCardBg,
                                        border = BorderStroke(1.dp, QuickCardBorder),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            StatusBadge(presetBadge(preset), accent)
                                            Text(
                                                text = preset.label,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = preset.description,
                                                color = QuickMuted,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                errorMessage != null -> {
                    QuickErrorCard(message = errorMessage!!)
                }

                showRaw -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = QuickCardBg,
                        border = BorderStroke(1.dp, QuickCardBorder),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Text(
                            text = rawOutput.ifBlank { "(no output)" },
                            color = QuickText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        )
                    }
                }

                else -> {
                    when (active) {
                        QuickPreset.SYSTEM_INFO -> SystemInfoContent(
                            raw = rawOutput,
                            onRefresh = { if (!running) runPreset(QuickPreset.SYSTEM_INFO) },
                        )
                        QuickPreset.DISK_SPACE -> DiskSpaceContent(
                            raw = rawOutput,
                            onRefresh = { if (!running) runPreset(QuickPreset.DISK_SPACE) },
                        )
                        QuickPreset.DOCKER -> DockerContent(
                            raw = rawOutput,
                            onRefresh = { if (!running) runPreset(QuickPreset.DOCKER) },
                        )
                        QuickPreset.DEPLOY -> DeployContent(
                            onRunningChange = { deployRunning = it },
                        )
                        QuickPreset.TOP_CPU -> TopCpuContent(rawOutput)
                        QuickPreset.PORTS -> PortsContent(rawOutput)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = QuickCardBg,
        border = BorderStroke(1.dp, QuickCardBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.padding(12.dp)) {
            content()
        }
    }
}

@Composable
private fun QuickErrorCard(message: String) {
    QuickCard {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = Color(0xFFF59E0B),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                color = QuickText,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = QuickMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = QuickText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UsageMeterRow(
    label: String,
    percent: Float,
    detail: String? = null,
    badgeText: String = "${percent.roundToInt().coerceIn(0, 100)}%",
    barHeight: androidx.compose.ui.unit.Dp = 6.dp,
) {
    val clamped = percent.coerceIn(0f, 100f)
    val barColor = usageColor(clamped.roundToInt())
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (detail.isNullOrBlank()) label else "$label: $detail",
                color = QuickText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            StatusBadge(badgeText, barColor)
        }
        LinearProgressIndicator(
            progress = { clamped / 100f },
            modifier = Modifier.fillMaxWidth().height(barHeight).clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = QuickChipBg,
        )
    }
}

@Composable
private fun SystemInfoContent(
    raw: String,
    onRefresh: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val info = remember(raw) { parseSystemInfo(raw) }
    var cleaningCache by remember { mutableStateOf(false) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }
    var cacheError by remember { mutableStateOf<String?>(null) }

    fun cleanMemoryCache() {
        scope.launch {
            cleaningCache = true
            cacheMessage = null
            cacheError = null
            val res = SshSession.execCommand(buildCleanMemoryCacheCommand(), timeoutMs = 15_000)
            res.onSuccess { out ->
                val (ok, body) = parseCommandExitResult(out)
                if (ok) {
                    cacheMessage = "Memory cache cleared"
                    cleaningCache = false
                    onRefresh()
                } else {
                    cacheError = body.ifBlank { "Failed to clear memory cache" }
                    cleaningCache = false
                }
            }.onFailure { err ->
                cacheError = err.message ?: "Failed to clear memory cache"
                cleaningCache = false
            }
        }
    }

    val memPct = if (info.memTotalMb != null && info.memUsedMb != null && info.memTotalMb > 0) {
        ((info.memUsedMb * 100f) / info.memTotalMb).coerceIn(0f, 100f)
    } else null
    val hasOverallUsage = info.cpuUsagePercent != null || memPct != null ||
        info.diskUsedPercent != null || !info.rawMemFallback.isNullOrBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hasOverallUsage) {
            item {
                QuickCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Overall Usage", color = QuickAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        info.cpuUsagePercent?.let { cpuPct ->
                            val coreSuffix = if (info.cpuCores.isNotBlank()) " (${info.cpuCores} cores)" else ""
                            UsageMeterRow(
                                label = "CPU$coreSuffix",
                                percent = cpuPct,
                                badgeText = "${String.format(Locale.US, "%.1f", cpuPct)}%",
                                barHeight = 7.dp,
                            )
                        }
                        if (memPct != null && info.memUsedMb != null && info.memTotalMb != null) {
                            UsageMeterRow(
                                label = "Memory",
                                detail = "${formatMb(info.memUsedMb)} / ${formatMb(info.memTotalMb)}",
                                percent = memPct,
                                barHeight = 7.dp,
                            )
                            info.memAvailMb?.let { avail ->
                                KeyValueRow("Memory Available", formatMb(avail))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DockerActionChip(
                                    label = if (cleaningCache) "Cleaning Cache…" else "Clean Cache",
                                    accent = QuickAccent,
                                    enabled = !cleaningCache,
                                    onClick = { cleanMemoryCache() },
                                )
                                if (cleaningCache) {
                                    CircularProgressIndicator(
                                        color = QuickAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            cacheMessage?.let { msg ->
                                Text(text = msg, color = Color(0xFF22C55E), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            cacheError?.let { err ->
                                Text(text = err, color = Color(0xFFF59E0B), fontSize = 11.sp)
                            }
                            val swapT = info.swapTotalMb
                            val swapU = info.swapUsedMb
                            if (swapT != null && swapU != null && swapT > 0) {
                                val swapPct = ((swapU * 100f) / swapT).coerceIn(0f, 100f)
                                UsageMeterRow(
                                    label = "Swap",
                                    detail = "${formatMb(swapU)} / ${formatMb(swapT)}",
                                    percent = swapPct,
                                    barHeight = 5.dp,
                                )
                            }
                        } else if (!info.rawMemFallback.isNullOrBlank()) {
                            Text(
                                text = info.rawMemFallback,
                                color = QuickText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                            )
                        }
                        if (info.diskUsedPercent != null && info.diskUsedKb != null && info.diskTotalKb != null) {
                            UsageMeterRow(
                                label = "Disk",
                                detail = "${formatKb(info.diskUsedKb)} / ${formatKb(info.diskTotalKb)}",
                                percent = info.diskUsedPercent.toFloat(),
                                barHeight = 7.dp,
                            )
                        }
                    }
                }
            }
        }

        item {
            QuickCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Host & OS", color = QuickAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (info.arch.isNotBlank()) {
                            StatusBadge(info.arch, QuickAccent)
                        }
                    }
                    KeyValueRow("Hostname", info.hostname)
                    KeyValueRow("OS", info.osName)
                    KeyValueRow("Kernel", info.kernel)
                    if (info.cpuCores.isNotBlank()) {
                        KeyValueRow("CPU Cores", info.cpuCores)
                    }
                    KeyValueRow("Uptime", info.uptime)
                    KeyValueRow("Users", info.users)
                    if (info.loadAverages.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Load Average", color = QuickMuted, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val labels = listOf("1m", "5m", "15m")
                                info.loadAverages.forEachIndexed { idx, value ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = QuickChipBg,
                                    ) {
                                        Text(
                                            text = "${labels.getOrElse(idx) { "" }}: $value",
                                            color = QuickText,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiskSpaceContent(
    raw: String,
    onRefresh: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val entries = remember(raw) { parseDiskSpace(raw) }
    var selectedPath by remember { mutableStateOf<String?>(null) }
    var checkingPath by remember { mutableStateOf(false) }
    var pathUsageResult by remember { mutableStateOf<QuickPathUsageResult?>(null) }

    var showBrowser by remember { mutableStateOf(false) }
    var browsing by remember { mutableStateOf(false) }
    var browseResult by remember { mutableStateOf<QuickBrowseResult?>(null) }

    BackHandler(enabled = showBrowser) {
        showBrowser = false
    }

    var runningCleanup by remember { mutableStateOf<DiskCleanupAction?>(null) }
    var confirmCleanup by remember { mutableStateOf<DiskCleanupAction?>(null) }
    var cleanupStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun performCleanup(action: DiskCleanupAction) {
        scope.launch {
            runningCleanup = action
            cleanupStatus = null
            val res = SshSession.execCommand(buildDiskCleanupCommand(action), timeoutMs = 30_000)
            res.onSuccess { out ->
                val (ok, body) = parseCommandExitResult(out)
                if (ok) {
                    cleanupStatus = true to (body.ifBlank { "${action.label} cleaned." })
                    runningCleanup = null
                    onRefresh()
                } else {
                    cleanupStatus = false to (body.ifBlank { "${action.label} failed." })
                    runningCleanup = null
                }
            }.onFailure { err ->
                cleanupStatus = false to (err.message ?: "${action.label} failed.")
                runningCleanup = null
            }
        }
    }

    confirmCleanup?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmCleanup = null },
            containerColor = QuickCardBg,
            titleContentColor = Color.White,
            textContentColor = QuickText,
            title = { Text(action.confirmTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text(action.confirmMessage, fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCleanup = null
                        performCleanup(action)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFF59E0B)),
                ) {
                    Text("Clean")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmCleanup = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = QuickMuted),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    fun checkPathUsage(target: String) {
        val clean = target.trim().ifBlank { "~" }
        selectedPath = clean
        scope.launch {
            checkingPath = true
            val res = SshSession.execCommand(buildPathUsageCommand(clean), timeoutMs = 20_000)
            res.onSuccess { out ->
                pathUsageResult = parsePathUsage(out, clean)
            }.onFailure { err ->
                pathUsageResult = QuickPathUsageResult.Error(err.message ?: "Failed to inspect $clean")
            }
            checkingPath = false
        }
    }

    fun browseAndCheck(target: String, alsoCheckUsage: Boolean = true) {
        val clean = target.trim().ifBlank { "~" }
        scope.launch {
            browsing = true
            val res = SshSession.execCommand(buildBrowseDirCommand(clean), timeoutMs = 15_000)
            res.onSuccess { out ->
                val parsed = parseBrowseDir(out)
                browseResult = parsed
                if (alsoCheckUsage && parsed.error == null && parsed.currentPath.isNotBlank()) {
                    checkPathUsage(parsed.currentPath)
                }
            }.onFailure { err ->
                browseResult = QuickBrowseResult(
                    currentPath = clean,
                    entries = emptyList(),
                    error = err.message ?: "Failed to list directory",
                )
            }
            browsing = false
        }
    }

    val physical = entries.filter { !it.isVirtual }
    val virtual = entries.filter { it.isVirtual }
    val currentBrowseDir = browseResult?.currentPath?.ifBlank { selectedPath ?: "~" } ?: (selectedPath ?: "~")

    if (showBrowser) {
        AlertDialog(
            onDismissRequest = { showBrowser = false },
            containerColor = QuickCardBg,
            titleContentColor = Color.White,
            textContentColor = QuickText,
            title = {
                Text("Browse Folder or File", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = currentBrowseDir,
                        color = QuickAccent,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val parentDir = currentBrowseDir.trimEnd('/').substringBeforeLast('/', "").ifBlank { "/" }
                        DockerActionChip(
                            label = "Up (..)",
                            accent = QuickMuted,
                            enabled = !browsing && currentBrowseDir != "/",
                            onClick = { browseAndCheck(parentDir, alsoCheckUsage = false) },
                        )
                        DockerActionChip(
                            label = "Use This Folder",
                            accent = Color(0xFF22C55E),
                            enabled = !browsing && currentBrowseDir.isNotBlank(),
                            onClick = {
                                showBrowser = false
                                checkPathUsage(currentBrowseDir)
                            },
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = QuickBg,
                        border = BorderStroke(1.dp, QuickCardBorder),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 300.dp),
                    ) {
                        when {
                            browsing -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        color = QuickAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            browseResult?.error != null -> {
                                Text(
                                    text = browseResult?.error.orEmpty(),
                                    color = Color(0xFFF59E0B),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                            browseResult?.entries.isNullOrEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Empty directory", color = QuickMuted, fontSize = 12.sp)
                                }
                            }
                            else -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().padding(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    items(browseResult?.entries.orEmpty(), key = { "${it.isDirectory}:${it.name}" }) { item ->
                                        val base = currentBrowseDir.trimEnd('/')
                                        val fullPath = if (base.isEmpty()) "/${item.name}" else "$base/${item.name}"
                                        val isItemSelected = selectedPath == fullPath
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(
                                                    if (isItemSelected) QuickAccent.copy(alpha = 0.14f) else Color.Transparent
                                                )
                                                .clickable {
                                                    if (item.isDirectory) {
                                                        browseAndCheck(fullPath, alsoCheckUsage = false)
                                                    } else {
                                                        showBrowser = false
                                                        checkPathUsage(fullPath)
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                StatusBadge(
                                                    text = if (item.isDirectory) "DIR" else "FILE",
                                                    color = if (item.isDirectory) QuickAccent else QuickMuted,
                                                )
                                                Text(
                                                    text = item.name,
                                                    color = if (isItemSelected) Color.White else QuickText,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (item.isDirectory) {
                                                Spacer(Modifier.width(6.dp))
                                                Surface(
                                                    onClick = {
                                                        showBrowser = false
                                                        checkPathUsage(fullPath)
                                                    },
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = QuickAccent.copy(alpha = 0.16f),
                                                    border = BorderStroke(1.dp, QuickAccent.copy(alpha = 0.45f)),
                                                ) {
                                                    Text(
                                                        text = "Usage",
                                                        color = QuickAccent,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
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
            },
            confirmButton = {
                TextButton(
                    onClick = { showBrowser = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = QuickMuted),
                ) {
                    Text("Close")
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            QuickCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Folder / File Disk Usage",
                            color = QuickAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (checkingPath) {
                            CircularProgressIndicator(
                                color = QuickAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    DockerActionChip(
                        label = "Browse Folders & Files…",
                        accent = Color(0xFF22C55E),
                        enabled = !checkingPath,
                        onClick = {
                            showBrowser = true
                            browseAndCheck(selectedPath ?: "~", alsoCheckUsage = false)
                        },
                    )

                    Text(
                        text = "Cleanup (Temp & Unwanted)",
                        color = QuickMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DiskCleanupAction.entries.forEach { action ->
                            val isBusy = runningCleanup == action
                            CleanupIconChip(
                                action = action,
                                isBusy = isBusy,
                                enabled = runningCleanup == null,
                                onClick = { confirmCleanup = action },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    cleanupStatus?.let { (ok, msg) ->
                        Text(
                            text = msg,
                            color = if (ok) Color(0xFF22C55E) else Color(0xFFF59E0B),
                            fontSize = 11.sp,
                        )
                    }

                    when (val res = pathUsageResult) {
                        is QuickPathUsageResult.Error -> {
                            Text(
                                text = res.message,
                                color = Color(0xFFF59E0B),
                                fontSize = 11.sp,
                            )
                        }
                        is QuickPathUsageResult.Success -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = QuickBg,
                                border = BorderStroke(1.dp, QuickCardBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = res.targetPath,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = if (res.isDirectory) "Selected Folder" else "Selected File",
                                                color = QuickMuted,
                                                fontSize = 10.sp,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        StatusBadge(formatKb(res.totalKb), QuickAccent)
                                    }
                                    if (res.children.isNotEmpty()) {
                                        val topTotal = res.totalKb.coerceAtLeast(1L)
                                        res.children.take(15).forEach { child ->
                                            val pct = ((child.sizeKb * 100f) / topTotal).coerceIn(0f, 100f)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { checkPathUsage(child.path) }
                                                    .padding(vertical = 2.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = child.name,
                                                        color = QuickText,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = "${formatKb(child.sizeKb)} (${pct.roundToInt()}%)",
                                                        color = QuickMuted,
                                                        fontSize = 10.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                    )
                                                }
                                                LinearProgressIndicator(
                                                    progress = { pct / 100f },
                                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
                                                    color = usageColor(pct.roundToInt()),
                                                    trackColor = QuickChipBg,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        null -> Unit
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                QuickErrorCard("Could not parse mounted filesystems.\n$raw")
            }
        } else {
            item {
                Text(
                    text = "Mounted Filesystems",
                    color = QuickMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            items(physical, key = { "${it.filesystem}:${it.mountPoint}" }) { disk ->
                DiskItemCard(disk)
            }
            if (virtual.isNotEmpty()) {
                item {
                    Text(
                        text = "System & Virtual Mounts",
                        color = QuickMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                items(virtual, key = { "${it.filesystem}:${it.mountPoint}" }) { disk ->
                    DiskItemCard(disk)
                }
            }
        }
    }
}

@Composable
private fun DiskItemCard(disk: QuickDiskEntry) {
    val barColor = usageColor(disk.usedPercent)
    QuickCard {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = disk.mountPoint,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = disk.filesystem,
                        color = QuickMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge("${disk.usedPercent}%", barColor)
            }
            LinearProgressIndicator(
                progress = { disk.usedPercent / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = barColor,
                trackColor = QuickChipBg,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Used: ${formatKb(disk.usedKb)}", color = QuickText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Avail: ${formatKb(disk.availKb)}", color = QuickMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Total: ${formatKb(disk.totalKb)}", color = QuickMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal fun shellQuote(value: String): String = "'${value.replace("'", "'\"'\"'")}'"

internal enum class DockerAction(val label: String, val subcommand: String) {
    RESTART("Restart", "restart"),
    STOP("Stop", "stop"),
    START("Start", "start"),
    REMOVE("Remove", "rm -f"),
}

internal fun buildDockerActionCommand(action: DockerAction, containerName: String): String {
    val quoted = shellQuote(containerName)
    return "docker ${action.subcommand} $quoted 2>&1; echo \"__EXIT:$?__\""
}

internal fun buildSingleDockerRefreshCommand(containerName: String): String {
    val quoted = shellQuote(containerName)
    return "D=\$(mktemp -d 2>/dev/null || { mkdir -p /tmp/.caster_dk_\$\$ && echo /tmp/.caster_dk_\$\$; }); " +
        "docker ps -a --filter name=$quoted --format '{{.Names}}\\t{{.Image}}\\t{{.Status}}\\t{{.State}}\\t{{.Ports}}\\t\\t{{.ID}}' >\"\$D/ps\" 2>&1 & " +
        "docker stats --no-stream --format '{{.Name}}\\t{{.CPUPerc}}\\t{{.MemUsage}}\\t{{.MemPerc}}\\t{{.NetIO}}\\t{{.BlockIO}}\\t{{.PIDs}}' $quoted >\"\$D/stats\" 2>/dev/null & " +
        "(printf -- '---CONTAINER:%s---\\n' $quoted; (docker exec -e COLUMNS=512 $quoted sh -c 'top -H -b -n 1 2>/dev/null || top -b -n 1 2>/dev/null' 2>/dev/null || docker exec $quoted top -H -b -n 1 2>/dev/null || docker top $quoted -eo pid,user,pcpu,pmem,args 2>/dev/null || docker top $quoted 2>/dev/null) | head -n 30) >\"\$D/top\" & " +
        "wait; echo \"===PS===\"; cat \"\$D/ps\" 2>/dev/null; " +
        "echo \"===STATS===\"; cat \"\$D/stats\" 2>/dev/null; " +
        "echo \"===TOP===\"; cat \"\$D/top\" 2>/dev/null; rm -rf \"\$D\""
}

internal fun parseDockerActionResult(raw: String): Pair<Boolean, String> {
    val lines = raw.lines()
    val exitLine = lines.lastOrNull { it.trim().startsWith("__EXIT:") && it.trim().endsWith("__") }
    val exitCode = exitLine?.trim()?.removePrefix("__EXIT:")?.removeSuffix("__")?.toIntOrNull()
    val body = lines.filterNot { it === exitLine }.joinToString("\n").trim()
    val ok = exitCode == 0
    return ok to body
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DockerContent(
    raw: String,
    onRefresh: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val result = remember(raw) { parseDocker(raw) }
    var containers by remember(raw) {
        mutableStateOf((result as? QuickDockerResult.Containers)?.items.orEmpty())
    }
    var busyContainer by remember { mutableStateOf<String?>(null) }
    var busyAction by remember { mutableStateOf<DockerAction?>(null) }
    var refreshingContainer by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var confirmRemoveContainer by remember { mutableStateOf<String?>(null) }

    fun refreshSingleContainer(containerName: String) {
        scope.launch {
            refreshingContainer = containerName
            actionError = null
            val res = SshSession.execCommand(buildSingleDockerRefreshCommand(containerName), timeoutMs = 15_000)
            res.onSuccess { out ->
                when (val parsed = parseDocker(out)) {
                    is QuickDockerResult.Error -> {
                        actionError = "Refresh $containerName failed: ${parsed.message}"
                    }
                    is QuickDockerResult.Containers -> {
                        val updated = parsed.items.firstOrNull { it.name == containerName }
                        containers = if (updated != null) {
                            containers.map { if (it.name == containerName) updated else it }
                        } else {
                            containers.filterNot { it.name == containerName }
                        }
                    }
                }
            }.onFailure { err ->
                actionError = "Refresh $containerName failed: ${err.message ?: "command error"}"
            }
            refreshingContainer = null
        }
    }

    fun performAction(containerName: String, action: DockerAction) {
        scope.launch {
            busyContainer = containerName
            busyAction = action
            actionError = null
            val res = SshSession.execCommand(buildDockerActionCommand(action, containerName), timeoutMs = 20_000)
            res.onSuccess { out ->
                val (ok, body) = parseDockerActionResult(out)
                if (ok) {
                    busyContainer = null
                    busyAction = null
                    onRefresh()
                } else {
                    actionError = "${action.label} $containerName failed: ${body.ifBlank { "unknown error" }}"
                    busyContainer = null
                    busyAction = null
                }
            }.onFailure { err ->
                actionError = "${action.label} $containerName failed: ${err.message ?: "command error"}"
                busyContainer = null
                busyAction = null
            }
        }
    }

    confirmRemoveContainer?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemoveContainer = null },
            containerColor = QuickCardBg,
            titleContentColor = Color.White,
            textContentColor = QuickText,
            title = { Text("Remove container?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    text = "This will force-remove \"$target\" (`docker rm -f`). Any unsaved container data will be lost.",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveContainer = null
                        performAction(target, DockerAction.REMOVE)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444)),
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmRemoveContainer = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = QuickMuted),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    var stateFilter by remember { mutableStateOf("ALL") }

    val runningCount = containers.count { it.state.equals("running", ignoreCase = true) }
    val stoppedCount = containers.size - runningCount
    val filteredContainers = remember(containers, searchQuery, stateFilter) {
        val q = searchQuery.trim()
        containers.filter { c ->
            val matchesState = when (stateFilter) {
                "RUNNING" -> c.state.equals("running", ignoreCase = true)
                "STOPPED" -> !c.state.equals("running", ignoreCase = true)
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                c.name.contains(q, ignoreCase = true) ||
                c.image.contains(q, ignoreCase = true) ||
                c.id.contains(q, ignoreCase = true)
            matchesState && matchesQuery
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Unified 2-row header: Row 1 = Docker title + counts + Raw + Refresh; Row 2 = Search + Filters
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = QuickCardBg,
            border = BorderStroke(1.dp, QuickCardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Row 1: Docker header + status summary + segmented All/Up/Down group + Refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Docker",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (result is QuickDockerResult.Containers && containers.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22C55E)),
                                )
                                Text(
                                    text = "$runningCount up · $stoppedCount down",
                                    color = QuickMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (result is QuickDockerResult.Containers && containers.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = QuickChipBg,
                                border = BorderStroke(1.dp, QuickCardBorder),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val filterItems = listOf(
                                        "ALL" to "All",
                                        "RUNNING" to "Up",
                                        "STOPPED" to "Down",
                                    )
                                    filterItems.forEachIndexed { idx, (key, label) ->
                                        val selected = stateFilter == key
                                        val chipColor = when (key) {
                                            "RUNNING" -> Color(0xFF22C55E)
                                            "STOPPED" -> Color(0xFF94A3B8)
                                            else -> QuickAccent
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .clickable { stateFilter = key }
                                                .background(
                                                    if (selected) chipColor.copy(alpha = 0.22f) else Color.Transparent,
                                                )
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) chipColor else QuickMuted,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (idx < filterItems.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(16.dp)
                                                    .background(QuickCardBorder),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = QuickMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Row 2: Search bar
                if (result is QuickDockerResult.Containers && containers.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                "Filter containers…",
                                fontSize = 11.sp,
                                color = QuickMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = QuickMuted,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear filter",
                                        tint = QuickMuted,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.sp, color = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = QuickText,
                            focusedContainerColor = QuickBg.copy(alpha = 0.7f),
                            unfocusedContainerColor = QuickBg.copy(alpha = 0.7f),
                            focusedBorderColor = QuickAccent,
                            unfocusedBorderColor = QuickCardBorder,
                            cursorColor = QuickAccent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        when (result) {
            is QuickDockerResult.Error -> QuickErrorCard(result.message)
            is QuickDockerResult.Containers -> {
                if (containers.isEmpty()) {
                    QuickCard {
                        Text("No Docker containers found.", color = QuickMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (actionError != null) {
                            item {
                                QuickErrorCard(actionError!!)
                            }
                        }
                        if (filteredContainers.isEmpty()) {
                            item {
                                QuickCard {
                                    Text("No matching containers.", color = QuickMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        items(filteredContainers, key = { it.name }) { container ->
                            DockerContainerCard(
                                container = container,
                                isBusy = busyContainer == container.name,
                                busyAction = busyAction,
                                anyBusy = busyContainer != null,
                                isRefreshing = refreshingContainer == container.name,
                                canRefresh = refreshingContainer == null && busyContainer == null,
                                onRefresh = { refreshSingleContainer(container.name) },
                                onAction = { action ->
                                    if (action == DockerAction.REMOVE) {
                                        confirmRemoveContainer = container.name
                                    } else {
                                        performAction(container.name, action)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DockerContainerCard(
    container: QuickDockerContainer,
    isBusy: Boolean,
    busyAction: DockerAction?,
    anyBusy: Boolean,
    isRefreshing: Boolean,
    canRefresh: Boolean,
    onRefresh: () -> Unit,
    onAction: (DockerAction) -> Unit,
) {
    val isUp = container.state.equals("running", ignoreCase = true)
    val stateColor = if (isUp) Color(0xFF22C55E) else Color(0xFF94A3B8)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = QuickCardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isUp) stateColor.copy(alpha = 0.30f) else QuickCardBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header: Status Halo + Name + Image Pill + State + Refresh
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(stateColor.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(stateColor),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = container.name,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = QuickAccent.copy(alpha = 0.10f),
                        ) {
                            Text(
                                text = container.image,
                                color = QuickAccent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusBadge(container.state.ifBlank { "unknown" }, stateColor)
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = QuickAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Surface(
                            onClick = { if (canRefresh) onRefresh() },
                            shape = RoundedCornerShape(8.dp),
                            color = QuickChipBg,
                            border = BorderStroke(1.dp, QuickCardBorder),
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh ${container.name}",
                                    tint = QuickMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Status & ID Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val statusColor = when {
                    container.status.contains("unhealthy", ignoreCase = true) -> Color(0xFFEF4444)
                    container.status.contains("healthy", ignoreCase = true) -> Color(0xFF86EFAC)
                    else -> QuickMuted
                }
                Text(
                    text = container.status,
                    color = statusColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (container.id.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = QuickChipBg,
                    ) {
                        Text(
                            text = container.id.take(12),
                            color = QuickMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // Container Resource Telemetry Panel
            val cpuFloat = container.cpuPercent.removeSuffix("%").trim().toFloatOrNull()
            val memFloat = container.memPercent.removeSuffix("%").trim().toFloatOrNull()
            val extraMetrics = buildList {
                if (container.diskSize.isNotBlank()) add("Disk" to container.diskSize)
                if (container.netIo.isNotBlank()) add("Net I/O" to container.netIo)
                if (container.blockIo.isNotBlank()) add("Block I/O" to container.blockIo)
                if (container.pids.isNotBlank()) add("PIDs" to container.pids)
            }
            val hasResourceMetrics = cpuFloat != null || memFloat != null ||
                container.memUsage.isNotBlank() || extraMetrics.isNotEmpty()
            if (hasResourceMetrics) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = QuickBg.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, QuickCardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (cpuFloat != null) {
                            UsageMeterRow(
                                label = "CPU",
                                percent = cpuFloat,
                                badgeText = container.cpuPercent,
                                barHeight = 5.dp,
                            )
                        }
                        if (memFloat != null) {
                            UsageMeterRow(
                                label = "Memory",
                                detail = container.memUsage.ifBlank { null },
                                percent = memFloat,
                                badgeText = container.memPercent,
                                barHeight = 5.dp,
                            )
                        } else if (container.memUsage.isNotBlank()) {
                            KeyValueRow("Memory", container.memUsage)
                        }
                        if (extraMetrics.isNotEmpty()) {
                            extraMetrics.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { (k, v) ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = QuickChipBg.copy(alpha = 0.7f),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                            ) {
                                                Text(
                                                    text = k,
                                                    color = QuickMuted,
                                                    fontSize = 10.sp,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = v,
                                                    color = QuickText,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top 3 High-Usage Processes from `top -H`
            if (isUp && container.topProcesses.isNotEmpty()) {
                DockerTopProcessesPanel(container.topProcesses)
            }

            // Ports
            if (container.ports.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    container.ports.forEach { port ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = QuickAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, QuickAccent.copy(alpha = 0.25f)),
                        ) {
                            Text(
                                text = port,
                                color = QuickText,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            // Action Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(QuickCardBorder),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    DockerActionChip(
                        label = if (isBusy && busyAction == DockerAction.RESTART) "Restarting…" else "Restart",
                        accent = QuickAccent,
                        enabled = !anyBusy,
                        fullWidth = true,
                        onClick = { onAction(DockerAction.RESTART) },
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (isUp) {
                        DockerActionChip(
                            label = if (isBusy && busyAction == DockerAction.STOP) "Stopping…" else "Stop",
                            accent = Color(0xFFF59E0B),
                            enabled = !anyBusy,
                            fullWidth = true,
                            onClick = { onAction(DockerAction.STOP) },
                        )
                    } else {
                        DockerActionChip(
                            label = if (isBusy && busyAction == DockerAction.START) "Starting…" else "Start",
                            accent = Color(0xFF22C55E),
                            enabled = !anyBusy,
                            fullWidth = true,
                            onClick = { onAction(DockerAction.START) },
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    DockerActionChip(
                        label = if (isBusy && busyAction == DockerAction.REMOVE) "Removing…" else "Remove",
                        accent = Color(0xFFEF4444),
                        enabled = !anyBusy,
                        fullWidth = true,
                        onClick = { onAction(DockerAction.REMOVE) },
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(
                        color = QuickAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockerTopProcessesPanel(processes: List<QuickDockerProcess>) {
    val maxCpu = (processes.maxOfOrNull { it.cpuPercent } ?: 0f).coerceAtLeast(1f)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = QuickBg.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, QuickAccent.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = QuickAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, QuickAccent.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = "TOP ${processes.size}",
                            color = QuickAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Processes",
                        color = QuickText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "CPU · MEM",
                    color = QuickMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }

            processes.forEachIndexed { index, proc ->
                val cpuColor = usageColor(proc.cpuPercent.roundToInt())
                val rankColor = if (index == 0 && proc.cpuPercent >= 25f) cpuColor else QuickMuted
                val relFraction = (proc.cpuPercent / maxCpu).coerceIn(0.04f, 1f)
                val displayName = remember(proc.command) { formatDockerProcessName(proc.command) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(QuickChipBg.copy(alpha = 0.55f))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${index + 1}",
                                color = rankColor,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = displayName.ifEmpty { proc.command },
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusBadge(
                                text = "${String.format(Locale.US, "%.1f", proc.cpuPercent)}%",
                                color = cpuColor,
                            )
                            proc.memPercent?.takeIf { it >= 0.1f }?.let { mem ->
                                StatusBadge(
                                    text = "${String.format(Locale.US, "%.1f", mem)}%M",
                                    color = QuickAccent,
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { relFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = cpuColor,
                        trackColor = QuickBg,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockerActionChip(
    label: String,
    accent: Color,
    enabled: Boolean,
    fullWidth: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = { if (enabled) onClick() },
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) accent.copy(alpha = 0.14f) else QuickChipBg.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) accent.copy(alpha = 0.45f) else QuickCardBorder,
        ),
        modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                color = if (enabled) accent else QuickMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CleanupIconChip(
    action: DiskCleanupAction,
    isBusy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(0xFFF59E0B)
    val tint = if (enabled || isBusy) accent else QuickMuted
    Surface(
        onClick = { if (enabled) onClick() },
        shape = RoundedCornerShape(10.dp),
        color = if (enabled || isBusy) accent.copy(alpha = 0.14f) else QuickChipBg.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled || isBusy) accent.copy(alpha = 0.45f) else QuickCardBorder,
        ),
        modifier = modifier
            .height(36.dp)
            .semantics { contentDescription = action.label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isBusy) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                when (action) {
                    DiskCleanupAction.TEMP_FILES -> {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = action.label,
                            tint = tint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DiskCleanupAction.USER_CACHE -> {
                        // Broom / sweep icon for user cache
                        Canvas(modifier = Modifier.size(18.dp)) {
                            val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            // Handle
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.72f, size.height * 0.12f),
                                end = Offset(size.width * 0.44f, size.height * 0.52f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                            // Bristle head
                            val path = Path().apply {
                                moveTo(size.width * 0.30f, size.height * 0.48f)
                                lineTo(size.width * 0.58f, size.height * 0.56f)
                                lineTo(size.width * 0.70f, size.height * 0.86f)
                                lineTo(size.width * 0.16f, size.height * 0.76f)
                                close()
                            }
                            drawPath(path = path, color = tint, style = stroke)
                        }
                    }
                    DiskCleanupAction.PACKAGE_CACHE -> {
                        // Package box icon
                        Canvas(modifier = Modifier.size(18.dp)) {
                            val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            val box = Path().apply {
                                moveTo(size.width * 0.50f, size.height * 0.12f)
                                lineTo(size.width * 0.86f, size.height * 0.30f)
                                lineTo(size.width * 0.86f, size.height * 0.70f)
                                lineTo(size.width * 0.50f, size.height * 0.88f)
                                lineTo(size.width * 0.14f, size.height * 0.70f)
                                lineTo(size.width * 0.14f, size.height * 0.30f)
                                close()
                            }
                            drawPath(path = box, color = tint, style = stroke)
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.14f, size.height * 0.30f),
                                end = Offset(size.width * 0.50f, size.height * 0.48f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.86f, size.height * 0.30f),
                                end = Offset(size.width * 0.50f, size.height * 0.48f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.50f, size.height * 0.48f),
                                end = Offset(size.width * 0.50f, size.height * 0.88f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    DiskCleanupAction.OLD_LOGS -> {
                        // Log document icon
                        Canvas(modifier = Modifier.size(18.dp)) {
                            val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            drawRoundRect(
                                color = tint,
                                topLeft = Offset(size.width * 0.20f, size.height * 0.12f),
                                size = Size(size.width * 0.60f, size.height * 0.76f),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                                style = stroke,
                            )
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.33f, size.height * 0.36f),
                                end = Offset(size.width * 0.67f, size.height * 0.36f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.33f, size.height * 0.54f),
                                end = Offset(size.width * 0.67f, size.height * 0.54f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = tint,
                                start = Offset(size.width * 0.33f, size.height * 0.72f),
                                end = Offset(size.width * 0.55f, size.height * 0.72f),
                                strokeWidth = stroke.width,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val DEPLOY_PREFS_NAME = "caster_ssh_quick"
private const val KEY_GIT_STASH = "git_stash_before_deploy"

@Composable
private fun DeployContent(
    onRunningChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(DEPLOY_PREFS_NAME, Context.MODE_PRIVATE)
    }
    val scope = rememberCoroutineScope()

    var targets by remember { mutableStateOf<List<DeployTarget>>(emptyList()) }
    var homeDir by remember { mutableStateOf("") }
    var loadingTargets by remember { mutableStateOf(true) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var gitStash by remember { mutableStateOf(prefs.getBoolean(KEY_GIT_STASH, false)) }

    var activeLabel by remember { mutableStateOf<String?>(null) }
    var activePath by remember { mutableStateOf<String?>(null) }
    var lastCommand by remember { mutableStateOf<String?>(null) }

    var deployState by remember { mutableStateOf(DeployState.IDLE) }
    var outputLog by remember { mutableStateOf("") }
    var exitCode by remember { mutableIntStateOf(0) }
    var errorDetail by remember { mutableStateOf<String?>(null) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var deployJob by remember { mutableStateOf<Job?>(null) }
    var confirmScriptPath by remember { mutableStateOf<String?>(null) }
    val logScrollState = rememberScrollState()

    BackHandler(enabled = deployState != DeployState.IDLE && deployState != DeployState.RUNNING) {
        outputLog = ""
        deployState = DeployState.IDLE
        errorDetail = null
        activeLabel = null
        activePath = null
        lastCommand = null
    }

    fun scanTargets() {
        scope.launch {
            loadingTargets = true
            scanError = null
            val res = SshSession.execCommand(buildFindDeployTargetsCommand(), timeoutMs = 15_000)
            res.onSuccess { raw ->
                val parsed = parseDeployScanResult(raw)
                homeDir = parsed.homeDir
                targets = parsed.targets
            }.onFailure { err ->
                scanError = err.message ?: "Failed to scan projects"
                targets = emptyList()
            }
            loadingTargets = false
        }
    }

    LaunchedEffect(Unit) {
        scanTargets()
    }

    LaunchedEffect(deployState) {
        onRunningChange(deployState == DeployState.RUNNING)
        if (deployState == DeployState.RUNNING) {
            val startedAt = System.currentTimeMillis()
            while (deployState == DeployState.RUNNING) {
                elapsedSec = (System.currentTimeMillis() - startedAt) / 1000L
                delay(500)
            }
        }
    }

    LaunchedEffect(outputLog.length) {
        if (outputLog.isNotEmpty()) {
            logScrollState.animateScrollTo(logScrollState.maxValue)
        }
    }

    fun formatDuration(sec: Long): String {
        val m = sec / 60
        val s = sec % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun executeCommand(label: String, path: String, command: String) {
        if (deployState == DeployState.RUNNING) return
        activeLabel = label
        activePath = path
        lastCommand = command
        deployState = DeployState.RUNNING
        outputLog = ""
        errorDetail = null
        exitCode = 0
        elapsedSec = 0L

        deployJob = scope.launch {
            try {
                val res = SshSession.execCommandStreaming(command) { chunk ->
                    outputLog += stripAnsiAndCarriageReturn(chunk)
                }
                res.onSuccess { streamRes ->
                    exitCode = streamRes.exitCode
                    deployState = if (streamRes.exitCode == 0) {
                        DeployState.SUCCEEDED
                    } else {
                        errorDetail = "$label exited with code ${streamRes.exitCode}"
                        DeployState.FAILED
                    }
                }.onFailure { err ->
                    if (err is CancellationException) {
                        deployState = DeployState.CANCELLED
                    } else {
                        errorDetail = err.message ?: "Deployment failed"
                        deployState = DeployState.FAILED
                    }
                }
            } catch (_: CancellationException) {
                deployState = DeployState.CANCELLED
            }
        }
    }

    fun runScript(path: String) {
        val label = path.substringAfterLast('/')
        executeCommand(label, path, buildRunShScriptCommand(path, gitStash = gitStash))
    }

    val filteredTargets = remember(targets, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) targets else targets.filter { it.path.contains(q, ignoreCase = true) }
    }
    val displayGroups = remember(filteredTargets, homeDir) {
        groupShTargetsByMainFolder(filteredTargets, homeDir)
    }
    var collapsedGroups by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header / Active Action Card
        QuickCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = activeLabel ?: "Deploy (.sh)",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activePath ?: if (deployState == DeployState.IDLE && !loadingTargets && targets.isNotEmpty()) {
                                "${filteredTargets.size} scripts • ${displayGroups.size} folders"
                            } else {
                                "Tap a .sh script below to run"
                            },
                            color = QuickMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (deployState == DeployState.IDLE) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = {
                                    gitStash = !gitStash
                                    prefs.edit().putBoolean(KEY_GIT_STASH, gitStash).apply()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (gitStash) Color(0xFFF59E0B).copy(alpha = 0.18f) else QuickChipBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (gitStash) Color(0xFFF59E0B) else QuickCardBorder,
                                ),
                            ) {
                                Text(
                                    text = if (gitStash) "Git Stash: ON" else "Git Stash: OFF",
                                    color = if (gitStash) Color(0xFFF59E0B) else QuickMuted,
                                    fontSize = 11.sp,
                                    fontWeight = if (gitStash) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                            IconButton(
                                onClick = { if (!loadingTargets) scanTargets() },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Rescan .sh scripts",
                                    tint = QuickAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (deployState == DeployState.IDLE) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter .sh scripts…", fontSize = 12.sp, color = QuickMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = QuickMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear filter",
                                        tint = QuickMuted,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.sp, color = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = QuickText,
                            focusedContainerColor = QuickChipBg,
                            unfocusedContainerColor = QuickChipBg,
                            focusedBorderColor = QuickAccent,
                            unfocusedBorderColor = QuickCardBorder,
                            cursorColor = QuickAccent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (deployState == DeployState.RUNNING) {
                    Surface(
                        onClick = { deployJob?.cancel() },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Cancel Execution",
                            color = Color(0xFFEF4444),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else if (lastCommand != null && activeLabel != null && activePath != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = { executeCommand(activeLabel!!, activePath!!, lastCommand!!) },
                            shape = RoundedCornerShape(10.dp),
                            color = QuickAccent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, QuickAccent),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "Run Again",
                                color = QuickAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                            )
                        }
                        Surface(
                            onClick = {
                                outputLog = ""
                                deployState = DeployState.IDLE
                                errorDetail = null
                                activeLabel = null
                                activePath = null
                                lastCommand = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = QuickChipBg,
                            border = BorderStroke(1.dp, QuickCardBorder),
                        ) {
                            Text(
                                text = "All Targets",
                                color = QuickMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }

        if (deployState == DeployState.IDLE) {
            when {
                loadingTargets -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = QuickCardBg,
                        border = BorderStroke(1.dp, QuickCardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(
                                color = QuickAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Scanning .sh scripts…", color = QuickMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                scanError != null -> QuickErrorCard(scanError!!)

                displayGroups.isEmpty() -> {
                    QuickCard {
                        Text(
                            text = if (targets.isEmpty()) {
                                "No .sh scripts found under your home directory."
                            } else {
                                "No matching .sh scripts."
                            },
                            color = QuickMuted,
                            fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        displayGroups.forEach { group ->
                            val isCollapsed = group.groupKey in collapsedGroups
                            item(key = "hdr:${group.groupKey}") {
                                Surface(
                                    onClick = {
                                        collapsedGroups = if (isCollapsed) {
                                            collapsedGroups - group.groupKey
                                        } else {
                                            collapsedGroups + group.groupKey
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = QuickChipBg,
                                    border = BorderStroke(1.dp, QuickCardBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(QuickAccent),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = group.groupName,
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (group.groupPath.isNotEmpty() && group.groupPath != group.groupName) {
                                                    Text(
                                                        text = group.groupPath,
                                                        color = QuickMuted,
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        StatusBadge(
                                            text = "${group.targets.size}",
                                            color = QuickAccent,
                                        )
                                    }
                                }
                            }
                            if (!isCollapsed) {
                                items(group.targets, key = { it.path }) { target ->
                                    val fileName = target.path.substringAfterLast('/')
                                    val normalizedHomePrefix = homeDir.trimEnd('/').let { if (it.isNotEmpty()) "$it/" else "" }
                                    val subPath = when {
                                        target.path.startsWith("${group.groupKey}/") ->
                                            target.path.removePrefix("${group.groupKey}/")
                                        normalizedHomePrefix.isNotEmpty() && target.path.startsWith(normalizedHomePrefix) ->
                                            target.path.removePrefix(normalizedHomePrefix)
                                        else -> target.path
                                    }
                                    Surface(
                                        onClick = { confirmScriptPath = target.path },
                                        shape = RoundedCornerShape(12.dp),
                                        color = QuickCardBg,
                                        border = BorderStroke(1.dp, QuickCardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = fileName,
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (subPath != fileName) {
                                                    Text(
                                                        text = subPath,
                                                        color = QuickMuted,
                                                        fontSize = 11.sp,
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
                    }
                }
            }
        } else {
            // Live Progress & Completion Status Card
            val (statusLabel, statusColor) = when (deployState) {
                DeployState.RUNNING -> "LIVE" to QuickAccent
                DeployState.SUCCEEDED -> "Completed (Exit 0)" to Color(0xFF22C55E)
                DeployState.FAILED -> "Failed (Exit $exitCode)" to Color(0xFFEF4444)
                DeployState.CANCELLED -> "Cancelled" to Color(0xFFF59E0B)
                DeployState.IDLE -> "" to QuickMuted
            }

            val pulseAlpha = if (deployState == DeployState.RUNNING) {
                val pulseTransition = rememberInfiniteTransition(label = "deployLivePulse")
                val animated by pulseTransition.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 700),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "pulseAlpha",
                )
                animated
            } else 1f

            QuickCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (deployState == DeployState.RUNNING) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = QuickAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, QuickAccent.copy(alpha = 0.55f)),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E).copy(alpha = pulseAlpha)),
                                        )
                                        Text(
                                            text = "LIVE DEPLOY",
                                            color = QuickAccent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                CircularProgressIndicator(
                                    color = QuickAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                            } else {
                                StatusBadge(statusLabel, statusColor)
                            }
                        }
                        val lineCount = remember(outputLog) {
                            if (outputLog.isEmpty()) 0 else outputLog.lines().count { it.isNotBlank() }
                        }
                        Text(
                            text = "${formatDuration(elapsedSec)}  •  $lineCount lines",
                            color = QuickMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        )
                    }
                    if (deployState == DeployState.RUNNING) {
                        val activeStep = detectDeployStepIndex(outputLog, gitStash)
                        val steps = listOf("Stash", "Pull", "Build", "Start", "Ready")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            steps.forEachIndexed { idx, stepName ->
                                if (idx == 0 && !gitStash) return@forEachIndexed
                                val isDone = idx < activeStep
                                val isCurrent = idx == activeStep
                                val pillColor = when {
                                    isDone -> Color(0xFF22C55E)
                                    isCurrent -> QuickAccent
                                    else -> QuickMuted
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = pillColor.copy(alpha = if (isCurrent) 0.2f else 0.1f),
                                    border = BorderStroke(
                                        1.dp,
                                        pillColor.copy(alpha = if (isCurrent || isDone) 0.55f else 0.25f),
                                    ),
                                ) {
                                    Text(
                                        text = if (isDone) "✓ $stepName" else stepName,
                                        color = pillColor,
                                        fontSize = 10.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            color = QuickAccent,
                            trackColor = QuickChipBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                        Text(
                            text = detectDeployStage(outputLog),
                            color = QuickText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (deployState == DeployState.SUCCEEDED) {
                        Text(
                            text = "${activeLabel ?: "Deploy"} completed in ${formatDuration(elapsedSec)}.",
                            color = Color(0xFF86EFAC),
                            fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    } else if (errorDetail != null) {
                        Text(
                            text = errorDetail!!,
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            // Live Output Log with syntax highlighting
            val styledLog = remember(outputLog) {
                if (outputLog.isBlank()) {
                    null
                } else {
                    buildAnnotatedString {
                        val lines = outputLog.lines()
                        lines.forEachIndexed { idx, line ->
                            val lower = line.lowercase(Locale.US)
                            val lineColor = when {
                                "error" in lower || "failed" in lower || "fatal" in lower -> Color(0xFFFCA5A5)
                                "started" in lower || "healthy" in lower || "done" in lower || "running" in lower -> Color(0xFF86EFAC)
                                line.startsWith("===") || "pulling" in lower || "building" in lower || "step " in lower -> QuickAccent
                                else -> QuickText
                            }
                            withStyle(SpanStyle(color = lineColor)) {
                                append(line)
                            }
                            if (idx < lines.lastIndex) append('\n')
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = QuickCardBg,
                border = BorderStroke(1.dp, QuickCardBorder),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (styledLog != null) {
                    Text(
                        text = styledLog,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(logScrollState)
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                } else {
                    Text(
                        text = "Waiting for output…",
                        color = QuickMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                    )
                }
            }
        }
    }

    confirmScriptPath?.let { scriptPath ->
        val scriptName = scriptPath.substringAfterLast('/')
        AlertDialog(
            onDismissRequest = { confirmScriptPath = null },
            containerColor = QuickCardBg,
            titleContentColor = Color.White,
            textContentColor = QuickText,
            title = { Text("Run $scriptName?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (gitStash) {
                            "Execute this script on the remote host (with git stash before running)?"
                        } else {
                            "Execute this script on the remote host?"
                        },
                        fontSize = 13.sp,
                    )
                    Text(
                        text = scriptPath,
                        color = QuickAccent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmScriptPath = null
                        runScript(scriptPath)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = QuickAccent),
                ) {
                    Text("Run")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmScriptPath = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = QuickMuted),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TopCpuContent(raw: String) {
    val processes = remember(raw) { parseTopCpu(raw) }
    if (processes.isEmpty()) {
        QuickErrorCard("Could not parse process list.\n$raw")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(processes, key = { it.pid }) { proc ->
            val cpuColor = usageColor(proc.cpuPercent.roundToInt())
            QuickCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = proc.shortName,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge("CPU ${String.format(Locale.US, "%.1f", proc.cpuPercent)}%", cpuColor)
                            StatusBadge("MEM ${String.format(Locale.US, "%.1f", proc.memPercent)}%", QuickAccent)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("PID ${proc.pid}", color = QuickMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("User: ${proc.user}", color = QuickMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (proc.rssKb > 0) {
                            Text("RSS: ${formatKb(proc.rssKb)}", color = QuickMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(
                        text = proc.command,
                        color = QuickText.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PortsContent(raw: String) {
    val ports = remember(raw) { parsePorts(raw) }
    if (ports.isEmpty()) {
        QuickErrorCard("No listening ports found or output could not be parsed.\n$raw")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(ports, key = { "${it.protocol}:${it.address}:${it.port}:${it.process}" }) { entry ->
            val protoColor = if (entry.protocol.startsWith("TCP")) QuickAccent else Color(0xFFA78BFA)
            QuickCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = QuickChipBg,
                            border = BorderStroke(1.dp, QuickCardBorder),
                        ) {
                            Text(
                                text = ":${entry.port}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = entry.process.ifBlank { "Bind: ${entry.address}" },
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${entry.address}:${entry.port}",
                                color = QuickMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatusBadge(entry.protocol, protoColor)
                        if (entry.state.isNotBlank()) {
                            Text(entry.state, color = QuickMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
