package mano.algo.caster.ui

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import mano.algo.caster.remote.SshSession
import java.util.Locale
import kotlin.math.roundToInt

enum class QuickPreset(
    val label: String,
    val command: String,
    val description: String,
) {
    SYSTEM_INFO(
        label = "System Info",
        command = "echo \"===CPUSTAT===\"; if [ -r /proc/stat ]; then head -n1 /proc/stat; fi; echo \"===OS===\"; (grep -E '^PRETTY_NAME=' /etc/os-release 2>/dev/null || sw_vers 2>/dev/null); echo \"===UNAME===\"; uname -n; uname -s; uname -r; uname -m; echo \"===CPU===\"; (nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null); echo \"===UPTIME===\"; uptime 2>/dev/null; echo \"===MEM===\"; (free -m 2>/dev/null || free -h 2>/dev/null); echo \"===DISK===\"; (df -P -k 2>/dev/null || df -k 2>/dev/null); echo \"===CPUSTAT===\"; if [ -r /proc/stat ]; then (sleep 0.15 2>/dev/null || sleep 1); head -n1 /proc/stat; else top -l 1 -n 0 2>/dev/null | grep -i \"CPU usage\"; fi",
        description = "OS, overall usage, CPU, memory & disk",
    ),
    DISK_SPACE(
        label = "Disk Space",
        command = "df -P -k 2>/dev/null || df -k 2>/dev/null",
        description = "Mounted filesystems & visual folder/file usage",
    ),
    DOCKER(
        label = "Docker",
        command = "T=\$(mktemp 2>/dev/null || echo /tmp/.caster_ps_\$\$); docker ps -a --size --format '{{.Names}}\\t{{.Image}}\\t{{.Status}}\\t{{.State}}\\t{{.Ports}}\\t{{.Size}}\\t{{.ID}}' >\"\$T\" 2>&1 & P=\$!; S=\$(docker stats --no-stream --format '{{.Name}}\\t{{.CPUPerc}}\\t{{.MemUsage}}\\t{{.MemPerc}}\\t{{.NetIO}}\\t{{.BlockIO}}\\t{{.PIDs}}' 2>/dev/null); wait \$P; echo \"===PS===\"; cat \"\$T\" 2>/dev/null; rm -f \"\$T\"; echo \"===STATS===\"; [ -n \"\$S\" ] && printf '%s\\n' \"\$S\"",
        description = "Containers, CPU, memory, disk, I/O & actions",
    ),
    SERVICES(
        label = "Services",
        command = "if command -v systemctl >/dev/null 2>&1; then echo \"===SYSTEMCTL===\"; systemctl list-units --type=service --state=failed,running --no-pager --no-legend --plain 2>&1 | head -n 50; else echo \"===SERVICE===\"; service --status-all 2>&1 | head -n 40; fi",
        description = "Failed & active system services",
    ),
    TOP_CPU(
        label = "Top CPU",
        command = "(ps aux --sort=-%cpu 2>/dev/null || ps aux -r 2>/dev/null || ps aux 2>/dev/null) | head -n 16",
        description = "Highest CPU & memory processes",
    ),
    PORTS(
        label = "Ports",
        command = "(ss -tulpn 2>/dev/null || netstat -tulpn 2>/dev/null) | head -n 35",
        description = "Listening TCP/UDP sockets & processes",
    ),
}

// ---------------------------------------------------------------------------
// Structured data models
// ---------------------------------------------------------------------------

data class QuickSystemInfo(
    val hostname: String = "",
    val osName: String = "",
    val kernel: String = "",
    val arch: String = "",
    val cpuCores: String = "",
    val cpuUsagePercent: Float? = null,
    val uptime: String = "",
    val users: String = "",
    val loadAverages: List<String> = emptyList(),
    val memTotalMb: Long? = null,
    val memUsedMb: Long? = null,
    val memAvailMb: Long? = null,
    val swapTotalMb: Long? = null,
    val swapUsedMb: Long? = null,
    val rawMemFallback: String? = null,
    val diskTotalKb: Long? = null,
    val diskUsedKb: Long? = null,
    val diskAvailKb: Long? = null,
    val diskUsedPercent: Int? = null,
)

data class QuickDiskEntry(
    val filesystem: String,
    val mountPoint: String,
    val totalKb: Long,
    val usedKb: Long,
    val availKb: Long,
    val usedPercent: Int,
    val isVirtual: Boolean,
)

data class QuickPathUsageEntry(
    val path: String,
    val name: String,
    val sizeKb: Long,
)

sealed interface QuickPathUsageResult {
    data class Success(
        val targetPath: String,
        val isDirectory: Boolean,
        val totalKb: Long,
        val children: List<QuickPathUsageEntry>,
    ) : QuickPathUsageResult
    data class Error(val message: String) : QuickPathUsageResult
}

data class QuickBrowseEntry(
    val name: String,
    val isDirectory: Boolean,
)

data class QuickBrowseResult(
    val currentPath: String,
    val entries: List<QuickBrowseEntry>,
    val error: String? = null,
)

data class QuickDockerContainer(
    val name: String,
    val image: String,
    val status: String,
    val state: String,
    val ports: List<String>,
    val id: String = "",
    val diskSize: String = "",
    val cpuPercent: String = "",
    val memUsage: String = "",
    val memPercent: String = "",
    val netIo: String = "",
    val blockIo: String = "",
    val pids: String = "",
)

sealed interface QuickDockerResult {
    data class Containers(val items: List<QuickDockerContainer>) : QuickDockerResult
    data class Error(val message: String) : QuickDockerResult
}

data class QuickServiceEntry(
    val name: String,
    val status: String,
    val isFailed: Boolean,
    val isRunning: Boolean,
    val description: String = "",
)

sealed interface QuickServicesResult {
    data class Services(val items: List<QuickServiceEntry>) : QuickServicesResult
    data class Error(val message: String) : QuickServicesResult
}

data class QuickProcessEntry(
    val pid: String,
    val user: String,
    val cpuPercent: Float,
    val memPercent: Float,
    val rssKb: Long,
    val stat: String,
    val shortName: String,
    val command: String,
)

data class QuickPortEntry(
    val protocol: String,
    val state: String,
    val address: String,
    val port: String,
    val process: String,
)

// ---------------------------------------------------------------------------
// Parsers
// ---------------------------------------------------------------------------

internal fun parseCpuUsage(lines: List<String>): Float? {
    val statLines = lines.filter { it.startsWith("cpu ") || it.startsWith("cpu\t") }
    if (statLines.size >= 2) {
        fun parseStat(line: String): Pair<Long, Long>? {
            val nums = line.split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (nums.size < 4) return null
            val total = nums.sum()
            val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
            return total to idle
        }
        val first = parseStat(statLines[0])
        val second = parseStat(statLines[1])
        if (first != null && second != null) {
            val deltaTotal = second.first - first.first
            val deltaIdle = second.second - first.second
            if (deltaTotal > 0) {
                return (((deltaTotal - deltaIdle) * 100.0) / deltaTotal).toFloat().coerceIn(0f, 100f)
            }
        }
    }
    // macOS fallback: "CPU usage: 12.34% user, 5.67% sys, 81.99% idle"
    val macLine = lines.firstOrNull { it.contains("CPU usage", ignoreCase = true) }
    if (macLine != null) {
        val idleMatch = Regex("""(\d+(?:\.\d+)?)%\s*idle""", RegexOption.IGNORE_CASE).find(macLine)
        val idlePct = idleMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
        if (idlePct != null) {
            return (100f - idlePct).coerceIn(0f, 100f)
        }
    }
    return null
}

private fun parseSections(raw: String, trimLines: Boolean = true): Map<String, List<String>> {
    val sections = mutableMapOf<String, MutableList<String>>()
    var currentSection = ""
    raw.lines().forEach { line ->
        val value = if (trimLines) line.trim() else line.trimEnd('\r')
        val marker = value.trim()
        if (marker.startsWith("===") && marker.endsWith("===") && marker.length > 6) {
            currentSection = marker.removeSurrounding("===")
            sections.getOrPut(currentSection) { mutableListOf() }
        } else if (value.isNotEmpty()) {
            sections.getOrPut(currentSection) { mutableListOf() }.add(value)
        }
    }
    return sections
}

internal fun parseSystemInfo(raw: String): QuickSystemInfo {
    val sections = parseSections(raw)

    val osLines = sections["OS"].orEmpty()
    val prettyOs = osLines.firstOrNull { it.startsWith("PRETTY_NAME=") }
        ?.substringAfter("PRETTY_NAME=")
        ?.trim('"', '\'')
        ?: osLines.joinToString(" ").ifBlank { "" }

    val unameLines = sections["UNAME"].orEmpty()
    val hostname = unameLines.getOrNull(0).orEmpty()
    val kernelName = unameLines.getOrNull(1).orEmpty()
    val kernelRelease = unameLines.getOrNull(2).orEmpty()
    val arch = unameLines.getOrNull(3).orEmpty()

    val cpuCores = sections["CPU"].orEmpty().firstOrNull()?.toIntOrNull()?.toString().orEmpty()
    val cpuUsagePercent = parseCpuUsage(sections["CPUSTAT"].orEmpty())

    val uptimeLine = sections["UPTIME"].orEmpty().firstOrNull().orEmpty()
    var uptimeStr = ""
    var usersStr = ""
    val loadList = mutableListOf<String>()
    if (uptimeLine.isNotEmpty()) {
        val loadMatch = Regex("""load averages?:\s*(.+)$""", RegexOption.IGNORE_CASE).find(uptimeLine)
        if (loadMatch != null) {
            loadList.addAll(
                loadMatch.groupValues[1]
                    .split(',', ' ')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(3)
            )
        }
        val beforeLoad = uptimeLine.substringBefore("load average").trimEnd(',', ' ')
        val usersMatch = Regex("""(\d+\s+users?)""", RegexOption.IGNORE_CASE).find(beforeLoad)
        if (usersMatch != null) {
            usersStr = usersMatch.groupValues[1]
        }
        val upMatch = Regex("""\bup\s+(.+?)(?:,\s*\d+\s+users?|$)""", RegexOption.IGNORE_CASE).find(beforeLoad)
        if (upMatch != null) {
            uptimeStr = upMatch.groupValues[1].trim().trimEnd(',')
        }
    }

    val memLines = sections["MEM"].orEmpty()
    var memTotal: Long? = null
    var memUsed: Long? = null
    var memAvail: Long? = null
    var swapTotal: Long? = null
    var swapUsed: Long? = null
    memLines.forEach { line ->
        val cols = line.split(Regex("\\s+"))
        when {
            cols.firstOrNull()?.startsWith("Mem:", ignoreCase = true) == true && cols.size >= 3 -> {
                memTotal = cols.getOrNull(1)?.toLongOrNull()
                memUsed = cols.getOrNull(2)?.toLongOrNull()
                memAvail = cols.getOrNull(6)?.toLongOrNull() ?: cols.getOrNull(3)?.toLongOrNull()
            }
            cols.firstOrNull()?.startsWith("Swap:", ignoreCase = true) == true && cols.size >= 3 -> {
                swapTotal = cols.getOrNull(1)?.toLongOrNull()
                swapUsed = cols.getOrNull(2)?.toLongOrNull()
            }
        }
    }

    val fallbackMem = if (memTotal == null && memLines.isNotEmpty()) memLines.joinToString("\n") else null

    val diskLines = sections["DISK"].orEmpty()
    val diskEntries = if (diskLines.isNotEmpty()) parseDiskSpace(diskLines.joinToString("\n")) else emptyList()
    val physicalDisks = diskEntries
        .filter { !it.isVirtual }
        .distinctBy { it.filesystem }
        .ifEmpty { diskEntries.filter { it.mountPoint == "/" } }
        .ifEmpty { diskEntries }
    val diskTotalKb = if (physicalDisks.isNotEmpty()) physicalDisks.sumOf { it.totalKb } else null
    val diskUsedKb = if (physicalDisks.isNotEmpty()) physicalDisks.sumOf { it.usedKb } else null
    val diskAvailKb = if (physicalDisks.isNotEmpty()) physicalDisks.sumOf { it.availKb } else null
    val diskUsedPercent = if (diskTotalKb != null && diskUsedKb != null && diskTotalKb > 0L) {
        ((diskUsedKb * 100.0) / diskTotalKb).roundToInt().coerceIn(0, 100)
    } else if (diskTotalKb != null) {
        0
    } else {
        null
    }

    return QuickSystemInfo(
        hostname = hostname,
        osName = prettyOs.ifBlank { kernelName },
        kernel = listOf(kernelName, kernelRelease).filter { it.isNotBlank() }.joinToString(" "),
        arch = arch,
        cpuCores = cpuCores,
        cpuUsagePercent = cpuUsagePercent,
        uptime = uptimeStr,
        users = usersStr,
        loadAverages = loadList,
        memTotalMb = memTotal,
        memUsedMb = memUsed,
        memAvailMb = memAvail,
        swapTotalMb = swapTotal,
        swapUsedMb = swapUsed,
        rawMemFallback = fallbackMem,
        diskTotalKb = diskTotalKb,
        diskUsedKb = diskUsedKb,
        diskAvailKb = diskAvailKb,
        diskUsedPercent = diskUsedPercent,
    )
}

internal fun parseDiskSpace(raw: String): List<QuickDiskEntry> {
    val virtualFs = setOf(
        "tmpfs", "devtmpfs", "udev", "devfs", "efivarfs", "squashfs", "overlay", "none",
        "shm", "cgroup", "cgroup2", "pstore", "securityfs", "debugfs", "tracefs",
        "fusectl", "configfs", "binfmt_misc", "mqueue", "hugetlbfs", "rpc_pipefs",
    )
    val entries = mutableListOf<QuickDiskEntry>()
    raw.lines().drop(1).forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@forEach
        val match = Regex("""^(\S+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)%?\s+(.+)$""").find(trimmed)
            ?: return@forEach
        val fs = match.groupValues[1]
        val total = match.groupValues[2].toLongOrNull() ?: 0L
        val used = match.groupValues[3].toLongOrNull() ?: 0L
        val avail = match.groupValues[4].toLongOrNull() ?: 0L
        val pct = match.groupValues[5].toIntOrNull()
            ?: if (total > 0) ((used * 100.0) / total).roundToInt() else 0
        val mount = match.groupValues[6].trim()
        val isVirt = fs.lowercase(Locale.US) in virtualFs ||
            mount.startsWith("/sys") ||
            mount.startsWith("/proc") ||
            mount.startsWith("/dev") ||
            mount.startsWith("/run")
        entries += QuickDiskEntry(
            filesystem = fs,
            mountPoint = mount,
            totalKb = total,
            usedKb = used,
            availKb = avail,
            usedPercent = pct.coerceIn(0, 100),
            isVirtual = isVirt,
        )
    }
    return entries.sortedWith(compareBy<QuickDiskEntry> { it.isVirtual }.thenBy { it.mountPoint })
}

internal fun resolveSshPath(path: String): String {
    val trimmed = path.trim()
    return when {
        trimmed.isEmpty() || trimmed == "~" -> "\"\$HOME\""
        trimmed.startsWith("~/") -> "\"\$HOME/\"${shellQuote(trimmed.removePrefix("~/"))}"
        else -> shellQuote(trimmed)
    }
}

internal fun buildPathUsageCommand(path: String): String {
    val target = resolveSshPath(path)
    return "TARGET=$target; " +
        "if [ ! -e \"\$TARGET\" ]; then echo \"===ERR===\"; echo \"Path not found: \$TARGET\"; " +
        "else echo \"===PATH===\"; (cd \"\$TARGET\" 2>/dev/null && pwd || echo \"\$TARGET\"); " +
        "echo \"===TYPE===\"; if [ -d \"\$TARGET\" ]; then echo \"dir\"; else echo \"file\"; fi; " +
        "echo \"===TOTAL===\"; du -sk \"\$TARGET\" 2>&1; " +
        "if [ -d \"\$TARGET\" ]; then echo \"===CHILDREN===\"; (du -k -d 1 \"\$TARGET\" 2>/dev/null || du -sk \"\$TARGET\"/* 2>/dev/null) | sort -rn | head -n 40; fi; fi"
}

internal fun parsePathUsage(raw: String, requestedPath: String): QuickPathUsageResult {
    val sections = parseSections(raw)

    val errLines = sections["ERR"].orEmpty()
    if (errLines.isNotEmpty()) {
        return QuickPathUsageResult.Error(errLines.joinToString("\n"))
    }

    val resolvedPath = sections["PATH"].orEmpty().firstOrNull()?.ifBlank { null }
        ?: requestedPath.trim().ifBlank { "~" }
    val isDir = sections["TYPE"].orEmpty().firstOrNull()?.equals("dir", ignoreCase = true) ?: false

    fun parseDuLine(line: String): Pair<Long, String>? {
        val match = Regex("""^(\d+)\s+(.+)$""").find(line.trim()) ?: return null
        val kb = match.groupValues[1].toLongOrNull() ?: return null
        val p = match.groupValues[2].trim()
        return kb to p
    }

    val totalLines = sections["TOTAL"].orEmpty()
    val totalParsed = totalLines.firstNotNullOfOrNull { parseDuLine(it) }
    if (totalParsed == null) {
        val fallbackErr = totalLines.joinToString("\n").ifBlank { raw.trim().ifBlank { "Unable to read disk usage." } }
        return QuickPathUsageResult.Error(fallbackErr)
    }

    val totalKb = totalParsed.first
    val targetCanonical = resolvedPath.trimEnd('/').ifEmpty { "/" }
    val children = sections["CHILDREN"].orEmpty()
        .mapNotNull { parseDuLine(it) }
        .filter { (_, p) ->
            val clean = p.trimEnd('/').ifEmpty { "/" }
            clean != targetCanonical && clean != "." && clean != totalParsed.second.trimEnd('/').ifEmpty { "/" }
        }
        .map { (kb, p) ->
            val clean = p.trimEnd('/')
            val name = clean.substringAfterLast('/').ifBlank { clean }
            QuickPathUsageEntry(
                path = p,
                name = name,
                sizeKb = kb,
            )
        }
        .sortedByDescending { it.sizeKb }

    return QuickPathUsageResult.Success(
        targetPath = resolvedPath,
        isDirectory = isDir,
        totalKb = totalKb,
        children = children,
    )
}

internal fun buildBrowseDirCommand(path: String): String {
    val target = resolveSshPath(path)
    return "TARGET=$target; " +
        "if [ -d \"\$TARGET\" ]; then cd \"\$TARGET\" 2>/dev/null && echo \"===PWD===\" && pwd && echo \"===LS===\" && ls -1Ap 2>/dev/null | head -n 120; " +
        "else echo \"===ERR===\"; echo \"Not a directory: \$TARGET\"; fi"
}

internal fun parseBrowseDir(raw: String): QuickBrowseResult {
    val sections = parseSections(raw, trimLines = false)

    val err = sections["ERR"].orEmpty()
    if (err.isNotEmpty()) {
        return QuickBrowseResult(currentPath = "", entries = emptyList(), error = err.joinToString("\n"))
    }

    val pwd = sections["PWD"].orEmpty().firstOrNull()?.trim().orEmpty()
    val entries = sections["LS"].orEmpty()
        .mapNotNull { rawName ->
            val trimmed = rawName.trim()
            if (trimmed.isEmpty() || trimmed == "./" || trimmed == "../") return@mapNotNull null
            val isDir = trimmed.endsWith("/")
            val name = if (isDir) trimmed.dropLast(1) else trimmed
            if (name.isEmpty()) return@mapNotNull null
            QuickBrowseEntry(name = name, isDirectory = isDir)
        }
        .sortedWith(compareByDescending<QuickBrowseEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })

    return QuickBrowseResult(currentPath = pwd, entries = entries)
}

private data class DockerStatsRow(
    val cpuPercent: String,
    val memUsage: String,
    val memPercent: String,
    val netIo: String,
    val blockIo: String,
    val pids: String,
)

internal fun parseDocker(raw: String): QuickDockerResult {
    val rawLines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (rawLines.isEmpty() || (rawLines.size == 1 && rawLines[0] == "(no output)")) {
        return QuickDockerResult.Containers(emptyList())
    }

    val hasSections = rawLines.any { it == "===PS===" || it == "===STATS===" }
    val psLines: List<String>
    val statsMap = mutableMapOf<String, DockerStatsRow>()

    if (hasSections) {
        val sections = mutableMapOf<String, MutableList<String>>()
        var current = ""
        for (line in rawLines) {
            if (line == "===PS===" || line == "===STATS===") {
                current = line.removeSurrounding("===")
                sections.getOrPut(current) { mutableListOf() }
            } else {
                sections.getOrPut(current) { mutableListOf() }.add(line)
            }
        }
        psLines = sections["PS"].orEmpty()
        for (statLine in sections["STATS"].orEmpty()) {
            val cols = statLine.split('\t')
            if (cols.size >= 7) {
                val stats = DockerStatsRow(
                    cpuPercent = cols[1].trim(),
                    memUsage = cols[2].trim(),
                    memPercent = cols[3].trim(),
                    netIo = cols[4].trim(),
                    blockIo = cols[5].trim(),
                    pids = cols[6].trim(),
                )
                statsMap[cols[0].trim()] = stats
            }
        }
    } else {
        psLines = rawLines
    }

    if (psLines.isEmpty() || (psLines.size == 1 && psLines[0] == "(no output)")) {
        return QuickDockerResult.Containers(emptyList())
    }

    val containers = mutableListOf<QuickDockerContainer>()
    for (line in psLines) {
        val cols = line.split('\t')
        if (cols.size >= 4) {
            val name = cols[0].trim()
            val ports = cols.getOrNull(4).orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val diskSize = cols.getOrNull(5).orEmpty().trim()
            val id = cols.getOrNull(6).orEmpty().trim()
            val stats = statsMap[name] ?: statsMap[name.removePrefix("/")]
            containers += QuickDockerContainer(
                name = name,
                image = cols[1].trim(),
                status = cols[2].trim(),
                state = cols[3].trim(),
                ports = ports,
                id = id,
                diskSize = diskSize,
                cpuPercent = stats?.cpuPercent.orEmpty(),
                memUsage = stats?.memUsage.orEmpty(),
                memPercent = stats?.memPercent.orEmpty(),
                netIo = stats?.netIo.orEmpty(),
                blockIo = stats?.blockIo.orEmpty(),
                pids = stats?.pids.orEmpty(),
            )
        } else {
            return QuickDockerResult.Error(psLines.joinToString("\n"))
        }
    }
    return QuickDockerResult.Containers(
        containers.sortedWith(
            compareByDescending<QuickDockerContainer> { it.state.equals("running", ignoreCase = true) }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    )
}

internal fun parseServices(raw: String): QuickServicesResult {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return QuickServicesResult.Services(emptyList())

    val isSystemctl = lines.firstOrNull() == "===SYSTEMCTL==="
    val isService = lines.firstOrNull() == "===SERVICE==="
    val body = if (isSystemctl || isService) lines.drop(1) else lines

    if (body.isEmpty() || (body.size == 1 && body[0] == "(no output)")) {
        return QuickServicesResult.Services(emptyList())
    }

    if (isSystemctl) {
        if (body.any { it.contains("not been booted with systemd", ignoreCase = true) || it.contains("Failed to", ignoreCase = true) }) {
            return QuickServicesResult.Error(body.joinToString("\n"))
        }
        val items = body.mapNotNull { line ->
            val cols = line.split(Regex("\\s+"), limit = 5)
            if (cols.size < 4) return@mapNotNull null
            val unit = cols[0].removeSuffix(".service")
            val active = cols[2]
            val sub = cols[3]
            val desc = cols.getOrNull(4).orEmpty()
            val failed = active.equals("failed", ignoreCase = true) || sub.equals("failed", ignoreCase = true)
            val running = sub.equals("running", ignoreCase = true) || active.equals("active", ignoreCase = true)
            QuickServiceEntry(
                name = unit,
                status = if (failed) "failed" else sub,
                isFailed = failed,
                isRunning = running && !failed,
                description = desc,
            )
        }
        return QuickServicesResult.Services(
            items.sortedWith(compareByDescending<QuickServiceEntry> { it.isFailed }.thenBy { it.name })
        )
    }

    val items = body.mapNotNull { line ->
        val match = Regex("""^\[\s*([+\-?])\s*]\s+(.+)$""").find(line) ?: return@mapNotNull null
        val symbol = match.groupValues[1]
        val name = match.groupValues[2].trim()
        QuickServiceEntry(
            name = name,
            status = when (symbol) {
                "+" -> "running"
                "-" -> "stopped"
                else -> "unknown"
            },
            isFailed = symbol == "-",
            isRunning = symbol == "+",
        )
    }
    return if (items.isNotEmpty()) {
        QuickServicesResult.Services(items)
    } else {
        QuickServicesResult.Error(body.joinToString("\n"))
    }
}

internal fun parseTopCpu(raw: String): List<QuickProcessEntry> {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size <= 1) return emptyList()
    return lines.drop(1).mapNotNull { line ->
        val cols = line.split(Regex("\\s+"), limit = 11)
        if (cols.size < 11) return@mapNotNull null
        val cmd = cols[10].trim()
        val firstToken = cmd.substringBefore(' ')
        val shortName = firstToken.substringAfterLast('/').ifBlank { firstToken }
        QuickProcessEntry(
            user = cols[0],
            pid = cols[1],
            cpuPercent = cols[2].toFloatOrNull() ?: 0f,
            memPercent = cols[3].toFloatOrNull() ?: 0f,
            rssKb = cols[5].toLongOrNull() ?: 0L,
            stat = cols[7],
            shortName = shortName,
            command = cmd,
        )
    }
}

internal fun parsePorts(raw: String): List<QuickPortEntry> {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return emptyList()
    val result = mutableListOf<QuickPortEntry>()
    for (line in lines) {
        if (line.startsWith("Netid", ignoreCase = true) ||
            line.startsWith("Proto", ignoreCase = true) ||
            line.startsWith("Active ", ignoreCase = true)
        ) {
            continue
        }
        val cols = line.split(Regex("\\s+"))
        if (cols.size < 5) continue
        val proto = cols[0].uppercase(Locale.US)
        if (!proto.startsWith("TCP") && !proto.startsWith("UDP")) continue

        val isNetstat = proto == "TCP" || proto == "TCP6" || proto == "UDP" || proto == "UDP6"
        val localCol: String
        val stateCol: String
        val procCol: String
        if (isNetstat && cols.size >= 6 && cols[3].contains(':')) {
            // netstat -tulpn: Proto Recv-Q Send-Q Local Foreign State PID/Program
            localCol = cols[3]
            stateCol = if (proto.startsWith("UDP")) "UNCONN" else cols.getOrNull(5).orEmpty()
            procCol = cols.drop(6).joinToString(" ")
        } else {
            // ss -tulpn: Netid State Recv-Q Send-Q Local Peer Process
            stateCol = cols[1]
            localCol = cols[4]
            procCol = cols.drop(6).joinToString(" ")
        }

        val lastColon = localCol.lastIndexOf(':')
        val addr = if (lastColon > 0) localCol.substring(0, lastColon) else localCol
        val port = if (lastColon >= 0) localCol.substring(lastColon + 1) else ""

        val ssProcMatch = Regex("""users:\(\("([^"]+)",pid=(\d+)""").find(procCol)
        val processLabel = when {
            ssProcMatch != null -> "${ssProcMatch.groupValues[1]} (PID ${ssProcMatch.groupValues[2]})"
            procCol.isNotBlank() && procCol != "-" -> procCol
            else -> ""
        }

        result += QuickPortEntry(
            protocol = proto,
            state = stateCol,
            address = addr,
            port = port,
            process = processLabel,
        )
    }
    return result.sortedBy { it.port.toIntOrNull() ?: Int.MAX_VALUE }
}

// ---------------------------------------------------------------------------
// Formatting helpers
// ---------------------------------------------------------------------------

internal enum class DiskCleanupAction(
    val label: String,
    val confirmTitle: String,
    val confirmMessage: String,
) {
    TEMP_FILES(
        label = "Temp Files (/tmp)",
        confirmTitle = "Clean temporary files?",
        confirmMessage = "Removes regular files in /tmp older than 24 hours and runs `sudo apt autoremove`.",
    ),
    USER_CACHE(
        label = "Cache Cleanup",
        confirmTitle = "Clean cache?",
        confirmMessage = "Removes cached files in ~/.cache older than 7 days and runs `sudo apt autoclean`.",
    ),
    PACKAGE_CACHE(
        label = "Package Cache",
        confirmTitle = "Clean package cache?",
        confirmMessage = "Clears apt/dnf/yum/apk/pacman downloaded package caches (uses root or passwordless sudo).",
    ),
    OLD_LOGS(
        label = "Old Logs",
        confirmTitle = "Clean old logs?",
        confirmMessage = "Vacuums systemd journal logs older than 7 days and removes rotated *.gz/*.old logs (uses root or passwordless sudo).",
    ),
}

internal fun buildDiskCleanupCommand(action: DiskCleanupAction): String {
    val sudoPrefix = "RUN=''; [ \"\$(id -u)\" -eq 0 ] || { command -v sudo >/dev/null 2>&1 && RUN='sudo -n'; }; "
    val body = when (action) {
        DiskCleanupAction.TEMP_FILES ->
            sudoPrefix +
                "(find /tmp -type f -mtime +1 -delete 2>&1 || true); " +
                "if command -v apt >/dev/null 2>&1; then \$RUN apt autoremove -y 2>&1; fi"
        DiskCleanupAction.USER_CACHE ->
            sudoPrefix +
                "(if [ -d \"\$HOME/.cache\" ]; then find \"\$HOME/.cache\" -mindepth 1 -mtime +7 -delete 2>&1; fi || true); " +
                "if command -v apt >/dev/null 2>&1; then \$RUN apt autoclean 2>&1; fi"
        DiskCleanupAction.PACKAGE_CACHE ->
            sudoPrefix +
                "if command -v apt-get >/dev/null 2>&1; then \$RUN apt-get clean 2>&1; " +
                "elif command -v dnf >/dev/null 2>&1; then \$RUN dnf clean all 2>&1; " +
                "elif command -v yum >/dev/null 2>&1; then \$RUN yum clean all 2>&1; " +
                "elif command -v apk >/dev/null 2>&1; then \$RUN apk cache clean 2>&1; " +
                "elif command -v pacman >/dev/null 2>&1; then \$RUN pacman -Sc --noconfirm 2>&1; " +
                "else echo \"No supported package manager found\"; fi"
        DiskCleanupAction.OLD_LOGS ->
            sudoPrefix +
                "(command -v journalctl >/dev/null 2>&1 && \$RUN journalctl --vacuum-time=7d 2>&1 || true); " +
                "\$RUN find /var/log -type f \\( -name '*.gz' -o -name '*.old' -o -name '*.[0-9]' \\) -delete 2>&1"
    }
    return "$body; echo \"__EXIT:\$?__\""
}

internal fun buildCleanMemoryCacheCommand(): String =
    "if [ -w /proc/sys/vm/drop_caches ]; then sync && echo 3 > /proc/sys/vm/drop_caches 2>&1; " +
        "elif [ -e /proc/sys/vm/drop_caches ] && command -v sudo >/dev/null 2>&1; then sync && sudo -n sh -c 'echo 3 > /proc/sys/vm/drop_caches' 2>&1; " +
        "elif command -v purge >/dev/null 2>&1; then (purge 2>&1 || sudo -n purge 2>&1); " +
        "else echo \"Root or passwordless sudo required to drop caches\" >&2; false; fi; " +
        "echo \"__EXIT:\$?__\""

internal fun parseCommandExitResult(raw: String): Pair<Boolean, String> = parseDockerActionResult(raw)

private fun formatKb(kb: Long): String {
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    val tb = gb / 1024.0
    return when {
        tb >= 1.0 -> String.format(Locale.US, "%.1f TB", tb)
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.0f MB", mb)
        else -> "$kb KB"
    }
}

private fun formatMb(mb: Long): String {
    val gb = mb / 1024.0
    return if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb) else "$mb MB"
}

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

@Composable
fun ServerDashboardPane(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var selectedPreset by remember { mutableStateOf<QuickPreset?>(null) }
    var rawOutput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var showRaw by remember { mutableStateOf(false) }

    fun runPreset(preset: QuickPreset) {
        scope.launch {
            selectedPreset = preset
            running = true
            errorMessage = null
            val res = SshSession.execCommand(preset.command)
            res.onSuccess {
                rawOutput = it
            }.onFailure {
                errorMessage = it.message ?: "Command failed"
                rawOutput = ""
            }
            running = false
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
                Surface(
                    onClick = { if (!running) runPreset(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) QuickAccent.copy(alpha = 0.2f) else QuickChipBg,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) QuickAccent else QuickCardBorder,
                    ),
                ) {
                    Text(
                        text = preset.label,
                        color = if (isSelected) QuickAccent else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Toolbar for active preset (title, Raw toggle, Refresh)
        val active = selectedPreset
        if (active != null) {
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
                    )
                    Text(
                        text = active.description,
                        color = QuickMuted,
                        fontSize = 11.sp,
                    )
                }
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
                            )
                        }
                    }
                }

                active == null -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = QuickCardBg,
                        border = BorderStroke(1.dp, QuickCardBorder),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "Quick Server Inspector",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Tap any preset above to inspect system info, disks, Docker containers, services, CPU processes, or open ports in a structured view without disturbing your shell.",
                                color = QuickMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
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
                        QuickPreset.SERVICES -> ServicesContent(rawOutput)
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
        Text(text = label, color = QuickMuted, fontSize = 12.sp)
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
                                Text(text = msg, color = Color(0xFF22C55E), fontSize = 11.sp)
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
            title = { Text(action.confirmTitle) },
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
                Text("Browse Folder or File", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
                                    items(browseResult?.entries.orEmpty()) { item ->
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
                )
            }
            items(physical) { disk ->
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
                    )
                }
                items(virtual) { disk ->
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
                Text("Used: ${formatKb(disk.usedKb)}", color = QuickText, fontSize = 11.sp)
                Text("Avail: ${formatKb(disk.availKb)}", color = QuickMuted, fontSize = 11.sp)
                Text("Total: ${formatKb(disk.totalKb)}", color = QuickMuted, fontSize = 11.sp)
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
    return "T=\$(mktemp 2>/dev/null || echo /tmp/.caster_ps_\$\$); " +
        "docker ps -a --size --filter name=$quoted --format '{{.Names}}\\t{{.Image}}\\t{{.Status}}\\t{{.State}}\\t{{.Ports}}\\t{{.Size}}\\t{{.ID}}' >\"\$T\" 2>&1 & P=\$!; " +
        "S=\$(docker stats --no-stream --format '{{.Name}}\\t{{.CPUPerc}}\\t{{.MemUsage}}\\t{{.MemPerc}}\\t{{.NetIO}}\\t{{.BlockIO}}\\t{{.PIDs}}' $quoted 2>/dev/null); " +
        "wait \$P; echo \"===PS===\"; cat \"\$T\" 2>/dev/null; rm -f \"\$T\"; " +
        "echo \"===STATS===\"; [ -n \"\$S\" ] && printf '%s\\n' \"\$S\""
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
            title = { Text("Remove container?") },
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

    when (result) {
        is QuickDockerResult.Error -> QuickErrorCard(result.message)
        is QuickDockerResult.Containers -> {
            if (containers.isEmpty()) {
                QuickCard {
                    Text("No Docker containers found.", color = QuickMuted, fontSize = 12.sp)
                }
                return
            }
            val runningCount = containers.count { it.state.equals("running", ignoreCase = true) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge("${containers.size} total", QuickAccent)
                        StatusBadge("$runningCount running", Color(0xFF22C55E))
                    }
                }
                if (actionError != null) {
                    item {
                        QuickErrorCard(actionError!!)
                    }
                }
                items(containers, key = { it.name }) { container ->
                    val isUp = container.state.equals("running", ignoreCase = true)
                    val stateColor = if (isUp) Color(0xFF22C55E) else Color(0xFF94A3B8)
                    val isBusy = busyContainer == container.name
                    val isRefreshing = refreshingContainer == container.name
                    QuickCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(stateColor),
                                    )
                                    Text(
                                        text = container.name,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (container.id.isNotBlank()) {
                                        StatusBadge(container.id.take(12), QuickMuted)
                                    }
                                    StatusBadge(container.state.ifBlank { "unknown" }, stateColor)
                                    if (isRefreshing) {
                                        CircularProgressIndicator(
                                            color = QuickAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        IconButton(
                                            onClick = { refreshSingleContainer(container.name) },
                                            enabled = refreshingContainer == null && busyContainer == null,
                                            modifier = Modifier.size(26.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "Refresh ${container.name}",
                                                tint = QuickMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = container.image,
                                color = QuickAccent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = container.status,
                                color = QuickMuted,
                                fontSize = 11.sp,
                            )
                            val cpuFloat = container.cpuPercent.removeSuffix("%").trim().toFloatOrNull()
                            val memFloat = container.memPercent.removeSuffix("%").trim().toFloatOrNull()
                            val hasResourceMetrics = cpuFloat != null || memFloat != null ||
                                container.diskSize.isNotBlank() || container.netIo.isNotBlank() ||
                                container.blockIo.isNotBlank() || container.pids.isNotBlank()
                            if (hasResourceMetrics) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = QuickBg,
                                    border = BorderStroke(1.dp, QuickCardBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                                        if (container.diskSize.isNotBlank()) {
                                            KeyValueRow("Disk", container.diskSize)
                                        }
                                        if (container.netIo.isNotBlank()) {
                                            KeyValueRow("Net I/O", container.netIo)
                                        }
                                        if (container.blockIo.isNotBlank()) {
                                            KeyValueRow("Block I/O", container.blockIo)
                                        }
                                        if (container.pids.isNotBlank()) {
                                            KeyValueRow("PIDs", container.pids)
                                        }
                                    }
                                }
                            }
                            if (container.ports.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    container.ports.forEach { port ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = QuickChipBg,
                                        ) {
                                            Text(
                                                text = port,
                                                color = QuickText,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DockerActionChip(
                                    label = if (isBusy && busyAction == DockerAction.RESTART) "Restarting…" else "Restart",
                                    accent = QuickAccent,
                                    enabled = busyContainer == null,
                                    onClick = { performAction(container.name, DockerAction.RESTART) },
                                )
                                if (isUp) {
                                    DockerActionChip(
                                        label = if (isBusy && busyAction == DockerAction.STOP) "Stopping…" else "Stop",
                                        accent = Color(0xFFF59E0B),
                                        enabled = busyContainer == null,
                                        onClick = { performAction(container.name, DockerAction.STOP) },
                                    )
                                } else {
                                    DockerActionChip(
                                        label = if (isBusy && busyAction == DockerAction.START) "Starting…" else "Start",
                                        accent = Color(0xFF22C55E),
                                        enabled = busyContainer == null,
                                        onClick = { performAction(container.name, DockerAction.START) },
                                    )
                                }
                                DockerActionChip(
                                    label = if (isBusy && busyAction == DockerAction.REMOVE) "Removing…" else "Remove",
                                    accent = Color(0xFFEF4444),
                                    enabled = busyContainer == null,
                                    onClick = { confirmRemoveContainer = container.name },
                                )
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
            }
        }
    }
}

@Composable
private fun DockerActionChip(
    label: String,
    accent: Color,
    enabled: Boolean,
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
    ) {
        Text(
            text = label,
            color = if (enabled) accent else QuickMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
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

@Composable
private fun ServicesContent(raw: String) {
    val result = remember(raw) { parseServices(raw) }
    when (result) {
        is QuickServicesResult.Error -> QuickErrorCard(result.message)
        is QuickServicesResult.Services -> {
            if (result.items.isEmpty()) {
                QuickCard {
                    Text("No services reported.", color = QuickMuted, fontSize = 12.sp)
                }
                return
            }
            val failedCount = result.items.count { it.isFailed }
            val runningCount = result.items.count { it.isRunning }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (failedCount > 0) {
                            StatusBadge("$failedCount failed", Color(0xFFEF4444))
                        } else {
                            StatusBadge("0 failed", Color(0xFF22C55E))
                        }
                        StatusBadge("$runningCount running", QuickAccent)
                    }
                }
                items(result.items) { svc ->
                    val badgeColor = when {
                        svc.isFailed -> Color(0xFFEF4444)
                        svc.isRunning -> Color(0xFF22C55E)
                        else -> QuickMuted
                    }
                    QuickCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = svc.name,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusBadge(svc.status, badgeColor)
                            }
                            if (svc.description.isNotBlank()) {
                                Text(
                                    text = svc.description,
                                    color = QuickMuted,
                                    fontSize = 11.sp,
                                    maxLines = 2,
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
        items(processes) { proc ->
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
                        Text("User: ${proc.user}", color = QuickMuted, fontSize = 11.sp)
                        if (proc.rssKb > 0) {
                            Text("RSS: ${formatKb(proc.rssKb)}", color = QuickMuted, fontSize = 11.sp)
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
        items(ports) { entry ->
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
                            Text(entry.state, color = QuickMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}
