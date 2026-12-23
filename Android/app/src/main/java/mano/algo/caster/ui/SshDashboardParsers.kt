package mano.algo.caster.ui

import java.util.Locale
import kotlin.math.roundToInt

enum class QuickPreset(
    val label: String,
    val command: String,
    val description: String,
) {
    SYSTEM_INFO(
        label = "System Info",
        command = "echo \"===CPUSTAT===\"; if [ -r /proc/stat ]; then head -n1 /proc/stat; fi; echo \"===OS===\"; (grep -E '^PRETTY_NAME=' /etc/os-release 2>/dev/null || sw_vers 2>/dev/null); echo \"===UNAME===\"; uname -n; uname -s; uname -r; uname -m; echo \"===CPU===\"; (nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null); echo \"===UPTIME===\"; uptime 2>/dev/null; echo \"===MEM===\"; (free -m 2>/dev/null || free -h 2>/dev/null); echo \"===DISK===\"; (df -P -k 2>/dev/null || df -k 2>/dev/null); echo \"===CPUSTAT===\"; if [ -r /proc/stat ]; then (sleep 0.08 2>/dev/null || true); head -n1 /proc/stat; else top -l 1 -n 0 2>/dev/null | grep -i \"CPU usage\"; fi",
        description = "OS, overall usage, CPU, memory & disk",
    ),
    DISK_SPACE(
        label = "Disk Space",
        command = "df -P -k 2>/dev/null || df -k 2>/dev/null",
        description = "Mounted filesystems & visual folder/file usage",
    ),
    DOCKER(
        label = "Docker",
        command = "D=\$(mktemp -d 2>/dev/null || { mkdir -p /tmp/.caster_dk_\$\$ && echo /tmp/.caster_dk_\$\$; }); docker ps -a --format '{{.Names}}\\t{{.Image}}\\t{{.Status}}\\t{{.State}}\\t{{.Ports}}\\t\\t{{.ID}}' >\"\$D/ps\" 2>&1 & docker stats --no-stream --format '{{.Name}}\\t{{.CPUPerc}}\\t{{.MemUsage}}\\t{{.MemPerc}}\\t{{.NetIO}}\\t{{.BlockIO}}\\t{{.PIDs}}' >\"\$D/stats\" 2>/dev/null & for c in \$(docker ps --format '{{.Names}}' 2>/dev/null); do (echo \"---CONTAINER:\$c---\"; (docker exec -e COLUMNS=512 \"\$c\" sh -c 'top -H -b -n 1 2>/dev/null || top -b -n 1 2>/dev/null' 2>/dev/null || docker exec \"\$c\" top -H -b -n 1 2>/dev/null || docker top \"\$c\" -eo pid,user,pcpu,pmem,args 2>/dev/null || docker top \"\$c\" 2>/dev/null) | head -n 30) >\"\$D/top_\$c\" & done; wait; echo \"===PS===\"; cat \"\$D/ps\" 2>/dev/null; echo \"===STATS===\"; cat \"\$D/stats\" 2>/dev/null; echo \"===TOP===\"; cat \"\$D\"/top_* 2>/dev/null; rm -rf \"\$D\"",
        description = "Containers, top processes, CPU, memory & actions",
    ),
    DEPLOY(
        label = "Deploy",
        command = "",
        description = "Run .sh scripts & Docker Compose with optional Git stash",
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

data class QuickDockerProcess(
    val pid: String,
    val user: String = "",
    val state: String = "",
    val cpuPercent: Float = 0f,
    val memPercent: Float? = null,
    val resMem: String = "",
    val command: String,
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
    val topProcesses: List<QuickDockerProcess> = emptyList(),
)

sealed interface QuickDockerResult {
    data class Containers(val items: List<QuickDockerContainer>) : QuickDockerResult
    data class Error(val message: String) : QuickDockerResult
}

enum class DeployState {
    IDLE,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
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
            val nums = line.split(WS_REGEX).drop(1).mapNotNull { it.toLongOrNull() }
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
        val idleMatch = MAC_IDLE_REGEX.find(macLine)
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
        val loadMatch = LOAD_AVG_REGEX.find(uptimeLine)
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
        val usersMatch = USERS_REGEX.find(beforeLoad)
        if (usersMatch != null) {
            usersStr = usersMatch.groupValues[1]
        }
        val upMatch = UP_REGEX.find(beforeLoad)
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
        val cols = line.split(WS_REGEX)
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
        val match = DF_ROW_REGEX.find(trimmed)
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
        val match = DIR_SIZE_REGEX.find(line.trim()) ?: return null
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

    val hasSections = rawLines.any { it == "===PS===" || it == "===STATS===" || it == "===TOP===" }
    val psLines: List<String>
    val statsMap = mutableMapOf<String, DockerStatsRow>()
    val topMap = mutableMapOf<String, List<QuickDockerProcess>>()

    if (hasSections) {
        val sections = mutableMapOf<String, MutableList<String>>()
        var current = ""
        for (line in rawLines) {
            if (line == "===PS===" || line == "===STATS===" || line == "===TOP===") {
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
        var activeContainer: String? = null
        val containerTopLines = mutableMapOf<String, MutableList<String>>()
        for (topLine in sections["TOP"].orEmpty()) {
            if (topLine.startsWith("---CONTAINER:") && topLine.endsWith("---")) {
                activeContainer = topLine.removePrefix("---CONTAINER:").removeSuffix("---").trim()
                containerTopLines.getOrPut(activeContainer) { mutableListOf() }
            } else if (activeContainer != null) {
                containerTopLines.getOrPut(activeContainer) { mutableListOf() }.add(topLine)
            }
        }
        for ((cName, lines) in containerTopLines) {
            val parsed = parseDockerTopProcesses(lines)
            if (parsed.isNotEmpty()) {
                topMap[cName] = parsed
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
            val topProcs = topMap[name] ?: topMap[name.removePrefix("/")].orEmpty()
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
                topProcesses = topProcs,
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

internal fun parseDockerTopProcesses(lines: List<String>, maxCount: Int = 3): List<QuickDockerProcess> {
    if (lines.isEmpty()) return emptyList()
    var headerCols: List<String>? = null
    var pidIdx = -1
    var userIdx = -1
    var stateIdx = -1
    var cpuIdx = -1
    var memIdx = -1
    var resIdx = -1
    var cmdIdx = -1

    val processes = mutableListOf<QuickDockerProcess>()
    for (rawLine in lines) {
        val clean = ANSI_ESCAPE_REGEX.replace(rawLine, "").trim()
        if (clean.isEmpty()) continue
        if (headerCols == null) {
            val cols = clean.split(WS_REGEX)
            val upper = cols.map { it.uppercase(Locale.US) }
            val pIdx = upper.indexOf("PID")
            val cIdx = upper.indexOf("%CPU").takeIf { it >= 0 }
                ?: upper.indexOf("CPU%").takeIf { it >= 0 }
            val mIdx = upper.indexOf("%MEM").takeIf { it >= 0 }
                ?: upper.indexOf("%VSZ").takeIf { it >= 0 }
                ?: upper.indexOf("MEM%")
            val cmIdx = upper.indexOf("COMMAND").takeIf { it >= 0 } ?: upper.indexOf("CMD")
            if (pIdx >= 0 && cIdx != null && cmIdx >= 0) {
                headerCols = cols
                pidIdx = pIdx
                userIdx = upper.indexOf("USER")
                stateIdx = upper.indexOf("S").takeIf { it >= 0 }
                    ?: upper.indexOf("STAT").takeIf { it >= 0 }
                    ?: upper.indexOf("STATE")
                cpuIdx = cIdx
                memIdx = mIdx
                resIdx = upper.indexOf("RES").takeIf { it >= 0 }
                    ?: upper.indexOf("RSS").takeIf { it >= 0 }
                    ?: upper.indexOf("VSZ")
                cmdIdx = cmIdx
            }
            continue
        }

        val cols = clean.split(WS_REGEX, limit = headerCols.size)
        if (cols.size <= maxOf(pidIdx, cpuIdx, cmdIdx)) continue
        val pid = cols[pidIdx].trim()
        if (pid.toIntOrNull() == null) continue
        val cpu = cols[cpuIdx].removeSuffix("%").trim().toFloatOrNull() ?: 0f
        val mem = if (memIdx in cols.indices) {
            cols[memIdx].removeSuffix("%").trim().toFloatOrNull()
        } else null
        val user = if (userIdx in cols.indices) cols[userIdx].trim() else ""
        val state = if (stateIdx in cols.indices) cols[stateIdx].trim() else ""
        val res = if (resIdx in cols.indices) cols[resIdx].trim() else ""
        val command = cols[cmdIdx].trim()
        if (command.isEmpty()) continue

        processes += QuickDockerProcess(
            pid = pid,
            user = user,
            state = state,
            cpuPercent = cpu,
            memPercent = mem,
            resMem = res,
            command = command,
        )
    }

    return processes
        .sortedWith(
            compareByDescending<QuickDockerProcess> { it.cpuPercent }
                .thenByDescending { it.memPercent ?: 0f }
        )
        .take(maxCount)
}

/** Extracts a short, readable process name from a raw `top` / `docker top` command string. */
internal fun formatDockerProcessName(command: String): String {
    val trimmed = command.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.startsWith("[") && trimmed.endsWith("]")) return trimmed

    val tokens = trimmed.split(WS_REGEX).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return trimmed

    val exeToken = tokens[0].trimEnd(':')
    val exeBase = exeToken.substringAfterLast('/').ifEmpty { exeToken }

    // Keep descriptive daemon labels like "nginx: worker process"
    if (tokens[0].endsWith(":") && tokens.size > 1) {
        return "$exeBase: ${tokens.drop(1).joinToString(" ")}"
    }

    val runtimes = setOf("node", "python", "python2", "python3", "java", "ruby", "php", "perl", "bun", "deno", "dotnet", "sh", "bash", "ash")
    if (exeBase.lowercase(Locale.US) in runtimes && tokens.size > 1) {
        val target = tokens.drop(1).firstOrNull { !it.startsWith("-") && it != "sh" && it != "bash" }
        if (target != null) {
            val targetBase = target.substringAfterLast('/').ifEmpty { target }
            if (targetBase.isNotEmpty() && targetBase != exeBase) {
                return "$exeBase · $targetBase"
            }
        }
    }
    return exeBase
}

private val ANSI_ESCAPE_REGEX = Regex("""\u001B\[[0-9;?]*[A-Za-z]|\r""")
private val WS_REGEX = Regex("\\s+")
private val MAC_IDLE_REGEX = Regex("""(\d+(?:\.\d+)?)%\s*idle""", RegexOption.IGNORE_CASE)
private val LOAD_AVG_REGEX = Regex("""load averages?:\s*(.+)$""", RegexOption.IGNORE_CASE)
private val USERS_REGEX = Regex("""(\d+\s+users?)""", RegexOption.IGNORE_CASE)
private val UP_REGEX = Regex("""\bup\s+(.+?)(?:,\s*\d+\s+users?|$)""", RegexOption.IGNORE_CASE)
private val DF_ROW_REGEX = Regex("""^(\S+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)%?\s+(.+)$""")
private val DIR_SIZE_REGEX = Regex("""^(\d+)\s+(.+)$""")
private val SS_PROC_REGEX = Regex("""users:\(\("([^"]+)",pid=(\d+)""")

internal fun stripAnsiAndCarriageReturn(text: String): String =
    text.replace(ANSI_ESCAPE_REGEX, "")

internal data class DeployTarget(
    val path: String,
)

internal data class DeployScanResult(
    val homeDir: String,
    val targets: List<DeployTarget>,
)

internal data class DeployGroup(
    val groupKey: String,
    val groupName: String,
    val targets: List<DeployTarget>,
    val groupPath: String = "",
)

internal fun buildFindDeployTargetsCommand(): String =
    "echo \"===HOME===\"; printf '%s\\n' \"\$HOME\"; " +
        "echo \"===FILES===\"; " +
        "find \"\$HOME\" -maxdepth 5 " +
        "\\( -name '.*' -o -name 'node_modules' -o -name 'venv' -o -name '.venv' -o -name 'target' -o -name 'build' -o -name 'dist' \\) -prune " +
        "-o -type f -name '*.sh' -print 2>/dev/null | sort | head -n 150"

internal fun parseDeployTargets(raw: String): List<DeployTarget> =
    raw.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .mapNotNull { path ->
            val fileName = path.substringAfterLast('/').lowercase(Locale.US)
            if (fileName.endsWith(".sh")) DeployTarget(path) else null
        }

internal fun parseDeployScanResult(raw: String): DeployScanResult {
    var section = ""
    var homeDir = ""
    val fileLines = mutableListOf<String>()

    for (rawLine in raw.lines()) {
        val line = rawLine.trim()
        when (line) {
            "===HOME===" -> {
                section = "HOME"
                continue
            }
            "===FILES===" -> {
                section = "FILES"
                continue
            }
        }
        if (line.isEmpty()) continue
        when (section) {
            "HOME" -> if (homeDir.isEmpty()) homeDir = line.trimEnd('/')
            "FILES", "" -> fileLines += line
        }
    }

    return DeployScanResult(
        homeDir = homeDir,
        targets = parseDeployTargets(fileLines.joinToString("\n")),
    )
}

private val SCRIPT_SUBFOLDERS = setOf(
    "scripts", "script", "bin", "sh", "utils", "util", "tools", "tool",
    "hooks", "ci", "cd", "deploy", "deployment", "docker", "compose",
    "infra", "ops", "setup", "init", "config", "configs", "migrations",
    "env", "envs",
    "prod", "production", "staging", "stage", "dev", "development",
    "local", "test", "testing", "qa", "uat",
)

internal fun groupShTargetsByMainFolder(
    targets: List<DeployTarget>,
    homeDir: String = "",
): List<DeployGroup> {
    if (targets.isEmpty()) return emptyList()
    val normalizedHome = homeDir.trimEnd('/')

    fun normalizePath(path: String): String = when {
        normalizedHome.isNotEmpty() && path.startsWith("~/") ->
            "$normalizedHome/${path.removePrefix("~/")}"
        normalizedHome.isNotEmpty() && path == "~" -> normalizedHome
        else -> path
    }

    fun toDisplayPath(dir: String): String = when {
        normalizedHome.isNotEmpty() && dir == normalizedHome -> "~"
        normalizedHome.isNotEmpty() && dir.startsWith("$normalizedHome/") ->
            dir.removePrefix("$normalizedHome/")
        else -> dir
    }

    // Step 1: Walk up through any script/deploy/env subfolders to find each target's project dir.
    val resolvedEntries = targets.map { target ->
        val fullPath = normalizePath(target.path)
        var projectDir = fullPath.substringBeforeLast('/', "").ifEmpty { "/" }
        while (projectDir != "/" && projectDir != normalizedHome) {
            val immediateName = projectDir.substringAfterLast('/')
            val parentDir = projectDir.substringBeforeLast('/', "")
            if (
                immediateName.lowercase(Locale.US) in SCRIPT_SUBFOLDERS &&
                parentDir.isNotEmpty() &&
                parentDir != "/" &&
                parentDir != normalizedHome
            ) {
                projectDir = parentDir
            } else {
                break
            }
        }
        target to projectDir
    }

    // Step 2: Collapse nested sub-project dirs into an existing ancestor project dir (never $HOME or /).
    val distinctDirs = resolvedEntries.map { it.second }.toSet()
    fun collapseToAncestorDir(dir: String): String {
        var best = dir
        var probe = dir.substringBeforeLast('/', "")
        while (probe.isNotEmpty() && probe != "/" && probe != normalizedHome) {
            if (probe in distinctDirs) {
                best = probe
            }
            probe = probe.substringBeforeLast('/', "")
        }
        return best
    }

    // Step 3: Group strictly by resolved project directory so different folders stay separate.
    val grouped = linkedMapOf<String, MutableList<DeployTarget>>()
    for ((target, rawProjectDir) in resolvedEntries) {
        val projectDir = collapseToAncestorDir(rawProjectDir)
        grouped.getOrPut(projectDir) { mutableListOf() }.add(target)
    }

    // Step 4: Disambiguate display names when different folders share the same leaf name.
    val leafNames = grouped.keys.associateWith { dir ->
        if (normalizedHome.isNotEmpty() && dir == normalizedHome) {
            "~"
        } else {
            dir.substringAfterLast('/').ifEmpty { "/" }
        }
    }
    val leafCounts = leafNames.values.groupingBy { it.lowercase(Locale.US) }.eachCount()

    return grouped.entries.map { (projectDir, items) ->
        val leafName = leafNames.getValue(projectDir)
        val relativePath = toDisplayPath(projectDir)
        val hasDuplicateName = (leafCounts[leafName.lowercase(Locale.US)] ?: 0) > 1
        val displayName = if (hasDuplicateName) relativePath else leafName
        DeployGroup(
            groupKey = projectDir,
            groupName = displayName,
            targets = items,
            groupPath = relativePath,
        )
    }
}

internal fun detectDeployStepIndex(output: String, gitStash: Boolean): Int {
    val lower = output.lowercase(Locale.US)
    return when {
        "healthy" in lower || "running" in lower || "done" in lower -> 4
        "starting" in lower || "started" in lower || "creating" in lower || "recreating" in lower || "up -d" in lower -> 3
        "building" in lower || "step " in lower || "=>" in lower -> 2
        "git pull" in lower || "pulling" in lower || "downloading" in lower || "fetching" in lower -> 1
        gitStash && ("git stash" in lower || "saved working directory" in lower || "no local changes" in lower) -> 0
        gitStash -> 0
        else -> 1
    }
}

internal fun quoteShellArg(arg: String): String = when {
    arg == "~" -> "\"\$HOME\""
    arg.startsWith("~/") -> {
        val rest = arg.removePrefix("~/")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
            .replace("`", "\\`")
        "\"\$HOME/$rest\""
    }
    else -> "'" + arg.replace("'", "'\\''") + "'"
}

internal fun splitDirAndFile(fullPath: String): Pair<String, String> {
    val normalized = fullPath.trim()
    val lastSlash = normalized.lastIndexOf('/')
    val dir = when {
        lastSlash > 0 -> normalized.substring(0, lastSlash)
        lastSlash == 0 -> "/"
        else -> "."
    }
    val fileName = if (lastSlash >= 0) normalized.substring(lastSlash + 1) else normalized
    return dir to fileName
}

private const val GIT_STASH_PREFIX =
    "if command -v git >/dev/null 2>&1 && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then " +
        "echo \"=== Git Stash ===\"; git stash push -u -m \"caster-deploy\"; fi && "

internal fun buildRunShScriptCommand(fullScriptPath: String, gitStash: Boolean = false): String {
    val (dir, fileName) = splitDirAndFile(fullScriptPath)
    val quotedDir = quoteShellArg(dir)
    val quotedFile = "'" + fileName.replace("'", "'\\''") + "'"
    val stashPart = if (gitStash) GIT_STASH_PREFIX else ""
    return "if [ ! -d $quotedDir ]; then echo \"Directory not found: $dir\" >&2; exit 1; fi; " +
        "cd $quotedDir && " +
        "if [ ! -f $quotedFile ]; then echo \"Script not found: $fileName\" >&2; exit 1; fi; " +
        stashPart +
        "if [ -x $quotedFile ]; then ./$quotedFile; else bash $quotedFile; fi"
}

internal fun detectDeployStage(output: String): String {
    val lastLine = output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
    if (lastLine.isEmpty()) return "Starting deployment…"
    val lower = lastLine.lowercase(Locale.US)
    return when {
        "git stash" in lower || "saved working directory" in lower || "no local changes" in lower -> "Stashing local git changes…"
        "git pull" in lower || "fetching" in lower || "updating" in lower -> "Updating source…"
        "pulling" in lower || "downloading" in lower -> "Pulling Docker images…"
        "building" in lower || "step " in lower || "=>" in lower -> "Building Docker image…"
        "recreating" in lower || "creating" in lower -> "Creating containers…"
        "starting" in lower || "started" in lower || "up -d" in lower -> "Starting containers…"
        "healthy" in lower || "running" in lower || "done" in lower -> "Finalizing containers…"
        else -> lastLine.take(64)
    }
}

internal fun parseTopCpu(raw: String): List<QuickProcessEntry> {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size <= 1) return emptyList()
    return lines.drop(1).mapNotNull { line ->
        val cols = line.split(WS_REGEX, limit = 11)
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
        val cols = line.split(WS_REGEX)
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

        val ssProcMatch = SS_PROC_REGEX.find(procCol)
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

internal fun formatKb(kb: Long): String {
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

internal fun formatMb(mb: Long): String {
    val gb = mb / 1024.0
    return if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb) else "$mb MB"
}

