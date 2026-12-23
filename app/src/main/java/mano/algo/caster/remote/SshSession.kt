package mano.algo.caster.remote

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mano.algo.caster.CrashLog
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.Properties

/** Remote file or directory entry returned by SFTP. */
data class SftpEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val permissions: String,
)

/** Result of a streamed SSH command execution, including exit code and full output. */
data class ExecStreamResult(
    val exitCode: Int,
    val output: String,
)

/**
 * Process-wide SSH + SFTP session manager using JSch.
 * Supports password, keyboard-interactive, and `.pem` / OpenSSH private keys (including AWS EC2).
 */
object SshSession {
    sealed class State {
        data object Idle : State()
        data class Connecting(val profile: ConnectionProfile) : State()
        data class Connected(val profile: ConnectionProfile) : State()
        data class Failed(val profile: ConnectionProfile, val reason: String) : State()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val sftpMutex = Mutex()
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val buffer = TerminalBuffer(cols = 80, rows = 28)
    private val _terminal = MutableStateFlow(buffer.snapshot())
    val terminal: StateFlow<TerminalBuffer.Snapshot> = _terminal.asStateFlow()

    private val _sftpPath = MutableStateFlow(".")
    val sftpPath: StateFlow<String> = _sftpPath.asStateFlow()

    private val _sftpEntries = MutableStateFlow<List<SftpEntry>>(emptyList())
    val sftpEntries: StateFlow<List<SftpEntry>> = _sftpEntries.asStateFlow()

    private val _sftpBusy = MutableStateFlow(false)
    val sftpBusy: StateFlow<Boolean> = _sftpBusy.asStateFlow()

    private val _sftpError = MutableStateFlow<String?>(null)
    val sftpError: StateFlow<String?> = _sftpError.asStateFlow()

    private var generation = 0L
    private var jschSession: Session? = null
    private var activeJumpSession: Session? = null
    private var shellChannel: ChannelShell? = null
    private var shellOut: OutputStream? = null
    private var sftpChannel: ChannelSftp? = null
    private var readerJob: Job? = null

    fun connect(profile: ConnectionProfile) {
        val mine = synchronized(this) {
            closeInternal()
            buffer.clearAll()
            _terminal.value = buffer.snapshot()
            _sftpEntries.value = emptyList()
            _sftpError.value = null
            _sftpBusy.value = false
            _sftpPath.value = "."
            ++generation
        }

        val effectiveUser = profile.username.trim().ifBlank { "ubuntu" }
        val normalizedProfile = profile.copy(
            host = profile.host.trim(),
            username = effectiveUser,
        )
        _state.value = State.Connecting(normalizedProfile)
        ConnectionStore.appContext?.let {
            CrashLog.note(it, "SSH connecting to $effectiveUser@${normalizedProfile.host}:${normalizedProfile.port}")
        }

        scope.launch {
            // Held here until published, so a failed or overtaken attempt can close what it opened.
            var opened: Session? = null
            var jump: Session? = null
            try {
                if (normalizedProfile.host.isEmpty()) error("Host cannot be empty.")

                val jsch = JSch()
                ConnectionStore.appContext?.let { ctx ->
                    SshKnownHosts.clearMismatch()
                    jsch.hostKeyRepository = SshKnownHosts.repository(ctx)
                }
                if (normalizedProfile.authMethod == AuthMethod.PRIVATE_KEY) {
                    val pem = normalizedProfile.privateKeyPem.replace("\r\n", "\n").trim()
                    if (pem.isEmpty()) error("No private key (.pem) provided for this profile.")
                    val pass = normalizedProfile.passphrase.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
                    jsch.addIdentity(normalizedProfile.id, pem.toByteArray(Charsets.UTF_8), null, pass)
                }

                val ctxJump = ConnectionStore.appContext?.let { SshProxyJump.getForProfile(it, normalizedProfile.id) }
                val (connectHost, connectPort) = if (ctxJump != null) {
                    val (tunnel, localPort) = openProxyJumpTunnel(
                        jsch = jsch,
                        jumpSpec = ctxJump,
                        jumpPassword = normalizedProfile.password,
                        targetHost = normalizedProfile.host,
                        targetPort = normalizedProfile.port,
                    )
                    jump = tunnel
                    "127.0.0.1" to localPort
                } else {
                    normalizedProfile.host to normalizedProfile.port
                }
                val session = jsch.getSession(effectiveUser, connectHost, connectPort)
                opened = session
                // Through a jump host the address is a local tunnel: check the real server's host key, not 127.0.0.1's.
                if (ctxJump != null) {
                    session.setHostKeyAlias(SshKnownHosts.hostKeyId(normalizedProfile.host, normalizedProfile.port))
                }
                if (normalizedProfile.authMethod == AuthMethod.PASSWORD) {
                    session.setPassword(normalizedProfile.password.toByteArray(Charsets.UTF_8))
                }
                session.userInfo = SshUserInfo(
                    password = normalizedProfile.password,
                    passphrase = normalizedProfile.passphrase,
                )
                val authOrder = if (normalizedProfile.authMethod == AuthMethod.PRIVATE_KEY) {
                    "publickey"
                } else {
                    "password,keyboard-interactive"
                }
                val config = Properties().apply {
                    put("StrictHostKeyChecking", if (ConnectionStore.appContext != null) "yes" else "no")
                    put("PreferredAuthentications", authOrder)
                    put("GSSAPIAuthentication", "no")
                    put("compression.s2c", "none")
                    put("compression.c2s", "none")
                }
                session.setConfig(config)
                session.setServerAliveInterval(30_000)
                session.setServerAliveCountMax(3)
                session.connect(10_000)

                val shell = session.openChannel("shell") as ChannelShell
                val (ptyCols, ptyRows) = synchronized(this@SshSession) { buffer.cols to buffer.rows }
                shell.setPtyType("xterm-256color", ptyCols, ptyRows, 0, 0)
                val inStream = shell.inputStream
                val outStream = shell.outputStream
                shell.connect(5_000)

                synchronized(this@SshSession) {
                    if (mine != generation) {
                        runCatching { shell.disconnect() }
                        runCatching { session.disconnect() }
                        runCatching { jump?.disconnect() }
                        return@launch
                    }
                    jschSession = session
                    activeJumpSession = jump
                    shellChannel = shell
                    shellOut = outStream
                }

                ConnectionStore.markConnected(normalizedProfile.id)
                _state.value = State.Connected(normalizedProfile)
                ConnectionStore.appContext?.let {
                    CrashLog.note(it, "SSH connected to ${normalizedProfile.host}:${normalizedProfile.port}")
                }
                startReader(mine, inStream, shell, normalizedProfile)
            } catch (e: Throwable) {
                runCatching { opened?.disconnect() }
                runCatching { jump?.disconnect() }
                if (mine != generation) return@launch
                val mismatch = SshKnownHosts.lastMismatch
                val msg = if (mismatch != null) {
                    "Host key changed for ${mismatch.host}! New: ${mismatch.sha256Fingerprint} (was ${mismatch.previousFingerprint ?: "unknown"}). If you changed the server on purpose, trust the new key below."
                } else {
                    e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                }
                ConnectionStore.appContext?.let { CrashLog.note(it, "SSH failed: $msg") }
                synchronized(this@SshSession) { closeInternal() }
                _state.value = State.Failed(normalizedProfile, msg)
            }
        }
    }

    /** Forgets the stored host key for [profile] (the server's key changed on purpose) and reconnects, trusting the new one. */
    fun trustNewHostKey(profile: ConnectionProfile) {
        ConnectionStore.appContext?.let { SshKnownHosts.removeHost(it, profile.host.trim(), profile.port) }
        connect(profile)
    }

    /**
     * Opens an SSH ProxyJump (bastion) tunnel via [jumpSpec] to [targetHost]:[targetPort].
     * Returns the connected jump [Session] and the loopback port bound for the target connection.
     */
    fun openProxyJumpTunnel(
        jsch: JSch,
        jumpSpec: JumpHostSpec,
        jumpPassword: String,
        targetHost: String,
        targetPort: Int,
        timeoutMs: Int = 10_000,
    ): Pair<Session, Int> {
        val jumpUser = jumpSpec.username.ifBlank { "root" }
        val jumpSession = jsch.getSession(jumpUser, jumpSpec.host, jumpSpec.port)
        if (jumpPassword.isNotEmpty()) {
            jumpSession.setPassword(jumpPassword.toByteArray(Charsets.UTF_8))
        }
        jumpSession.userInfo = SshUserInfo(password = jumpPassword, passphrase = "")
        jumpSession.setConfig(
            Properties().apply {
                put("StrictHostKeyChecking", if (ConnectionStore.appContext != null) "yes" else "no")
                put("GSSAPIAuthentication", "no")
            },
        )
        jumpSession.connect(timeoutMs)
        val localPort = try {
            jumpSession.setPortForwardingL(0, targetHost, targetPort)
        } catch (e: Throwable) {
            jumpSession.disconnect()
            throw e
        }
        return jumpSession to localPort
    }

    private fun startReader(
        mine: Long,
        input: InputStream,
        shell: ChannelShell,
        profile: ConnectionProfile,
    ) {
        readerJob?.cancel()
        readerJob = scope.launch {
            val reader = InputStreamReader(input, Charsets.UTF_8)
            val buf = CharArray(4096)
            try {
                while (mine == generation) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    val chunk = String(buf, 0, read)
                    buffer.append(chunk)
                    SessionLog.append(profile.id, chunk)
                    _terminal.value = buffer.snapshot()
                }
            } catch (_: Throwable) {
            } finally {
                if (mine == generation && _state.value is State.Connected) {
                    val reason = if (shell.isClosed && shell.exitStatus == 0) {
                        "Session closed (exit 0)"
                    } else {
                        "Connection closed by remote host"
                    }
                    _state.value = State.Failed(profile, reason)
                }
            }
        }
    }

    fun sendText(text: String) {
        sendBytes(text.toByteArray(Charsets.UTF_8))
    }

    fun sendBytes(bytes: ByteArray) {
        val out = synchronized(this) { shellOut } ?: return
        scope.launch(writeDispatcher) {
            runCatching {
                out.write(bytes)
                out.flush()
            }
        }
    }

    fun resizePty(cols: Int, rows: Int) {
        val targetCols = cols.coerceIn(10, 240)
        val targetRows = rows.coerceIn(4, 120)
        val shell = synchronized(this) {
            if (buffer.cols == targetCols && buffer.rows == targetRows) return
            buffer.resize(targetCols, targetRows)
            _terminal.value = buffer.snapshot()
            shellChannel
        } ?: return
        scope.launch(writeDispatcher) {
            runCatching { shell.setPtySize(targetCols, targetRows, 0, 0) }
        }
    }

    fun openSftp(path: String? = null) {
        scope.launch {
            _sftpBusy.value = true
            _sftpError.value = null
            try {
                listDirectory(path)
            } catch (e: Throwable) {
                _sftpError.value = e.message?.takeIf { it.isNotBlank() } ?: "SFTP error"
            } finally {
                _sftpBusy.value = false
            }
        }
    }

    private suspend fun listDirectory(path: String?) {
        sftpMutex.withLock {
            val sftp = ensureSftpLocked()
            val target = path ?: sftp.pwd()
            val raw = sftp.ls(target)
            val entries = raw.mapNotNull { obj ->
                val entry = obj as? ChannelSftp.LsEntry ?: return@mapNotNull null
                val name = entry.filename
                if (name == "." || name == "..") return@mapNotNull null
                val attrs = entry.attrs
                val fullPath = if (target == "/") "/$name" else "${target.trimEnd('/')}/$name"
                SftpEntry(
                    name = name,
                    path = fullPath,
                    isDir = attrs.isDir,
                    sizeBytes = attrs.size,
                    modifiedMs = attrs.mTime.toLong() * 1000L,
                    permissions = attrs.permissionsString ?: "",
                )
            }.sortedWith(compareByDescending<SftpEntry> { it.isDir }.thenBy { it.name.lowercase() })

            _sftpPath.value = target
            _sftpEntries.value = entries
        }
    }

    suspend fun downloadFile(remotePath: String, output: OutputStream): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            sftpMutex.withLock {
                val sftp = ensureSftpLocked()
                sftp.get(remotePath, output)
            }
        }
    }

    suspend fun readTextFile(remotePath: String, maxBytes: Int = 512 * 1024): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = sftpMutex.withLock {
                val sftp = ensureSftpLocked()
                val attrs = sftp.stat(remotePath)
                if (attrs.isDir) error("Cannot edit a folder.")
                if (attrs.size > maxBytes) {
                    error("File too large to edit (${attrs.size / 1024} KB). Max is ${maxBytes / 1024} KB.")
                }
                ByteArrayOutputStream(attrs.size.toInt().coerceAtLeast(256)).use { out ->
                    sftp.get(remotePath, out)
                    out.toByteArray()
                }
            }
            val probeLen = minOf(bytes.size, 4096)
            for (i in 0 until probeLen) {
                if (bytes[i] == 0.toByte()) error("Binary file cannot be edited as text.")
            }
            String(bytes, Charsets.UTF_8)
        }
    }

    suspend fun writeTextFile(remotePath: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = content.toByteArray(Charsets.UTF_8)
            sftpMutex.withLock {
                val sftp = ensureSftpLocked()
                ByteArrayInputStream(bytes).use { input ->
                    sftp.put(input, remotePath, ChannelSftp.OVERWRITE)
                }
            }
            listDirectory(_sftpPath.value)
        }
    }

    suspend fun uploadFile(input: InputStream, remotePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            sftpMutex.withLock {
                val sftp = ensureSftpLocked()
                sftp.put(input, remotePath)
            }
            listDirectory(_sftpPath.value)
        }
    }

    suspend fun mkdir(name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = name.trim()
            require(clean.isNotEmpty() && !clean.contains('/') && clean != "." && clean != "..") {
                "Invalid folder name"
            }
            sftpMutex.withLock {
                val sftp = ensureSftpLocked()
                val base = _sftpPath.value
                val target = if (base == "/") "/$clean" else "${base.trimEnd('/')}/$clean"
                sftp.mkdir(target)
            }
            listDirectory(_sftpPath.value)
        }
    }

    suspend fun deleteEntry(entry: SftpEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            sftpMutex.withLock {
                val sftp = ensureSftpLocked()
                if (entry.isDir) sftp.rmdir(entry.path) else sftp.rm(entry.path)
            }
            listDirectory(_sftpPath.value)
        }
    }

    private fun ensureSftpLocked(): ChannelSftp {
        val session = synchronized(this) { jschSession }
            ?.takeIf { it.isConnected }
            ?: error("SSH session not connected")
        val existing = synchronized(this) { sftpChannel }?.takeIf { it.isConnected }
        if (existing != null) return existing
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(10_000)
        synchronized(this) {
            if (jschSession === session && session.isConnected) {
                sftpChannel = channel
            } else {
                runCatching { channel.disconnect() }
                error("SSH session closed")
            }
        }
        return channel
    }

    /** Runs a one-shot command on a separate SSH exec channel without disturbing the interactive shell. */
    suspend fun execCommand(command: String, timeoutMs: Int = 10_000): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val session = synchronized(this@SshSession) { jschSession }
                ?.takeIf { it.isConnected }
                ?: error("SSH session not connected")
            val ch = session.openChannel("exec") as com.jcraft.jsch.ChannelExec
            ch.setCommand(command)
            val outBuf = ByteArrayOutputStream()
            val errBuf = ByteArrayOutputStream()
            ch.outputStream = null
            val stdout = ch.inputStream
            val stderr = ch.errStream
            ch.connect(timeoutMs)
            try {
                val tmp = ByteArray(8192)
                val start = System.currentTimeMillis()
                var pollDelayMs = 2L
                while (true) {
                    coroutineContext.ensureActive()
                    var readAny = false
                    while (stdout.available() > 0) {
                        val n = stdout.read(tmp)
                        if (n <= 0) break
                        outBuf.write(tmp, 0, n)
                        readAny = true
                    }
                    while (stderr.available() > 0) {
                        val n = stderr.read(tmp)
                        if (n <= 0) break
                        errBuf.write(tmp, 0, n)
                        readAny = true
                    }
                    if (ch.isClosed) break
                    if (System.currentTimeMillis() - start > timeoutMs) break
                    if (readAny) {
                        pollDelayMs = 2L
                    } else {
                        delay(pollDelayMs)
                        pollDelayMs = (pollDelayMs * 2).coerceAtMost(15L)
                    }
                }
            } finally {
                runCatching { ch.disconnect() }
            }
            val res = outBuf.toString(Charsets.UTF_8.name())
            val err = errBuf.toString(Charsets.UTF_8.name())
            if (res.isNotBlank()) res else err.ifBlank { "(no output)" }
        }
    }

    /**
     * Runs a long-lived command on a separate SSH exec channel, streaming stdout/stderr chunks
     * to [onOutput] on the main dispatcher as they arrive, and returning the exit code.
     */
    suspend fun execCommandStreaming(
        command: String,
        timeoutMs: Int = 600_000,
        onOutput: suspend (String) -> Unit,
    ): Result<ExecStreamResult> = withContext(Dispatchers.IO) {
        runCatching {
            val session = synchronized(this@SshSession) { jschSession }
                ?.takeIf { it.isConnected }
                ?: error("SSH session not connected")
            val ch = session.openChannel("exec") as com.jcraft.jsch.ChannelExec
            ch.setCommand(command)
            ch.outputStream = null
            val stdout = ch.inputStream
            val stderr = ch.errStream
            val allOut = StringBuilder()
            ch.connect(15_000)
            var timedOut = false
            try {
                val tmp = ByteArray(8192)
                val start = System.currentTimeMillis()
                val batch = StringBuilder()
                var pollDelayMs = 2L
                while (true) {
                    coroutineContext.ensureActive()
                    batch.setLength(0)
                    while (stdout.available() > 0) {
                        val n = stdout.read(tmp)
                        if (n <= 0) break
                        batch.append(String(tmp, 0, n, Charsets.UTF_8))
                    }
                    while (stderr.available() > 0) {
                        val n = stderr.read(tmp)
                        if (n <= 0) break
                        batch.append(String(tmp, 0, n, Charsets.UTF_8))
                    }
                    val readAny = batch.isNotEmpty()
                    if (readAny) {
                        val chunk = batch.toString()
                        allOut.append(chunk)
                        withContext(Dispatchers.Main) { onOutput(chunk) }
                    }
                    if (ch.isClosed) break
                    if (System.currentTimeMillis() - start > timeoutMs) {
                        timedOut = true
                        break
                    }
                    if (readAny) {
                        pollDelayMs = 2L
                    } else {
                        delay(pollDelayMs)
                        pollDelayMs = (pollDelayMs * 2).coerceAtMost(15L)
                    }
                }
            } finally {
                runCatching { ch.disconnect() }
            }
            if (timedOut) {
                error("Command timed out after ${timeoutMs / 1000}s")
            }
            ExecStreamResult(
                exitCode = ch.exitStatus,
                output = allOut.toString(),
            )
        }
    }

    fun disconnect() {
        synchronized(this) {
            generation++
            closeInternal()
            _sftpEntries.value = emptyList()
            _sftpError.value = null
            _sftpBusy.value = false
            _sftpPath.value = "."
        }
        _state.value = State.Idle
    }

    private fun closeInternal() {
        readerJob?.cancel()
        readerJob = null
        runCatching { shellOut?.close() }
        shellOut = null
        runCatching { shellChannel?.disconnect() }
        shellChannel = null
        runCatching { sftpChannel?.disconnect() }
        sftpChannel = null
        runCatching { jschSession?.disconnect() }
        runCatching { activeJumpSession?.disconnect() }
        activeJumpSession = null
        jschSession = null
    }

    private class SshUserInfo(
        private val password: String,
        private val passphrase: String,
    ) : UserInfo, UIKeyboardInteractive {
        override fun getPassphrase(): String = passphrase
        override fun getPassword(): String = password
        override fun promptPassword(message: String?): Boolean = true
        override fun promptPassphrase(message: String?): Boolean = true
        override fun promptYesNo(message: String?): Boolean = true
        override fun showMessage(message: String?) = Unit

        override fun promptKeyboardInteractive(
            destination: String?,
            name: String?,
            instruction: String?,
            prompt: Array<out String>?,
            echo: BooleanArray?,
        ): Array<String>? {
            if (prompt == null) return null
            return Array(prompt.size) { password }
        }
    }
}
