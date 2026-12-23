package mano.algo.caster.remote

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide RDP session manager backed by native FreeRDP 3 (`libfreerdp_jni.so`).
 * Supports MS-RDPEGFX (H.264/RemoteFX/NSCodec), CredSSP/NLA, TOFU TLS certificate pinning,
 * dynamic resolution resize (MS-RDPEDISP), direct Android Bitmap blitting, and auto-reconnect.
 */
object RdpSession {
    sealed class State {
        data object Idle : State()
        data class Connecting(val profile: ConnectionProfile) : State()
        data class Connected(val profile: ConnectionProfile, val width: Int, val height: Int) : State()
        data class Failed(
            val profile: ConnectionProfile,
            val reason: String,
            val certMismatch: RdpKnownHosts.Mismatch? = null,
        ) : State()
    }

    data class FrameSnapshot(
        val width: Int = 1280,
        val height: Int = 720,
        val revision: Long = 0L,
    )

    private const val MAX_AUTO_RECONNECT = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Single-threaded ordered input executor so MOVE/DOWN/UP and keystrokes never race out of order.
    private val inputExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "caster-rdp-input").apply { isDaemon = true }
    }
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _frame = MutableStateFlow(FrameSnapshot())
    val frame: StateFlow<FrameSnapshot> = _frame.asStateFlow()


    private val _initialFrameReady = MutableStateFlow(false)
    val initialFrameReady: StateFlow<Boolean> = _initialFrameReady.asStateFlow()

    private val _remoteClipboard = MutableStateFlow("")
    val remoteClipboard: StateFlow<String> = _remoteClipboard.asStateFlow()

    @Volatile private var appContext: Context? = null
    @Volatile private var generation = 0L
    @Volatile private var nativeHandle = 0L
    @Volatile private var userDisconnecting = false
    @Volatile private var forceFullCopy = true
    @Volatile private var frameRev = 0L
    @Volatile private var fbWidth = 1280
    @Volatile private var fbHeight = 720
    @Volatile private var lastResizeW = 0
    @Volatile private var lastResizeH = 0
    private var sessionJob: Job? = null

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun connect(profile: ConnectionProfile, trustChangedCert: Boolean = false) {
        if (trustChangedCert) {
            val ctx = appContext
            val mismatch = RdpKnownHosts.lastMismatch
            if (ctx != null && mismatch != null) {
                RdpKnownHosts.trustHost(ctx, mismatch.host, mismatch.port, mismatch.newFingerprint)
            }
        }
        RdpKnownHosts.clearMismatch()

        val mine = synchronized(this) {
            userDisconnecting = false
            closeInternal()
            val reqW = profile.rdpWidth.coerceIn(640, 1920) and 1.inv()
            val reqH = profile.rdpHeight.coerceIn(480, 1080) and 1.inv()
            fbWidth = reqW
            fbHeight = reqH
            lastResizeW = reqW
            lastResizeH = reqH
            forceFullCopy = true
            frameRev = 0L
            _initialFrameReady.value = false
            _frame.value = FrameSnapshot(fbWidth, fbHeight, 0L)
            _state.value = State.Connecting(profile)
            ++generation
        }

        if (!FreeRdpNative.isLoaded) {
            _state.value = State.Failed(profile, "FreeRDP native library failed to load on this device.")
            return
        }

        sessionJob = scope.launch {
            runWithReconnect(mine, profile, attempt = 0)
        }
    }

    private suspend fun runWithReconnect(mine: Long, profile: ConnectionProfile, attempt: Int) {
        if (generation != mine || userDisconnecting) return
        val callback = object : FreeRdpNative.Callback {
            override fun onFrameUpdated(x: Int, y: Int, w: Int, h: Int) {
                if (generation != mine) return
                if (!_initialFrameReady.value) {
                    _initialFrameReady.value = true
                }
                val rev = ++frameRev
                _frame.value = FrameSnapshot(fbWidth, fbHeight, rev)
            }

            override fun onDesktopResize(width: Int, height: Int) {
                if (generation != mine || width <= 0 || height <= 0) return
                fbWidth = width
                fbHeight = height
                forceFullCopy = true
                val rev = ++frameRev
                _frame.value = FrameSnapshot(fbWidth, fbHeight, rev)
                _state.value = State.Connected(profile, fbWidth, fbHeight)
            }

            override fun onVerifyCertificate(
                host: String,
                port: Int,
                commonName: String,
                subject: String,
                issuer: String,
                fingerprint: String,
                isChanged: Boolean,
                oldFingerprint: String,
            ): Int {
                val ctx = appContext ?: return FreeRdpNative.CERT_ACCEPT_SESSION
                return when (RdpKnownHosts.verify(ctx, host, port, fingerprint, subject.ifBlank { commonName })) {
                    RdpKnownHosts.Status.TRUSTED, RdpKnownHosts.Status.FIRST_USE -> FreeRdpNative.CERT_ACCEPT_PERMANENT
                    RdpKnownHosts.Status.CHANGED -> FreeRdpNative.CERT_REJECT
                }
            }

            override fun onClipboardText(text: String) {
                if (generation != mine) return
                _remoteClipboard.value = text
            }

            override fun onDisconnected(errorCode: Int, errorMessage: String) {
                // Handled after nativeRunLoop returns.
            }
        }

        appContext?.let { ctx ->
            runCatching { FreeRdpNative.nativeSetHomeDir(ctx.filesDir.absolutePath) }
        }
        val handle = FreeRdpNative.nativeCreate(callback)
        if (handle == 0L) {
            if (generation == mine) {
                _state.value = State.Failed(profile, "Failed to initialize FreeRDP context.")
            }
            return
        }

        synchronized(this) {
            if (generation != mine || userDisconnecting) {
                FreeRdpNative.nativeDestroy(handle)
                return
            }
            nativeHandle = handle
        }

        appContext?.let { ctx ->
            val sharedDir = java.io.File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "rdp_share").apply { mkdirs() }
            if (sharedDir.exists() && sharedDir.isDirectory) {
                runCatching { FreeRdpNative.nativeSetSharedDrive(handle, "Caster", sharedDir.absolutePath) }
            }
        }

        var runLoopErr = ""
        try {
            val connected = try {
                FreeRdpNative.nativeConnect(
                    handle = handle,
                    host = profile.host.trim(),
                    port = profile.port.coerceIn(1, 65535),
                    user = profile.username.trim(),
                    pass = profile.password,
                    domain = "",
                    width = fbWidth,
                    height = fbHeight,
                )
            } catch (_: Exception) {
                false
            }

            if (!connected) {
                val err = runCatching { FreeRdpNative.nativeGetLastErrorString(handle) }.getOrNull().orEmpty()
                if (generation != mine || userDisconnecting) return
                val mismatch = RdpKnownHosts.lastMismatch
                if (mismatch != null) {
                    _state.value = State.Failed(
                        profile = profile,
                        reason = "The server certificate for ${mismatch.host} has changed. Verify it before trusting.",
                        certMismatch = mismatch,
                    )
                } else {
                    _state.value = State.Failed(profile, formatError(err))
                }
                return
            }

            if (generation == mine && !userDisconnecting) {
                _state.value = State.Connected(profile, fbWidth, fbHeight)
                FreeRdpNative.nativeRunLoop(handle)
                runLoopErr = runCatching { FreeRdpNative.nativeGetLastErrorString(handle) }.getOrNull().orEmpty()
            }
        } finally {
            // Single-owner teardown: only the session worker frees the native FreeRDP handle,
            // after nativeConnect/nativeRunLoop have fully returned.
            releaseHandle(handle)
        }

        if (generation != mine || userDisconnecting) return

        val shouldRetry = attempt < MAX_AUTO_RECONNECT && isTransientError(runLoopErr)
        if (shouldRetry) {
            _state.value = State.Connecting(profile)
            delay(1_200L)
            runWithReconnect(mine, profile, attempt + 1)
        } else {
            _state.value = State.Failed(profile, formatError(runLoopErr))
        }
    }

    private fun releaseHandle(handle: Long) {
        synchronized(this) {
            if (nativeHandle == handle) nativeHandle = 0L
        }
        // Wait for any queued input task to finish before freeing the native handle.
        runCatching { inputExecutor.submit {}.get(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
        runCatching { FreeRdpNative.nativeDestroy(handle) }
    }

    private fun isTransientError(err: String): Boolean {
        val lower = err.lowercase()
        if ("logon" in lower || "auth" in lower || "credssp" in lower || "password" in lower || "certificate" in lower || "denied" in lower) {
            return false
        }
        return true
    }

    private fun formatError(raw: String): String {
        val s = raw.trim()
        val lower = s.lowercase()
        return when {
            "no_credentials" in lower || "sec_e_no_credentials" in lower || "0x8009030e" in lower ->
                "Authentication failed: no valid credentials accepted (check username/password)."
            "logon" in lower || "authentication" in lower || "password" in lower || "credssp" in lower || "nla" in lower ->
                "Authentication failed. Check username and password."
            "certificate" in lower || "tls" in lower -> "TLS certificate verification failed."
            "connect_transport_failed" in lower -> "RDP handshake failed (check credentials, NLA settings, or firewall)."
            "unreachable" in lower || "timeout" in lower || "refused" in lower -> "Could not reach the RDP host. Check IP, port, and firewall."
            s.isNotBlank() && !s.equals("none", ignoreCase = true) -> s
            else -> "Disconnected from RDP host."
        }
    }

    fun copyDirtyTo(bitmap: Bitmap): Boolean {
        val handle = nativeHandle
        if (handle == 0L) return false
        val full = forceFullCopy
        val ok = runCatching { FreeRdpNative.nativeCopyBitmap(handle, bitmap, full) }.getOrDefault(false)
        if (ok && full) forceFullCopy = false
        return ok
    }

    fun requestResize(width: Int, height: Int) {
        val handle = nativeHandle
        if (handle == 0L) return
        val w = width.coerceIn(640, 1920) and 1.inv()
        val h = height.coerceIn(480, 1200) and 1.inv()
        if (kotlin.math.abs(w - lastResizeW) < 32 && kotlin.math.abs(h - lastResizeH) < 32) return
        lastResizeW = w
        lastResizeH = h
        inputExecutor.execute {
            runCatching { FreeRdpNative.nativeRequestResize(handle, w, h) }
        }
    }

    fun sendMouse(pointerFlags: Int, x: Int, y: Int) {
        val handle = nativeHandle
        if (handle == 0L) return
        val cx = x.coerceIn(0, (fbWidth - 1).coerceAtLeast(0))
        val cy = y.coerceIn(0, (fbHeight - 1).coerceAtLeast(0))
        inputExecutor.execute {
            if (nativeHandle != handle) return@execute
            runCatching { FreeRdpNative.nativeSendPointer(handle, pointerFlags, cx, cy) }
        }
    }

    /** Sends MOVE -> DOWN -> UP strictly in order for reliable, accurate clicks on Windows. */
    fun sendTap(buttonFlag: Int, x: Int, y: Int) {
        val handle = nativeHandle
        if (handle == 0L) return
        val cx = x.coerceIn(0, (fbWidth - 1).coerceAtLeast(0))
        val cy = y.coerceIn(0, (fbHeight - 1).coerceAtLeast(0))
        inputExecutor.execute {
            if (nativeHandle != handle) return@execute
            runCatching {
                FreeRdpNative.nativeSendPointer(handle, FreeRdpNative.PTRFLAGS_MOVE, cx, cy)
                FreeRdpNative.nativeSendPointer(handle, FreeRdpNative.PTRFLAGS_DOWN or buttonFlag, cx, cy)
                FreeRdpNative.nativeSendPointer(handle, buttonFlag, cx, cy)
            }
        }
    }

    fun sendMouseWheel(delta: Int, x: Int, y: Int) {
        val mag = delta.coerceIn(-120, 120)
        if (mag == 0) return
        val flags = FreeRdpNative.PTRFLAGS_WHEEL or (mag and 0x01FF)
        sendMouse(flags, x, y)
    }

    fun sendCtrlAltDel() {
        sendChord(0x1D to false, 0x38 to false, 0x53 to true)
    }

    fun sendAltTab() {
        sendChord(0x38 to false, 0x0F to false)
    }

    fun sendKey(scancode: Int, extended: Boolean = false, release: Boolean = false) {
        val handle = nativeHandle
        if (handle == 0L) return
        inputExecutor.execute {
            if (nativeHandle != handle) return@execute
            runCatching { FreeRdpNative.nativeSendKey(handle, scancode, extended, release) }
        }
    }

    fun sendChord(vararg keys: Pair<Int, Boolean>) {
        val handle = nativeHandle
        if (handle == 0L) return
        inputExecutor.execute {
            if (nativeHandle != handle) return@execute
            for ((code, ext) in keys) {
                runCatching { FreeRdpNative.nativeSendKey(handle, code, ext, false) }
            }
            for ((code, ext) in keys.reversed()) {
                runCatching { FreeRdpNative.nativeSendKey(handle, code, ext, true) }
            }
        }
    }

    fun sendUnicode(ch: Char) {
        val handle = nativeHandle
        if (handle == 0L) return
        val code = ch.code
        inputExecutor.execute {
            if (nativeHandle != handle) return@execute
            runCatching { FreeRdpNative.nativeSendUnicode(handle, code, false) }
            runCatching { FreeRdpNative.nativeSendUnicode(handle, code, true) }
        }
    }

    fun sendClipboardText(text: String) {
        if (text.isEmpty()) return
        val handle = nativeHandle
        if (handle != 0L) {
            val sentViaCliprdr = runCatching { FreeRdpNative.nativeSetClipboardText(handle, text) }.getOrDefault(false)
            if (sentViaCliprdr) return
        }
        for (ch in text.take(2048)) {
            if (ch == '\n') {
                sendKey(0x1C, extended = false, release = false)
                sendKey(0x1C, extended = false, release = true)
            } else {
                sendUnicode(ch)
            }
        }
    }

    fun disconnect() {
        synchronized(this) {
            userDisconnecting = true
            generation++
            closeInternal()
        }
        _state.value = State.Idle
    }

    private fun closeInternal() {
        sessionJob?.cancel()
        sessionJob = null
        val handle = nativeHandle
        nativeHandle = 0L
        if (handle != 0L) {
            // Only signal abort here; the owning runWithReconnect() finally block destroys handle safely.
            runCatching { FreeRdpNative.nativeDisconnect(handle) }
        }
    }
}
