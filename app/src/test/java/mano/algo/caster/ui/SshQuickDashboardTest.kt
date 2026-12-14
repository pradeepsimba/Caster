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
    fun parseServices_parsesSystemctlWithFailedFirst() {
        val sample = """
            ===SYSTEMCTL===
            ssh.service loaded active running OpenBSD Secure Shell server
            nginx.service loaded failed failed A high performance web server
        """.trimIndent()

        val res = parseServices(sample)
        assertTrue(res is QuickServicesResult.Services)
        val items = (res as QuickServicesResult.Services).items
        assertEquals(2, items.size)
        assertEquals("nginx", items[0].name)
        assertTrue(items[0].isFailed)
        assertEquals("ssh", items[1].name)
        assertTrue(items[1].isRunning)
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
    }
}
