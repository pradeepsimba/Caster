package mano.algo.caster.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SshQuickDashboardTest {

    @Test
    fun parseSystemInfo_extractsHostUptimeAndMemory() {
        val sample = """
            ===OS===
            PRETTY_NAME="Ubuntu 24.04.1 LTS"
            ===UNAME===
            prod-box
            Linux
            6.8.0-45-generic
            x86_64
            ===CPU===
            8
            ===CPUSTAT===
            cpu  1000 0 500 8000 500 0 0 0 0 0
            cpu  1100 0 550 8800 550 0 0 0 0 0
            ===UPTIME===
             17:30:01 up 12 days,  4:15,  2 users,  load average: 0.42, 0.55, 0.61
            ===MEM===
                           total        used        free      shared  buff/cache   available
            Mem:           16000        6400        3200         120        6400        9200
            Swap:           2048         256        1792
        """.trimIndent()

        val info = parseSystemInfo(sample)
        assertEquals("prod-box", info.hostname)
        assertEquals("Ubuntu 24.04.1 LTS", info.osName)
        assertEquals("Linux 6.8.0-45-generic", info.kernel)
        assertEquals("x86_64", info.arch)
        assertEquals("8", info.cpuCores)
        assertEquals(15.0f, info.cpuUsagePercent ?: -1f, 0.01f)
        assertEquals("12 days,  4:15", info.uptime)
        assertEquals("2 users", info.users)
        assertEquals(listOf("0.42", "0.55", "0.61"), info.loadAverages)
        assertEquals(16000L, info.memTotalMb)
        assertEquals(6400L, info.memUsedMb)
        assertEquals(9200L, info.memAvailMb)
        assertEquals(2048L, info.swapTotalMb)
        assertEquals(256L, info.swapUsedMb)
    }

    @Test
    fun parseDiskSpace_handlesMountSpacesAndVirtualSorting() {
        val sample = """
            Filesystem     1024-blocks      Used Available Capacity Mounted on
            tmpfs              1638400      1200   1637200       1% /run
            /dev/nvme0n1p2   102400000  51200000  51200000      50% /
            /dev/sda1        204800000 184320000  20480000      90% /mnt/my drive
        """.trimIndent()

        val entries = parseDiskSpace(sample)
        assertEquals(3, entries.size)
        // Physical disks sorted first
        assertFalse(entries[0].isVirtual)
        assertEquals("/", entries[0].mountPoint)
        assertEquals(50, entries[0].usedPercent)

        assertFalse(entries[1].isVirtual)
        assertEquals("/mnt/my drive", entries[1].mountPoint)
        assertEquals(90, entries[1].usedPercent)

        assertTrue(entries[2].isVirtual)
        assertEquals("/run", entries[2].mountPoint)
    }

    @Test
    fun parseDocker_parsesContainersAndErrors() {
        val sample = "web\tnginx:latest\tUp 3 hours\trunning\t0.0.0.0:80->80/tcp, [::]:80->80/tcp\n" +
            "worker\tpython:3.12\tExited (0) 2 days ago\texited\t"
        val res = parseDocker(sample)
        assertTrue(res is QuickDockerResult.Containers)
        val items = (res as QuickDockerResult.Containers).items
        assertEquals(2, items.size)
        assertEquals("web", items[0].name)
        assertEquals(2, items[0].ports.size)
        assertEquals("exited", items[1].state)

        val err = parseDocker("bash: docker: command not found")
        assertTrue(err is QuickDockerResult.Error)
    }

    @Test
    fun quickPresets_replacesServicesWithDeploy() {
        val names = QuickPreset.entries.map { it.name }
        assertTrue("DEPLOY" in names)
        assertTrue("SERVICES" !in names)
    }

    @Test
    fun parseDeployTargets_keepsOnlyShScripts() {
        val raw = """
            /home/user/ProjectZ/scripts/update.sh
            /home/user/ProjectZ/scripts/update.sh
            /home/user/ProjectZ/docker-compose.yml
            /home/user/OtherApp/compose.yaml
            /home/user/notes.txt
        """.trimIndent()
        val targets = parseDeployTargets(raw)
        assertEquals(1, targets.size)
        assertEquals("/home/user/ProjectZ/scripts/update.sh", targets[0].path)
    }

    @Test
    fun parseDeployScanResult_and_groupShTargetsByMainFolder_groupsByProjectFolder() {
        val raw = """
            ===HOME===
            /home/user
            ===FILES===
            /home/user/ProjectZ/scripts/update.sh
            /home/user/ProjectZ/docker-compose.yml
            /home/user/OtherApp/scripts/deploy.sh
        """.trimIndent()

        val scan = parseDeployScanResult(raw)
        assertEquals("/home/user", scan.homeDir)
        assertEquals(2, scan.targets.size)

        val shGroups = groupShTargetsByMainFolder(scan.targets, scan.homeDir)
        assertEquals(2, shGroups.size)
        assertEquals("ProjectZ", shGroups[0].groupName)
        assertEquals(1, shGroups[0].targets.size)
        assertEquals("OtherApp", shGroups[1].groupName)
        assertEquals(1, shGroups[1].targets.size)

        val nestedShGroups = groupShTargetsByMainFolder(
            listOf(
                DeployTarget("/home/user/apps/Alpha/deploy.sh"),
                DeployTarget("/home/user/apps/Beta/scripts/update.sh"),
            ),
            "/home/user",
        )
        assertEquals(2, nestedShGroups.size)
        assertEquals("Alpha", nestedShGroups[0].groupName)
        assertEquals("Beta", nestedShGroups[1].groupName)
    }

    @Test
    fun groupShTargetsByMainFolder_keepsSeparateConfigsDistinctAndDisambiguatesNames() {
        val groups = groupShTargetsByMainFolder(
            listOf(
                DeployTarget("/home/user/init.sh"),
                DeployTarget("/home/user/apps/Caster/deploy.sh"),
                DeployTarget("/home/user/projects/Caster/scripts/prod/update.sh"),
                DeployTarget("/home/user/work/my-app/docker/build.sh"),
                DeployTarget("/home/user/backup/my_app/run.sh"),
                DeployTarget("/home/user/ProjectZ/deploy.sh"),
                DeployTarget("/home/user/ProjectZ/backend/start.sh"),
            ),
            "/home/user",
        )

        assertEquals(6, groups.size)
        assertEquals("~", groups[0].groupName)
        assertEquals(1, groups[0].targets.size)

        assertEquals("apps/Caster", groups[1].groupName)
        assertEquals("apps/Caster", groups[1].groupPath)
        assertEquals(1, groups[1].targets.size)

        assertEquals("projects/Caster", groups[2].groupName)
        assertEquals("projects/Caster", groups[2].groupPath)
        assertEquals(1, groups[2].targets.size)

        assertEquals("my-app", groups[3].groupName)
        assertEquals("work/my-app", groups[3].groupPath)
        assertEquals(1, groups[3].targets.size)

        assertEquals("my_app", groups[4].groupName)
        assertEquals("backup/my_app", groups[4].groupPath)
        assertEquals(1, groups[4].targets.size)

        assertEquals("ProjectZ", groups[5].groupName)
        assertEquals("ProjectZ", groups[5].groupPath)
        assertEquals(2, groups[5].targets.size)
    }

    @Test
    fun detectDeployStepIndex_tracksLiveDeployPhases() {
        assertEquals(0, detectDeployStepIndex("=== Git Stash ===", gitStash = true))
        assertEquals(1, detectDeployStepIndex("Pulling web...", gitStash = true))
        assertEquals(2, detectDeployStepIndex("Step 2/5 : RUN npm build", gitStash = false))
        assertEquals(3, detectDeployStepIndex("Container app Started", gitStash = false))
        assertEquals(4, detectDeployStepIndex("Container app Healthy", gitStash = false))
    }

    @Test
    fun buildRunShScriptCommand_runsScriptInItsDirectoryWithOptionalStash() {
        val cmd = buildRunShScriptCommand("/home/user/ProjectZ/scripts/update.sh", gitStash = false)
        assertTrue(cmd.contains("cd '/home/user/ProjectZ/scripts'"))
        assertTrue(cmd.contains("./'update.sh'"))
        assertTrue(!cmd.contains("git stash"))

        val stashCmd = buildRunShScriptCommand("~/Project Z/scripts/update.sh", gitStash = true)
        assertTrue(stashCmd.contains("\"\$HOME/Project Z/scripts\""))
        assertTrue(stashCmd.contains("git stash push -u"))
    }

    @Test
    fun detectDeployStage_recognizesDockerStages() {
        assertEquals("Starting deployment…", detectDeployStage(""))
        assertEquals("Pulling Docker images…", detectDeployStage("Pulling web..."))
        assertEquals("Building Docker image…", detectDeployStage("Step 3/8 : RUN npm ci"))
        assertEquals("Starting containers…", detectDeployStage("Container projectz-app Started"))
    }

    @Test
    fun stripAnsiAndCarriageReturn_cleansTerminalEscapes() {
        val dirty = "\u001B[32mBuilding...\u001B[0m\r\nDone"
        assertEquals("Building...\nDone", stripAnsiAndCarriageReturn(dirty))
    }

    @Test
    fun parseTopCpu_extractsProcessDetails() {
        val sample = """
            USER         PID %CPU %MEM    VSZ   RSS TTY      STAT START   TIME COMMAND
            root        1234 45.2  3.1 123456 65536 ?        Ssl  10:00   1:23 /usr/bin/python3 -m http.server 8080
        """.trimIndent()

        val procs = parseTopCpu(sample)
        assertEquals(1, procs.size)
        assertEquals("1234", procs[0].pid)
        assertEquals("python3", procs[0].shortName)
        assertEquals(45.2f, procs[0].cpuPercent, 0.01f)
        assertEquals("/usr/bin/python3 -m http.server 8080", procs[0].command)
    }

    @Test
    fun parsePorts_parsesSsIpv4AndIpv6() {
        val sample = """
            Netid State  Recv-Q Send-Q Local Address:Port  Peer Address:Port Process
            tcp   LISTEN 0      128          0.0.0.0:22         0.0.0.0:*     users:(("sshd",pid=912,fd=3))
            tcp   LISTEN 0      511             [::]:443           [::]:*     users:(("nginx",pid=1044,fd=7))
        """.trimIndent()

        val ports = parsePorts(sample)
        assertEquals(2, ports.size)
        assertEquals("22", ports[0].port)
        assertEquals("0.0.0.0", ports[0].address)
        assertEquals("sshd (PID 912)", ports[0].process)
        assertEquals("443", ports[1].port)
        assertEquals("[::]", ports[1].address)
    }

    @Test
    fun dockerActions_quoteAndParseExitCode() {
        assertEquals(
            "docker restart 'my-app' 2>&1; echo \"__EXIT:$?__\"",
            buildDockerActionCommand(DockerAction.RESTART, "my-app"),
        )
        assertEquals(
            "docker stop 'a'\"'\"'b' 2>&1; echo \"__EXIT:$?__\"",
            buildDockerActionCommand(DockerAction.STOP, "a'b"),
        )
        assertEquals(
            "docker rm -f 'old-box' 2>&1; echo \"__EXIT:$?__\"",
            buildDockerActionCommand(DockerAction.REMOVE, "old-box"),
        )

        val (ok, okBody) = parseDockerActionResult("my-app\n__EXIT:0__\n")
        assertTrue(ok)
        assertEquals("my-app", okBody)

        val (fail, failBody) = parseDockerActionResult("Error response from daemon: permission denied\n__EXIT:1__\n")
        assertFalse(fail)
        assertEquals("Error response from daemon: permission denied", failBody)
    }

    @Test
    fun parseSystemInfo_extractsOverallDiskUsage() {
        val sample = """
            ===OS===
            PRETTY_NAME="Debian GNU/Linux 12"
            ===UNAME===
            srv
            Linux
            6.1.0
            x86_64
            ===CPU===
            4
            ===CPUSTAT===
            cpu  100 0 100 800 0 0 0 0 0 0
            cpu  200 0 100 1700 0 0 0 0 0 0
            ===MEM===
            Mem:           8000        4000        2000         100        2000        4000
            ===DISK===
            Filesystem     1024-blocks      Used Available Capacity Mounted on
            tmpfs               500000      1000    499000       1% /run
            /dev/sda1        100000000  40000000  60000000      40% /
            /dev/sda1        100000000  40000000  60000000      40% /var/snap
            /dev/sdb1        200000000 110000000  90000000      55% /data
        """.trimIndent()

        val info = parseSystemInfo(sample)
        assertEquals(300_000_000L, info.diskTotalKb)
        assertEquals(150_000_000L, info.diskUsedKb)
        assertEquals(150_000_000L, info.diskAvailKb)
        assertEquals(50, info.diskUsedPercent)
    }

    @Test
    fun parseDocker_mergesStatsAndDiskSize() {
        val sample = """
            ===PS===
            api	node:20	Up 2 hours	running	0.0.0.0:3000->3000/tcp	18.4MB (virtual 210MB)	a1b2c3d4e5f6
            db	postgres:16	Exited (0) 1 day ago	exited		0B (virtual 420MB)	f6e5d4c3b2a1
            ===STATS===
            api	12.50%	128MiB / 2GiB	6.25%	1.2MB / 450kB	4.5MB / 1.1MB	18
        """.trimIndent()

        val res = parseDocker(sample)
        assertTrue(res is QuickDockerResult.Containers)
        val items = (res as QuickDockerResult.Containers).items
        assertEquals(2, items.size)

        val api = items[0]
        assertEquals("api", api.name)
        assertEquals("a1b2c3d4e5f6", api.id)
        assertEquals("18.4MB (virtual 210MB)", api.diskSize)
        assertEquals("12.50%", api.cpuPercent)
        assertEquals("128MiB / 2GiB", api.memUsage)
        assertEquals("6.25%", api.memPercent)
        assertEquals("1.2MB / 450kB", api.netIo)
        assertEquals("4.5MB / 1.1MB", api.blockIo)
        assertEquals("18", api.pids)

        val db = items[1]
        assertEquals("db", db.name)
        assertEquals("0B (virtual 420MB)", db.diskSize)
        assertEquals("", db.cpuPercent)

        val err = parseDocker("===PS===\nCannot connect to the Docker daemon\n===STATS===")
        assertTrue(err is QuickDockerResult.Error)
    }

    @Test
    fun parsePathUsage_handlesDirectoryFileAndErrors() {
        assertEquals("\"\$HOME\"", resolveSshPath("~"))
        assertEquals("\"\$HOME/\"'projects/app'", resolveSshPath("~/projects/app"))
        assertEquals("'/var/log'", resolveSshPath("/var/log"))

        val dirRaw = """
            ===PATH===
            /home/user
            ===TYPE===
            dir
            ===TOTAL===
            20480	/home/user
            ===CHILDREN===
            20480	/home/user
            12288	/home/user/videos
            4096	/home/user/docs
            512	/home/user/.bashrc
        """.trimIndent()

        val dirRes = parsePathUsage(dirRaw, "~")
        assertTrue(dirRes is QuickPathUsageResult.Success)
        val dir = dirRes as QuickPathUsageResult.Success
        assertEquals("/home/user", dir.targetPath)
        assertTrue(dir.isDirectory)
        assertEquals(20480L, dir.totalKb)
        assertEquals(3, dir.children.size)
        assertEquals("videos", dir.children[0].name)
        assertEquals(12288L, dir.children[0].sizeKb)

        val errRes = parsePathUsage("===ERR===\nPath not found: /nope", "/nope")
        assertTrue(errRes is QuickPathUsageResult.Error)
    }

    @Test
    fun parseBrowseDir_sortsDirectoriesBeforeFiles() {
        val raw = """
            ===PWD===
            /home/user
            ===LS===
            notes.txt
            projects/
            .bashrc
            Documents/
        """.trimIndent()

        val res = parseBrowseDir(raw)
        assertEquals("/home/user", res.currentPath)
        assertEquals(4, res.entries.size)
        assertTrue(res.entries[0].isDirectory)
        assertEquals("Documents", res.entries[0].name)
        assertTrue(res.entries[1].isDirectory)
        assertEquals("projects", res.entries[1].name)
        assertFalse(res.entries[2].isDirectory)
        assertEquals(".bashrc", res.entries[2].name)
        assertFalse(res.entries[3].isDirectory)
        assertEquals("notes.txt", res.entries[3].name)
    }

    @Test
    fun cleanupCommands_includeExitMarkerAndParseResult() {
        val tmpCmd = buildDiskCleanupCommand(DiskCleanupAction.TEMP_FILES)
        assertTrue(tmpCmd.contains("/tmp"))
        assertTrue(tmpCmd.contains("apt autoremove -y"))
        assertTrue(tmpCmd.contains("__EXIT:\$?__"))

        val cacheCmd = buildDiskCleanupCommand(DiskCleanupAction.USER_CACHE)
        assertTrue(cacheCmd.contains(".cache"))
        assertTrue(cacheCmd.contains("apt autoclean"))
        assertTrue(cacheCmd.contains("__EXIT:\$?__"))

        val pkgCmd = buildDiskCleanupCommand(DiskCleanupAction.PACKAGE_CACHE)
        assertTrue(pkgCmd.contains("apt-get clean"))
        assertTrue(pkgCmd.contains("__EXIT:\$?__"))

        val memCmd = buildCleanMemoryCacheCommand()
        assertTrue(memCmd.contains("/proc/sys/vm/drop_caches"))
        assertTrue(memCmd.contains("__EXIT:\$?__"))

        val (ok, body) = parseCommandExitResult("\n__EXIT:0__\n")
        assertTrue(ok)
        assertEquals("", body)

        val (fail, failBody) = parseCommandExitResult("Permission denied\n__EXIT:1__\n")
        assertFalse(fail)
        assertEquals("Permission denied", failBody)
    }

    @Test
    fun singleDockerRefreshCommand_targetsNamedContainer() {
        val cmd = buildSingleDockerRefreshCommand("my-api")
        assertTrue(cmd.contains("--filter name='my-api'"))
        assertTrue(cmd.contains("docker stats --no-stream"))
        assertTrue(cmd.contains("===PS==="))
        assertTrue(cmd.contains("===STATS==="))
        assertTrue(cmd.contains("===TOP==="))
        assertTrue(cmd.contains("top -H -b -n 1"))
    }

    @Test
    fun parseDockerTopProcesses_parsesProcpsTopAndLimitsToTop3() {
        val lines = """
            top - 10:00:00 up 1 day,  2:34,  0 users,  load average: 0.15, 0.10, 0.05
            Threads:  42 total,   1 running,  41 sleeping,   0 stopped,   0 zombie
              PID USER      PR  NI    VIRT    RES    SHR S  %CPU  %MEM     TIME+ COMMAND
              101 root      20   0  123456  12000   4000 S   2.1   1.0   0:01.00 worker-a
              102 root      20   0  223456  45678   8000 R  78.4  12.3   1:23.45 node /app/server.js --port 3000
              103 app       20   0  113456  10000   3000 S   0.5   0.8   0:00.20 idle-loop
              104 root      20   0  153456  22000   5000 S  19.0   4.5   0:10.00 ffmpeg -i input.mp4
              105 root      20   0  143456  18000   4000 S  12.5   3.2   0:05.00 python3 worker.py
              106 root      20   0  133456  15000   4000 S   8.3   2.1   0:03.00 redis-server
              107 root      20   0  103456   9000   2000 S   0.0   0.4   0:00.01 sh
        """.trimIndent().lines()

        val procs = parseDockerTopProcesses(lines)
        assertEquals(3, procs.size)
        assertEquals("102", procs[0].pid)
        assertEquals(78.4f, procs[0].cpuPercent, 0.01f)
        assertEquals(12.3f, procs[0].memPercent ?: -1f, 0.01f)
        assertEquals("R", procs[0].state)
        assertEquals("45678", procs[0].resMem)
        assertEquals("node /app/server.js --port 3000", procs[0].command)
        assertEquals("104", procs[1].pid)
        assertEquals("105", procs[2].pid)
    }

    @Test
    fun formatDockerProcessName_stripsPathsAndKeepsRuntimeTarget() {
        assertEquals("node · server.js", formatDockerProcessName("/usr/local/bin/node /app/dist/server.js --port 3000"))
        assertEquals("python3 · worker.py", formatDockerProcessName("/usr/bin/python3 -u /srv/worker.py"))
        assertEquals("redis-server", formatDockerProcessName("/usr/bin/redis-server *:6379"))
        assertEquals("nginx: worker process", formatDockerProcessName("nginx: worker process"))
        assertEquals("[kworker/0:1]", formatDockerProcessName("[kworker/0:1]"))
    }

    @Test
    fun parseDockerTopProcesses_parsesBusyboxTop() {
        val lines = """
            Mem: 3200000K used, 4750000K free, 12000K shrd, 150000K buff, 2500000K cached
            CPU:   5% usr   1% sys   0% nic  93% idle   0% io   0% irq   0% sirq
              PID  PPID USER     STAT   VSZ %VSZ CPU %CPU COMMAND
              201     1 root     S     120m   2%   0   3% nginx: worker process
              202     1 root     R     250m   6%   1  44% java -jar app.jar
        """.trimIndent().lines()

        val procs = parseDockerTopProcesses(lines)
        assertEquals(2, procs.size)
        assertEquals("202", procs[0].pid)
        assertEquals(44.0f, procs[0].cpuPercent, 0.01f)
        assertEquals(6.0f, procs[0].memPercent ?: -1f, 0.01f)
        assertEquals("R", procs[0].state)
        assertEquals("250m", procs[0].resMem)
        assertEquals("java -jar app.jar", procs[0].command)
    }

    @Test
    fun parseDocker_attachesTopProcessesPerContainer() {
        val raw = """
            ===PS===
            ProjectZ	node:20	Up 2 hours	running	0.0.0.0:3000->3000/tcp	12MB	abc123def456
            ===STATS===
            ProjectZ	45.2%	256MiB / 2GiB	12.5%	1.2MB / 800kB	0B / 0B	14
            ===TOP===
            ---CONTAINER:ProjectZ---
              PID USER      PR  NI    VIRT    RES    SHR S  %CPU  %MEM     TIME+ COMMAND
               12 root      20   0  500000 120000  20000 R  41.0   6.0   1:10.00 node index.js
               19 root      20   0  100000  20000   5000 S   4.2   1.0   0:05.00 libuv-worker
        """.trimIndent()

        val res = parseDocker(raw)
        assertTrue(res is QuickDockerResult.Containers)
        val items = (res as QuickDockerResult.Containers).items
        assertEquals(1, items.size)
        assertEquals("ProjectZ", items[0].name)
        assertEquals("45.2%", items[0].cpuPercent)
        assertEquals(2, items[0].topProcesses.size)
        assertEquals("node index.js", items[0].topProcesses[0].command)
    }
}
