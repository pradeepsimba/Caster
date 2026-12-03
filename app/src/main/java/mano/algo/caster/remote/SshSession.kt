package mano.algo.caster.remote

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.CrashLog
import java.io.InputStream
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

/**
 * Process-wide SSH + SFTP session manager using JSch.
 * Supports password authentication and `.pem` / OpenSSH private keys (including AWS EC2).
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
            _sftpPath.value = "."
            ++generation
        }

        _state.value = State.Connecting(profile)
        ConnectionStore.appContext?.let { CrashLog.note(it, "SSH connecting to ${profile.username}@${profile.host}:${profile.port}") }

        scope.launch {
            try {
                val jsch = JSch()
                if (profile.authMethod == AuthMethod.PRIVATE_KEY) {
                    val pem = profile.privateKeyPem.trim()
                    if (pem.isEmpty()) error("No private key (.pem) provided for this profile.")
                    val pass = profile.passphrase.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
                    jsch.addIdentity(profile.id, pem.toByteArray(Charsets.UTF_8), null, pass)
                }

                val session = jsch.getSession(profile.username.ifBlank { "ubuntu" }, profile.host, profile.port)
                if (profile.authMethod == AuthMethod.PASSWORD) {
                    session.setPassword(profile.password.toByteArray(Charsets.UTF_8))
                }
                val authOrder = if (profile.authMethod == AuthMethod.PRIVATE_KEY) {
                    "publickey"
                } else {
                    "password,keyboard-interactive"
                }
                val config = Properties().apply {
                    put("StrictHostKeyChecking", "no")
                    put("PreferredAuthentications", authOrder)
                    put("GSSAPIAuthentication", "no")
                    put("compression.s2c", "none")
                    put("compression.c2s", "none")
                }
                session.setConfig(config)
                session.connect(8_000)

                val shell = session.openChannel("shell") as ChannelShell
                shell.setPtyType("xterm-256color", buffer.cols, buffer.rows, 0, 0)
                val inStream = shell.inputStream
                val outStream = shell.outputStream
                shell.connect(5_000)

                synchronized(this@SshSession) {
                    if (mine != generation) {
                        runCatching { shell.disconnect() }
                        runCatching { session.disconnect() }
                        return@launch
                    }
                    jschSession = session
                    shellChannel = shell
                    shellOut = outStream
                }

                ConnectionStore.markConnected(profile.id)
                _state.value = State.Connected(profile)
                ConnectionStore.appContext?.let { CrashLog.note(it, "SSH connected to ${profile.host}:${profile.port}") }
                startReader(mine, inStream, profile)
            } catch (e: Throwable) {
                if (mine != generation) return@launch
                val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                ConnectionStore.appContext?.let { CrashLog.note(it, "SSH failed: $msg") }
                synchronized(this@SshSession) { closeInternal() }
                _state.value = State.Failed(profile, msg)
            }
        }
    }

    private fun startReader(mine: Long, input: InputStream, profile: ConnectionProfile) {
        readerJob?.cancel()
        readerJob = scope.launch {
            val buf = ByteArray(4096)
            try {
                while (mine == generation) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    val chunk = String(buf, 0, read, Charsets.UTF_8)
                    buffer.append(chunk)
                    _terminal.value = buffer.snapshot()
                }
            } catch (_: Throwable) {
            } finally {
                if (mine == generation && _state.value is State.Connected) {
                    _state.value = State.Failed(profile, "Connection closed by remote host")
                }
            }
        }
    }

    fun sendText(text: String) {
        sendBytes(text.toByteArray(Charsets.UTF_8))
    }

    fun sendBytes(bytes: ByteArray) {
        val out = shellOut ?: return
        scope.launch(writeDispatcher) {
            runCatching {
                out.write(bytes)
                out.flush()
            }
        }
    }

    fun resizePty(cols: Int, rows: Int) {
        val shell = shellChannel ?: return
        scope.launch {
            runCatching { shell.setPtySize(cols, rows, 0, 0) }
        }
    }

    fun openSftp(path: String? = null) {
        val session = jschSession ?: return
        scope.launch {
            _sftpBusy.value = true
            _sftpError.value = null
            try {
                val sftp = synchronized(this@SshSession) {
                    sftpChannel?.takeIf { it.isConnected } ?: (session.openChannel("sftp") as ChannelSftp).also {
                        it.connect(10_000)
                        sftpChannel = it
                    }
                }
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
            } catch (e: Throwable) {
                _sftpError.value = e.message ?: "SFTP error"
            } finally {
                _sftpBusy.value = false
            }
        }
    }

    suspend fun downloadFile(remotePath: String, output: OutputStream): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sftp = ensureSftp()
            sftp.get(remotePath, output)
        }
    }

    suspend fun uploadFile(input: InputStream, remotePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sftp = ensureSftp()
            sftp.put(input, remotePath)
            openSftp(_sftpPath.value)
        }
    }

    suspend fun mkdir(name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sftp = ensureSftp()
            val target = "${_sftpPath.value.trimEnd('/')}/$name"
            sftp.mkdir(target)
            openSftp(_sftpPath.value)
        }
    }

    suspend fun deleteEntry(entry: SftpEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sftp = ensureSftp()
            if (entry.isDir) sftp.rmdir(entry.path) else sftp.rm(entry.path)
            openSftp(_sftpPath.value)
        }
    }

    private fun ensureSftp(): ChannelSftp {
        val session = jschSession ?: error("SSH session not connected")
        return synchronized(this) {
            sftpChannel?.takeIf { it.isConnected } ?: (session.openChannel("sftp") as ChannelSftp).also {
                it.connect(10_000)
                sftpChannel = it
            }
        }
    }

    fun disconnect() {
        synchronized(this) {
            generation++
            closeInternal()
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
        jschSession = null
    }
}
