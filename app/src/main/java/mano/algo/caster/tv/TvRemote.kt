package mano.algo.caster.tv

import android.content.Context
import android.os.Build
import dadb.AdbAuthException
import dadb.AdbKeyPair
import dadb.AdbShellResponse
import dadb.Dadb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import mano.algo.caster.server.NetworkUtils
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Uses the phone as a remote for a Fire TV, an Android TV / Google TV, a Samsung TV or an LG TV.
 *
 * Fire TV: like the official remote app. The TV shows a 4-digit code, you type it once, and the phone remembers it.
 * Nothing has to be switched on in the TV's settings.
 *
 * Android TV / Google TV: like the Google TV app. The TV shows a 6-character code, you type it once, and the phone
 * remembers it. Nothing has to be switched on in the TV's settings either.
 *
 * Samsung (2016 and newer) and LG (webOS): the TV asks on its screen to allow this phone, once; the phone then keeps
 * the key the TV hands out.
 *
 * ADB (advanced, any Android TV): needs ADB debugging turned on in the TV's developer options; the TV asks once to
 * "Allow" this phone, which proves itself with its own key (made on first use, private to the app, left out of backups).
 */
/** The Android TV hung up right after connecting: it doesn't accept this phone (any more). */
private class AndroidTvDroppedUsException(cause: Throwable) : IOException("The TV hung up", cause)

object TvRemote {
    /** How the phone talks to the TV. */
    enum class Link { FireTv, Adb, AndroidTv, Samsung, Lg }

    sealed interface State {
        data object Idle : State

        /** Includes waiting for the owner to tap Allow on the TV (ADB, or [needsAllow] on a Samsung or LG TV). */
        data class Connecting(val host: String, val viaAdb: Boolean = false, val needsAllow: Boolean = false) : State

        /** The TV is showing a code (4 digits; 6 letters and digits on an [androidTv]); the owner types it on the phone. [error] is set after a wrong code. */
        data class NeedsPin(val host: String, val error: String? = null, val androidTv: Boolean = false) : State
        data class Connected(val host: String, val link: Link) : State
        data class Failed(val message: String) : State
    }

    /**
     * Volume on a Fire TV. The Fire TV's own remote service has no volume buttons (Amazon's app can't change it either),
     * so volume goes through ADB, which has to be switched on once in the TV's developer options.
     */
    sealed interface VolumeState {
        data object Off : VolumeState

        /** Waiting for the owner to tap Allow on the TV. */
        data object Waiting : VolumeState
        data object Ready : VolumeState
        data class Failed(val message: String) : VolumeState
    }

    /** The remote itself (Fire TV, Android TV, Samsung, LG) runs on every Android version the app does. */
    val supported: Boolean get() = true

    /** The ADB library needs Android 8 or newer (it uses file and Base64 classes added in that version). */
    val adbSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    private const val PREFS = "caster_tv"
    private const val KEY_HOST = "host"
    private const val KEY_TOKEN_PREFIX = "fire_token_"
    private const val KEY_VOLUME_PREFIX = "volume_on_"
    private const val KEY_ATV_PREFIX = "atv_tv_" // the fingerprint of an Android TV this phone is paired with
    private const val KEY_SAMSUNG_TOKEN = "samsung_token_"
    private const val KEY_SAMSUNG_PIN = "samsung_pin_" // the fingerprint of a Samsung TV's certificate
    private const val KEY_LG_KEY = "lg_key_"
    private const val KEY_LG_PIN = "lg_pin_"
    private const val KEY_LG_SIGNED = "lg_signed_"
    private const val KEY_KIND_PREFIX = "kind_" // which kind of TV answered at an address last time
    private const val KEY_RECENT = "recent_tvs" // the addresses used before, the newest first
    private const val KEY_MAC_PREFIX = "mac_" // the MAC address of a TV, for switching it on
    private const val KEY_APP_ORDER = "app_order"
    private const val RECENT_MAX = 6

    /** A held direction is released by itself after this long, so a lost "key up" can't leave the TV scrolling for ever. */
    private const val HOLD_LIMIT_MS = 8_000L

    /** How long a long press is kept down on a Fire TV (Android counts 0.5 s as a long press). */
    private const val LONG_PRESS_MS = 900L
    private const val APPROVAL_WAIT_MS = 60_000L

    /** How long to ask an address whether it is an Android TV (its remote port answers), and how long it may take to get ready. */
    private const val ATV_PROBE_MS = 700
    private const val ATV_READY_MS = 8_000L
    private const val ALLOW_HINT_MS = 2_500L
    private const val VOICE_BEGIN_MS = 3_000L
    private const val HINT_CHECKS = 20

    /** An ADB command that takes longer than this is treated as a dead connection (a sleeping TV never answers). */
    private const val SHELL_DEADLINE_MS = 4_000L
    private const val WAKE_SETTLE_MS = 400L
    private const val PIN_TRIES = 4
    private const val DEVICE_NAME = "Caster"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _volume = MutableStateFlow<VolumeState>(VolumeState.Off)
    val volume: StateFlow<VolumeState> = _volume.asStateFlow()

    private val _savedHost = MutableStateFlow("")

    /** The TV address used last, so it doesn't have to be typed again. */
    val savedHost: StateFlow<String> = _savedHost.asStateFlow()

    /** A TV that was connected to before: its address as it was typed, the kind of TV, and its MAC address when known. */
    data class SavedTv(val address: String, val kind: String?, val mac: String?)

    /** A device on the LAN that responded on a TV remote port during a scan. */
    data class FoundDevice(val address: String, val kind: String?)

    private val _saved = MutableStateFlow<List<SavedTv>>(emptyList())

    /** The TVs used before, the newest first, so one tap connects again. */
    val saved: StateFlow<List<SavedTv>> = _saved.asStateFlow()

    private val _found = MutableStateFlow<List<FoundDevice>>(emptyList())

    /** Devices on this network that answered like a TV remote service, after a search. */
    val found: StateFlow<List<FoundDevice>> = _found.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    // Read from the button handlers (main thread) and written from the connect and sender jobs.
    @Volatile private var connection: Dadb? = null
    @Volatile private var opening: Dadb? = null
    @Volatile private var fire: FireTvLink? = null
    @Volatile private var pairing: FireTvLink? = null
    @Volatile private var volumeAdb: Dadb? = null
    @Volatile private var atv: AndroidTvLink? = null
    @Volatile private var atvOpening: AndroidTvLink? = null
    @Volatile private var pairingAtv: AndroidTvPairing? = null
    @Volatile private var socketRemote: TvSocketRemote? = null // a Samsung or LG TV
    @Volatile private var openingSocket: Closeable? = null // the connection being made to one, so Cancel can close it

    /**
     * The directions currently held down on a Fire TV (key code to the number of that hold; two fingers can hold two
     * directions), and whether this TV has shown it understands held keys.
     */
    private val holding = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val holdIds = AtomicInteger(0)
    @Volatile private var holdWorks = true

    // Voice on an Android TV: held while the owner holds the microphone button.
    @Volatile private var voiceHeld = false
    @Volatile private var voiceEnding = false // the last session is being closed: a new press starts a new one
    @Volatile private var voiceSerial = 0
    private var voiceJob: Job? = null
    private val _voiceError = MutableStateFlow<String?>(null)

    /** Why the last voice try didn't work, for the screen; null when it did (or none was tried). */
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _inputs = MutableStateFlow<List<TvInput>>(emptyList())
    val inputs: StateFlow<List<TvInput>> = _inputs.asStateFlow()

    private val _activeInputId = MutableStateFlow<String?>(null)
    val activeInputId: StateFlow<String?> = _activeInputId.asStateFlow()

    private val _foregroundAppId = MutableStateFlow<String?>(null)
    val foregroundAppId: StateFlow<String?> = _foregroundAppId.asStateFlow()

    data class KeyboardInputState(val focused: Boolean = false, val isPassword: Boolean = false, val seq: Int = 0)
    private val _tvKeyboard = MutableStateFlow(KeyboardInputState())
    val tvKeyboard: StateFlow<KeyboardInputState> = _tvKeyboard.asStateFlow()

    private var rawInstalledApps: List<InstalledTvApp> = emptyList()
    private val _installedApps = MutableStateFlow<List<InstalledTvApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledTvApp>> = _installedApps.asStateFlow()

    private val _hasCustomAppOrder = MutableStateFlow(false)
    val hasCustomAppOrder: StateFlow<Boolean> = _hasCustomAppOrder.asStateFlow()

    private var volumeJob: Job? = null

    /** Bumped by every disconnect, so a job that was running for an older connection can tell and stay quiet. */
    @Volatile private var generation = 0
    private var connectJob: Job? = null
    private var sender: Job? = null
    @Volatile private var reconnecting = false
    /** Counts replaced links, so a failure seen on an old link does not reconnect a second time. */
    @Volatile private var linkEpoch = 0

    // Commands go through one queue, in order, and none is dropped (every typed letter matters). A held button is the
    // exception: it skips a press while the TV is still working through earlier ones, so it can't build up a lag.
    // Every connection has its own queue: a sender still busy with the old one can't pick up the new one's buttons.
    @Volatile private var commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val transition = Any() // taken while a connection is made or ended, so the two can't interleave
    private val reconnectLock = Any()
    private val pending = AtomicInteger(0)

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (_savedHost.value.isEmpty()) {
            _savedHost.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_HOST, "").orEmpty()
        }
        if (_saved.value.isEmpty()) refreshSaved(context)
    }

    private fun recentAddresses(p: android.content.SharedPreferences): List<String> =
        p.getString(KEY_RECENT, "").orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }

    private fun kindLabel(name: String?) = when (name) {
        Kind.Fire.name -> "Fire TV"
        Kind.AndroidTv.name -> "Android TV"
        Kind.Samsung.name -> "Samsung"
        Kind.Lg.name -> "LG"
        else -> null
    }

    private fun refreshSaved(context: Context) {
        val p = prefs(context)
        _saved.value = recentAddresses(p).map { address ->
            val host = TvCommands.parseTarget(address)?.host ?: address
            SavedTv(address, kindLabel(p.getString(KEY_KIND_PREFIX + host, null)), p.getString(KEY_MAC_PREFIX + host, null))
        }
    }

    /** Puts [address] first in the list of TVs used before. */
    private fun remember(context: Context, address: String) {
        val p = prefs(context)
        val updated = (listOf(address) + recentAddresses(p).filter { it != address }).take(RECENT_MAX)
        p.edit().putString(KEY_RECENT, updated.joinToString("\n")).apply()
        refreshSaved(context)
    }

    /** Forgets a TV from the list (and what is remembered about it). */
    fun forget(context: Context, address: String) {
        val p = prefs(context)
        val host = TvCommands.parseTarget(address)?.host
        val edit = p.edit().putString(KEY_RECENT, recentAddresses(p).filter { it != address }.joinToString("\n"))
        if (host != null && recentAddresses(p).none { it != address && TvCommands.parseTarget(it)?.host == host }) {
            edit.remove(KEY_MAC_PREFIX + host)
            // A factory-reset Fire TV has a new certificate; keeping the old pin would lock it out for good.
            mano.algo.caster.security.LocalTlsPin.clear("firetv:$host")
        }
        edit.apply()
        refreshSaved(context)
    }

    /**
     * Switches a TV on from standby with a Wake-on-LAN packet. [mac] is typed once and remembered; without it the one remembered
     * (or, on older Android, read from the phone's neighbour table) is used. False when no MAC address is known yet.
     */
    fun wake(context: Context, address: String, mac: String? = null): Boolean {
        val app = context.applicationContext
        val host = TvCommands.parseTarget(address)?.host ?: return false
        val p = prefs(app)
        if (mac != null && WakeOnLan.normalize(mac) == null) return false
        val known = mac?.let(WakeOnLan::normalize) ?: p.getString(KEY_MAC_PREFIX + host, null) ?: WakeOnLan.fromNeighbours(host) ?: return false
        p.edit().putString(KEY_MAC_PREFIX + host, known).apply()
        refreshSaved(app)
        LanNetwork.refresh(app)
        scope.launch { runCatching { WakeOnLan.send(known, host) } }
        return true
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Common start of both connect methods; returns the parsed address, or null after showing why it can't go on. */
    private fun begin(context: Context, rawHost: String): TvCommands.Target? {
        appContext = context.applicationContext
        LanNetwork.refresh(context)
        val target = TvCommands.parseTarget(rawHost)
        if (target == null) {
            _state.value = State.Failed("Enter the TV's address on your Wi-Fi, like 192.168.0.50.")
            return null
        }
        disconnect()
        _savedHost.value = rawHost.trim()
        prefs(context).edit().putString(KEY_HOST, rawHost.trim()).apply()
        remember(context, rawHost.trim())
        // The TV has just been talked to, so the phone may know its MAC address by now (for switching it on later).
        val app = context.applicationContext
        scope.launch {
            delay(4_000)
            val p = prefs(app)
            if (p.getString(KEY_MAC_PREFIX + target.host, null) == null) {
                WakeOnLan.fromNeighbours(target.host)?.let { p.edit().putString(KEY_MAC_PREFIX + target.host, it).apply() }
            }
            refreshSaved(app)
        }
        return target
    }

    // --- The Connect button: Android TV or Fire TV --------------------------------------------------------------

    private enum class Kind { Fire, AndroidTv, Samsung, Lg }

    /** Remembers which kind of TV is at [host], for the next time (a TV in standby doesn't answer on its remote port). */
    private fun rememberKind(host: String, kind: Kind) {
        appContext?.let { prefs(it).edit().putString(KEY_KIND_PREFIX + host, kind.name).apply(); refreshSaved(it) }
    }

    /** Which kind of TV is at [host]: each kind has its own remote port that answers; a Fire TV is what is left. */
    private suspend fun detect(host: String): Kind = coroutineScope {
        val androidTv = async { reachable(host, AndroidTvCommands.PAIR_PORT, ATV_PROBE_MS) }
        val samsungSec = async { reachable(host, SamsungTvCommands.SECURE_PORT, ATV_PROBE_MS) }
        val samsungPlain = async { reachable(host, SamsungTvCommands.PLAIN_PORT, ATV_PROBE_MS) }
        val lgSec = async { reachable(host, LgTvCommands.SECURE_PORT, ATV_PROBE_MS) }
        val lgPlain = async { reachable(host, LgTvCommands.PLAIN_PORT, ATV_PROBE_MS) }
        when {
            androidTv.await() -> Kind.AndroidTv
            samsungSec.await() || samsungPlain.await() -> Kind.Samsung
            lgSec.await() || lgPlain.await() -> Kind.Lg
            else -> Kind.Fire
        }
    }

    /**
     * Connects to the TV at [rawHost], whatever kind it is: an Android TV / Google TV, a Samsung or an LG TV answer on their
     * own remote ports; anything else is tried as a Fire TV (and a Fire TV that was paired before goes straight there).
     */
    fun connect(context: Context, rawHost: String) {
        val target = begin(context, rawHost) ?: return
        val host = target.host
        val app = context.applicationContext
        val store = prefs(app)
        _state.value = State.Connecting(host)
        val mine = generation

        connectJob = scope.launch {
            try {
                // (A TV that was replaced by another kind at the same address doesn't answer like a Fire TV.)
                val pairedFire = store.getString(KEY_TOKEN_PREFIX + host, null) != null &&
                    (reachable(host, FireTvCommands.PORT, ATV_PROBE_MS) || looksLikeFireTv(host))
                val before = store.getString(KEY_KIND_PREFIX + host, null)?.let { runCatching { Kind.valueOf(it) }.getOrNull() }
                // Nothing answering usually means a TV in standby: it is then treated as the kind it was last time.
                val detected = if (pairedFire) Kind.Fire else detect(host)
                val guessed = detected == Kind.Fire && before != null && before != Kind.Fire
                val kind = if (guessed) before!! else detected
                when (kind) {
                    Kind.AndroidTv -> androidTvFlow(app, host, mine)
                    Kind.Samsung -> samsungFlow(app, host, mine)
                    Kind.Lg -> lgFlow(app, host, mine)
                    Kind.Fire -> fireFlow(store, host, mine)
                }
                // A guess that didn't work (the TV is off, or it is another TV now): forget it, so the next try looks at the TV again.
                if (guessed && mine == generation && _state.value is State.Failed) store.edit().remove(KEY_KIND_PREFIX + host).apply()
            } catch (e: Throwable) {
                if (isActive && mine == generation) _state.value = State.Failed("Couldn't connect. Make sure the TV is on and connected to the same Wi-Fi.")
            }
        }
    }

    // --- Fire TV: pairing code ---------------------------------------------------------------------------------

    private suspend fun fireFlow(store: android.content.SharedPreferences, host: String, mine: Int) {
        val link = FireTvLink(host, store.getString(KEY_TOKEN_PREFIX + host, null))
        link.wake() // the TV's remote service may be asleep until it is poked
        delay(WAKE_SETTLE_MS)
        if (link.token != null) {
            // Paired before: the first button press will tell if the TV has since forgotten this phone.
            if (currentCoroutineContext().isActive) {
                ifCurrent(mine) {
                    fire = link
                    rememberKind(host, Kind.Fire)
                    _state.value = State.Connected(host, Link.FireTv)
                    startSender(mine)
                    autoEnableVolume(host)
                }
            }
        } else {
            askForPin(link, mine)
        }
    }

    /** Asks the TV to show its code. The service can take a moment to start after waking, so it tries a few times. */
    private suspend fun askForPin(link: FireTvLink, mine: Int) {
        repeat(PIN_TRIES) {
            try {
                link.send(FireTvCommands.requestPin(DEVICE_NAME))
                ifCurrent(mine) {
                    pairing = link
                    _state.value = State.NeedsPin(link.host)
                }
                return
            } catch (e: Exception) {
                if (mine != generation) return
                delay(1_500)
            }
        }
        if (mine == generation) {
            _state.value = State.Failed(
                "The TV didn't answer on ${link.host}. Check that it's on (fully, not in standby), on the same Wi-Fi as this phone, " +
                    "and not using a VPN. On an LG TV, turn on \"LG Connect Apps\" (Settings > Network); on a Samsung TV, allow " +
                    "new devices (Settings > General > External Device Manager). If it still fails, use \"Connect with ADB\" below.",
            )
        }
    }

    /** The owner typed the code the TV shows. */
    fun submitPin(context: Context, pin: String) {
        if (_state.value !is State.NeedsPin) return // a second tap (or Done) while the first code is being checked
        pairingAtv?.let { session ->
            submitAndroidTvCode(context.applicationContext, session, pin)
            return
        }
        val link = pairing ?: return
        val host = link.host
        if (!FireTvCommands.isPin(pin.trim())) {
            _state.value = State.NeedsPin(host, "The code is 4 digits.")
            return
        }
        val store = prefs(context)
        val mine = generation
        _state.value = State.Connecting(host)
        connectJob = scope.launch {
            try {
                val token = FireTvCommands.tokenFrom(link.send(FireTvCommands.verifyPin(pin.trim())))
                if (!isActive || mine != generation) return@launch
                if (token == null) {
                    _state.value = State.NeedsPin(host, "That code didn't work. Check the TV and try again.")
                    return@launch
                }
                link.token = token
                store.edit().putString(KEY_TOKEN_PREFIX + host, token).apply()
                ifCurrent(mine) {
                    pairing = null
                    fire = link
                    rememberKind(host, Kind.Fire)
                    _state.value = State.Connected(host, Link.FireTv)
                    startSender(mine)
                    autoEnableVolume(host)
                }
            } catch (e: Throwable) {
                if (isActive && mine == generation) {
                    _state.value = State.NeedsPin(host, "That code didn't work. Check the TV and try again.")
                }
            }
        }
    }

    // --- Android TV / Google TV: pairing code ------------------------------------------------------------------

    private suspend fun androidTvFlow(app: Context, host: String, mine: Int) {
        val identity = AndroidTvIdentity.loadOrCreate(app.filesDir)
        val store = prefs(app)
        val pinned = store.getString(KEY_ATV_PREFIX + host, null)
        if (pinned != null) {
            try {
                openAndroidTv(host, identity, pinned, mine)
                return
            } catch (e: IOException) {
                if (mine != generation) return
                // A TV that is only slow or away isn't forgotten; one that refuses this phone's certificate (it was reset,
                // or this phone was removed from it) hangs up on it: pair again, which asks for a new code.
                if (e !is SSLException && e !is EOFException && e !is AndroidTvDroppedUsException) {
                    _state.value = State.Failed("Couldn't connect. Make sure the TV is on and connected to the same Wi-Fi.")
                    return
                }
                // (The saved pairing stays until a new one replaces it: a hiccup mustn't cost a good pairing.)
            }
        }
        startAndroidTvPairing(host, identity, mine, null)
    }

    /** Asks the TV to show its code, then waits for the owner to type it. */
    private fun startAndroidTvPairing(host: String, identity: AndroidTvIdentity, mine: Int, note: String?) {
        val session = try {
            AndroidTvPairing.begin(host, identity, DEVICE_NAME)
        } catch (e: IOException) {
            if (mine == generation) {
                _state.value = State.Failed("The TV didn't start pairing. Make sure it's on and tap Connect again.")
            }
            return
        }
        val current = ifCurrent(mine) {
            pairingAtv = session
            _state.value = State.NeedsPin(host, note, androidTv = true)
        }
        if (!current) session.close()
    }

    /** The owner typed the 6-character code the Android TV shows. */
    private fun submitAndroidTvCode(app: Context, session: AndroidTvPairing, pin: String) {
        val host = session.host
        val code = pin.trim()
        if (!AndroidTvCommands.isCode(code)) {
            _state.value = State.NeedsPin(host, "The code has 6 characters: numbers and the letters A to F.", androidTv = true)
            return
        }
        val mine = generation
        _state.value = State.Connecting(host) // the Pair button is gone, so a second tap can't send the code twice
        connectJob = scope.launch {
            try {
                submitAndroidTvCodeNow(app, session, host, code, mine)
            } catch (e: Throwable) {
                if (isActive && mine == generation) _state.value = State.Failed("Couldn't pair with the TV. Turn it on and tap Connect again.")
            }
        }
    }

    private suspend fun submitAndroidTvCodeNow(app: Context, session: AndroidTvPairing, host: String, code: String, mine: Int) {
        try {
            session.finish(code)
        } catch (e: AndroidTvBadCodeException) {
            if (mine == generation) {
                _state.value = State.NeedsPin(host, "That code isn't right. Check the TV and try again.", androidTv = true)
            }
            return
        } catch (e: IOException) {
            // The TV ended this pairing (wrong code, or it waited too long). It shows a new code after a fresh start.
            session.close()
            if (mine == generation) {
                pairingAtv = null
                startAndroidTvPairing(host, session.identity, mine, "That code didn't work. The TV shows a new code: type it here.")
            }
            return
        }
        if (!currentCoroutineContext().isActive || mine != generation) return
        val pinned = session.serverFingerprint
        prefs(app).edit().putString(KEY_ATV_PREFIX + host, pinned).apply()
        pairingAtv = null
        // The TV can take a moment before its remote service accepts the newly paired phone.
        var last: IOException? = null
        repeat(3) {
            try {
                openAndroidTv(host, session.identity, pinned, mine)
                return
            } catch (e: IOException) {
                last = e
                if (!currentCoroutineContext().isActive || mine != generation) return
                delay(1_000)
            }
        }
        if (mine == generation) {
            _state.value = State.Failed("Paired, but couldn't connect. Tap Connect again.")
        }
    }

    /** Opens the remote connection to a paired Android TV and waits until the TV is ready for keys. Throws if it can't. */
    private suspend fun openAndroidTv(host: String, identity: AndroidTvIdentity, pinned: String, mine: Int) {
        val link = AndroidTvLink.open(host, identity, pinned, { error -> linkClosed(mine, error) })
        var done = false
        try {
            if (mine != generation) throw IOException("Cancelled") // another Connect (or Cancel) came while this one was opening
            atvOpening = link // so Cancel can close it and end the wait
            val ready = link.awaitReady(ATV_READY_MS)
            if (mine == generation) atvOpening = null
            if (!ready) {
                val why = link.failure
                // Hung up on right after connecting (not just silent): the TV doesn't accept this phone.
                if (why != null && why !is java.net.SocketTimeoutException) throw AndroidTvDroppedUsException(why)
                throw IOException("The TV didn't get ready")
            }
            if (!currentCoroutineContext().isActive) return
            val current = ifCurrent(mine) {
                atv = link
                rememberKind(host, Kind.AndroidTv)
                _inputs.value = emptyList()
                publishApps(defaultInstalledApps())
                _state.value = State.Connected(host, Link.AndroidTv)
                startSender(mine)
            }
            if (!current) return
            done = true
            link.failure?.let { linkClosed(mine, it) } // it may have dropped just before it became the current one
        } finally {
            if (!done) link.close()
        }
    }

    /** The reader thread saw the connection end (the TV went off, left the network, or forgot this phone). */
    private fun linkClosed(mine: Int, error: Throwable) {
        lost(mine, error)
    }

    // --- Samsung and LG: the TV asks on its screen to allow this phone ---------------------------------------

    /** Keeps hold of a connection being made so Cancel can close it; one made after Cancel is closed at once. */
    private fun track(mine: Int): (Closeable) -> Unit = { socket -> if (mine != generation) socket.close() else openingSocket = socket }

    private suspend fun becomeConnected(link: TvSocketRemote, host: String, kind: Link, mine: Int) {
        val current = currentCoroutineContext().isActive && ifCurrent(mine) {
            openingSocket = null
            socketRemote = link
            rememberKind(host, if (kind == Link.Samsung) Kind.Samsung else Kind.Lg)
            if (link is LgTvLink) {
                link.onInputsLoaded = { list ->
                    if (mine == generation) {
                        _inputs.value = list
                        _foregroundAppId.value?.let(::updateActiveInputForApp)
                    }
                }
                link.onAppsLoaded = { list -> if (mine == generation) publishApps(list) }
                link.onForegroundApp = { appId ->
                    if (mine == generation) updateActiveInputForApp(appId)
                }
                link.onKeyboardFocus = { focused, isPassword ->
                    if (mine == generation) updateKeyboardFocus(focused, isPassword)
                }
            } else {
                _inputs.value = defaultTvInputs()
            }
            publishApps(defaultInstalledApps())
            _state.value = State.Connected(host, kind)
            startSender(mine)
            if (link is LgTvLink) enqueue { link.refreshMetadata() }
        }
        if (!current) link.close() else link.failure?.let { linkClosed(mine, it) }
    }

    private fun failedToConnect(e: IOException, hint: String = ""): State.Failed =
        State.Failed(
            (if (e is OwnerWaitTimeout) {
                "The TV didn't answer in time. If it asked to allow this phone, choose Allow and tap Connect again."
            } else if (e is java.net.SocketTimeoutException) {
                "The TV didn't answer. Check that it is on, and on the same Wi-Fi as this phone."
            } else {
                "Couldn't connect. Make sure the TV is on and connected to the same Wi-Fi."
            }) + hint,
        )

    /** One line in the activity record (Settings > Diagnostics shows it), so a TV that won't connect can be traced. */
    private fun note(text: String) {
        appContext?.let { mano.algo.caster.CrashLog.note(it, text) }
    }

    /**
     * A TV that already knows this phone connects at once. One that takes longer is most likely asking its owner (it forgot
     * the phone), so the screen then says what to do on the TV.
     */
    private fun hintAllowSoon(host: String, mine: Int): Job = scope.launch {
        delay(ALLOW_HINT_MS)
        // Only a TV that has taken the connection can be asking its owner; one that is off or away hasn't. (The connection
        // may only be taken after the first port timed out, so it is looked at again for a while.)
        repeat(HINT_CHECKS) {
            if (mine != generation || _state.value != State.Connecting(host)) return@launch
            val socket = openingSocket as? java.net.Socket
            if (socket != null && socket.isConnected && !socket.isClosed) {
                _state.compareAndSet(State.Connecting(host), State.Connecting(host, needsAllow = true)) // only if still just connecting
                return@launch
            }
            delay(500)
        }
    }

    private suspend fun samsungFlow(app: Context, host: String, mine: Int) {
        val store = prefs(app)
        for (attempt in 0..1) {
            val token = store.getString(KEY_SAMSUNG_TOKEN + host, null)
            val pinned = store.getString(KEY_SAMSUNG_PIN + host, null)
            if (token == null) _state.value = State.Connecting(host, needsAllow = true)
            val hint = if (token != null) hintAllowSoon(host, mine) else null
            try {
                val opened = SamsungTvLink.open(host, DEVICE_NAME, token, pinned, SamsungTvLink.ENDPOINTS, track(mine)) { e -> linkClosed(mine, e) }
                store.edit().apply {
                    opened.token?.let { putString(KEY_SAMSUNG_TOKEN + host, it) }
                    opened.fingerprint?.let { putString(KEY_SAMSUNG_PIN + host, it) }
                }.apply()
                becomeConnected(opened.link, host, Link.Samsung, mine)
                return
            } catch (e: TvRefusedException) {
                if (mine != generation) return
                openingSocket = null
                if (token != null && attempt == 0) { // the TV no longer knows this token: ask again
                    store.edit().remove(KEY_SAMSUNG_TOKEN + host).apply()
                    continue
                }
                _state.value = State.Failed("The TV didn't allow this phone. When it asks, choose Allow, then tap Connect again.")
                return
            } catch (e: IOException) {
                if (mine != generation) return
                openingSocket = null
                if (isPinMismatch(e) && attempt == 0) { // a different TV than the one paired (or it was reset): start over
                    store.edit().remove(KEY_SAMSUNG_TOKEN + host).remove(KEY_SAMSUNG_PIN + host).apply()
                    continue
                }
                _state.value = failedToConnect(e)
                return
            } finally {
                hint?.cancel()
            }
        }
    }

    private suspend fun lgFlow(app: Context, host: String, mine: Int) {
        val store = prefs(app)
        for (attempt in 0..1) {
            val key = store.getString(KEY_LG_KEY + host, null)
            val pinned = store.getString(KEY_LG_PIN + host, null)
            val preferSigned = store.getBoolean(KEY_LG_SIGNED + host, true)
            if (key == null) _state.value = State.Connecting(host, needsAllow = true)
            val hint = if (key != null) hintAllowSoon(host, mine) else null
            try {
                note("LG: connecting to the TV")
                val opened = LgTvLink.open(host, key, pinned, LgTvLink.ENDPOINTS, track(mine), { e -> linkClosed(mine, e) }, preferSigned)
                note("LG: connected and registered")
                store.edit().apply {
                    putString(KEY_LG_KEY + host, opened.clientKey)
                    putBoolean(KEY_LG_SIGNED + host, opened.usedSigned)
                    opened.fingerprint?.let { putString(KEY_LG_PIN + host, it) }
                }.apply()
                becomeConnected(opened.link, host, Link.Lg, mine)
                return
            } catch (e: TvRefusedException) {
                if (mine != generation) return
                openingSocket = null
                if (key != null && attempt == 0) { // the TV no longer knows this key: ask again
                    store.edit().remove(KEY_LG_KEY + host).remove(KEY_LG_SIGNED + host).apply()
                    continue
                }
                note("LG: the TV did not accept this phone (${e.message ?: ""})")
                _state.value = State.Failed("The TV didn't accept this phone. When it asks, choose Yes or Allow, then tap Connect again.")
                return
            } catch (e: IOException) {
                if (mine != generation) return
                openingSocket = null
                if (isPinMismatch(e) && attempt == 0) {
                    // Only the TLS cert pin changed (e.g. TV rebooted); keep the saved client-key so it doesn't re-prompt.
                    store.edit().remove(KEY_LG_PIN + host).apply()
                    continue
                }
                note("LG: failed - ${e.message ?: e.javaClass.simpleName}")
                _state.value = failedToConnect(e, " On an LG TV, make sure \"LG Connect Apps\" is on (Settings > Network).")
                return
            } finally {
                hint?.cancel()
            }
        }
    }

    // --- ADB -------------------------------------------------------------------------------------------------

    fun connectAdb(context: Context, rawHost: String) {
        if (!adbSupported) {
            _state.value = State.Failed("ADB needs Android 8 or newer. The normal Connect works on this phone.")
            return
        }
        val target = begin(context, rawHost) ?: return
        val host = target.host
        val app = context.applicationContext
        _state.value = State.Connecting(host, viaAdb = true)
        val mine = generation

        connectJob = scope.launch {
            var adb: Dadb? = null
            val gaveUp = AtomicBoolean(false)
            try {
                if (!reachable(target.host, target.port)) {
                    if (isActive && mine == generation) _state.value = State.Failed("Couldn't reach the TV. Is it on, with ADB debugging turned on?")
                    return@launch
                }
                // Socket timeout 0: the connection may sit idle for a long time between button presses.
                val opened = Dadb.create(target.host, target.port, keyPair(app), 3_000, 0)
                adb = opened
                opening = opened // so Cancel can close it and end the wait for Allow
                // The first command waits for the owner to tap Allow on the TV; closing the connection ends that wait.
                val patience = launch {
                    delay(APPROVAL_WAIT_MS)
                    gaveUp.set(true)
                    opened.close()
                    // The library connects lazily and can't be interrupted while it waits for Allow, so the screen gives up
                    // here; if the TV is allowed after all, the blocked call finds this out and is ignored.
                    ifCurrent(mine) {
                        if (_state.value is State.Connecting) {
                            _state.value = State.Failed("The TV didn't answer the \"Allow\" prompt in time. Try again and choose Allow on the TV.")
                        }
                    }
                }
                opened.shell("echo caster")
                patience.cancel()
                val current = isActive && !gaveUp.get() && ifCurrent(mine) {
                    opening = null
                    connection = opened
                    _inputs.value = emptyList()
                    publishApps(defaultInstalledApps())
                    _state.value = State.Connected(host, Link.Adb)
                    startSender(mine)
                }
                if (!current) {
                    // Cancelled while the answer was arriving: don't come back to life after the owner pressed Cancel.
                    opened.close()
                    return@launch
                }
            } catch (e: Throwable) {
                runCatching { adb?.close() }
                if (opening === adb) opening = null
                // After Cancel or a newer Connect this job is stale: stay quiet, the new state is already shown.
                if (!isActive || mine != generation) return@launch
                _state.value = State.Failed(
                    when {
                        gaveUp.get() -> "The TV didn't answer the \"Allow\" prompt in time. Try again and choose Allow on the TV."
                        e is AdbAuthException -> "The TV didn't accept this phone. Choose Allow when the TV asks."
                        else -> "Couldn't connect. Make sure ADB debugging is turned on in the TV's developer options."
                    },
                )
            }
        }
    }

    // --- Shared ----------------------------------------------------------------------------------------------

    private val _sleepTimerMinutes = MutableStateFlow(0)
    val sleepTimerMinutes: StateFlow<Int> = _sleepTimerMinutes.asStateFlow()
    private var sleepTimerJob: Job? = null

    /** Schedules a delayed POWER command on the currently connected TV. Pass 0 to cancel. */
    fun scheduleSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (minutes <= 0) {
            _sleepTimerMinutes.value = 0
            return
        }
        val mine = generation
        _sleepTimerMinutes.value = minutes
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0 && isActive && mine == generation) {
                delay(60_000L)
                remaining--
                _sleepTimerMinutes.value = remaining
            }
            if (isActive && mine == generation && _state.value is State.Connected) {
                key(TvKey.POWER)
            }
            _sleepTimerMinutes.value = 0
            sleepTimerJob = null
        }
    }

    fun disconnect() {
        synchronized(transition) { disconnectLocked() }
    }

    private fun disconnectLocked() {
        generation++
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerMinutes.value = 0
        reconnecting = false
        voiceHeld = false
        voiceJob?.cancel()
        voiceJob = null
        _voiceError.value = null
        holdWorks = true
        connectJob?.cancel()
        sender?.cancel()
        runCatching { opening?.close() }
        opening = null
        runCatching { connection?.close() }
        connection = null
        fire = null
        pairing = null
        runCatching { pairingAtv?.close() }
        pairingAtv = null
        runCatching { atvOpening?.close() }
        atvOpening = null
        runCatching { atv?.close() }
        atv = null
        runCatching { openingSocket?.close() }
        openingSocket = null
        runCatching { socketRemote?.close() }
        socketRemote = null
        holding.clear()
        closeVolume()
        _inputs.value = emptyList()
        _activeInputId.value = null
        _foregroundAppId.value = null
        _tvKeyboard.value = KeyboardInputState()
        _installedApps.value = emptyList()
        newQueue()
        pending.set(0)
        _state.value = State.Idle
    }

    private fun closeVolume() {
        volumeJob?.cancel()
        runCatching { volumeAdb?.close() }
        volumeAdb = null
        _volume.value = VolumeState.Off
    }

    /** After connecting to a Fire TV that had volume turned on before, bring it back without another tap. */
    private fun autoEnableVolume(host: String) {
        val app = appContext ?: return
        if (prefs(app).getBoolean(KEY_VOLUME_PREFIX + host, false)) enableVolume(app)
    }

    /** Fire TV: turns on volume by opening ADB to the same TV. The TV asks once to Allow this phone. */
    fun enableVolume(context: Context) {
        val link = fire ?: return
        if (!adbSupported) {
            _volume.value = VolumeState.Failed("Volume needs Android 8 or newer.")
            return
        }
        val app = context.applicationContext
        val mine = generation
        closeVolume()
        _volume.value = VolumeState.Waiting
        volumeJob = scope.launch {
            var adb: Dadb? = null
            val gaveUp = AtomicBoolean(false)
            try {
                if (!reachable(link.host, TvCommands.DEFAULT_PORT)) {
                    if (isActive && mine == generation) {
                        _volume.value = VolumeState.Failed(
                            "Couldn't reach ADB on the TV. Turn on ADB debugging in the TV's developer options first.",
                        )
                    }
                    return@launch
                }
                val opened = Dadb.create(link.host, TvCommands.DEFAULT_PORT, keyPair(app), 3_000, 0)
                adb = opened
                volumeAdb = opened // so Disconnect can close it while it waits for Allow
                val patience = launch {
                    delay(APPROVAL_WAIT_MS)
                    gaveUp.set(true)
                    opened.close()
                    ifCurrent(mine) { // see connectAdb: the wait can't be interrupted, so the screen gives up here
                        if (_volume.value == VolumeState.Waiting) {
                            _volume.value = VolumeState.Failed("The TV didn't answer the \"Allow\" prompt in time. Try again and choose Allow on the TV.")
                        }
                    }
                }
                opened.shell("echo caster")
                patience.cancel()
                if (!isActive || mine != generation || gaveUp.get()) {
                    opened.close()
                    if (volumeAdb === opened) volumeAdb = null
                    return@launch
                }
                prefs(app).edit().putBoolean(KEY_VOLUME_PREFIX + link.host, true).apply()
                _volume.value = VolumeState.Ready
            } catch (e: Throwable) {
                runCatching { adb?.close() }
                if (volumeAdb === adb) volumeAdb = null
                if (!isActive || mine != generation) return@launch
                _volume.value = VolumeState.Failed(
                    when {
                        gaveUp.get() -> "The TV didn't answer the \"Allow\" prompt in time. Try again and choose Allow on the TV."
                        e is AdbAuthException -> "The TV didn't accept this phone. Choose Allow when the TV asks."
                        else -> "Couldn't turn on volume. Check that the TV is on and try again."
                    },
                )
            }
        }
    }

    private fun sendVolume(code: Int) {
        val adb = volumeAdb ?: return
        if (_volume.value != VolumeState.Ready) return
        enqueue {
            try {
                shellGuarded(adb, TvCommands.key(code))
            } catch (e: Exception) {
                // Only volume is affected: the rest of the remote keeps working.
                runCatching { adb.close() }
                if (volumeAdb === adb) volumeAdb = null
                _volume.value = VolumeState.Failed("Volume stopped working. Turn it on again.")
            }
        }
    }

    private fun startSender(mine: Int) {
        sender?.cancel()
        pending.set(0)
        val queue = commands
        sender = scope.launch {
            for (task in queue) {
                val epoch = linkEpoch
                try {
                    task()
                    if (mine == generation) donePending() // a finished task of an old connection isn't counted
                } catch (e: FireTvHttpException) {
                    // The Fire TV answered, just not with a yes (typing with no text box, play with nothing to play): it is still there.
                    if (mine == generation) donePending()
                } catch (e: Throwable) {
                    // On a transient IO drop (e.g. TV closed an idle socket), try to reconnect seamlessly in-place
                    // and replay the failed button/command once before giving up.
                    val canRetry = isActive && mine == generation && isRecoverableDrop(e) && reconnectInPlace(mine, epoch)
                    if (canRetry) {
                        try {
                            task()
                            if (mine == generation) donePending()
                            continue
                        } catch (retryErr: FireTvHttpException) {
                            if (mine == generation) donePending()
                            continue
                        } catch (retryErr: Throwable) {
                            if (isActive) lost(mine, retryErr, allowReconnect = false)
                            break
                        }
                    }
                    // The TV went to sleep, left the network, turned ADB off or forgot this phone. (If the owner pressed
                    // Disconnect, this job was cancelled first and the screen already says so.)
                    if (isActive) lost(mine, e, allowReconnect = false)
                    break
                }
            }
        }
    }

    private fun isRecoverableDrop(error: Throwable): Boolean =
        error is IOException &&
            error !is FireTvAuthException &&
            error !is TvRefusedException &&
            !isPinMismatch(error)

    /** The connection ended by itself. Does nothing if it isn't the current one any more, or was already reported. */
    private fun lost(mine: Int, error: Throwable, allowReconnect: Boolean = true) {
        val connected = _state.value as? State.Connected
        // A reconnect already under way decides what happens next.
        if (allowReconnect && reconnecting && mine == generation) return
        if (allowReconnect && connected != null && mine == generation && isRecoverableDrop(error)) {
            val epoch = linkEpoch
            scope.launch {
                if (!reconnectInPlace(mine, epoch)) {
                    synchronized(transition) {
                        if (mine == generation && _state.value is State.Connected) lostLocked(error)
                    }
                }
            }
            return
        }
        synchronized(transition) {
            if (mine != generation || _state.value !is State.Connected) return
            lostLocked(error)
        }
    }

    /**
     * Attempts to silently re-establish the current TV connection (keeping [State.Connected] and the user's
     * current remote/numpad screen intact). Returns true if a live link is ready after this call.
     */
    private fun reconnectInPlace(mine: Int, failedEpoch: Int): Boolean = synchronized(reconnectLock) {
        if (mine != generation) return false
        if (failedEpoch != linkEpoch) return true // the link that failed has already been replaced
        val current = _state.value as? State.Connected ?: return false
        val app = appContext ?: return false
        if (reconnecting) return false
        reconnecting = true
        val ready = try {
            val host = current.host
            val link = current.link
            val store = prefs(app)
            LanNetwork.refresh(app)
            when (link) {
                Link.FireTv -> {
                    val f = FireTvLink(host, store.getString(KEY_TOKEN_PREFIX + host, null))
                    f.wake()
                    Thread.sleep(500)
                    if (mine != generation) return false
                    synchronized(transition) {
                        if (mine != generation) return false
                        fire = f
                    }
                    true
                }
                Link.Samsung -> {
                    val token = store.getString(KEY_SAMSUNG_TOKEN + host, null) ?: return false
                    val pinned = store.getString(KEY_SAMSUNG_PIN + host, null)
                    val opened = SamsungTvLink.open(host, DEVICE_NAME, token, pinned, SamsungTvLink.ENDPOINTS, track(mine)) { e -> linkClosed(mine, e) }
                    synchronized(transition) {
                        if (mine != generation) {
                            runCatching { opened.link.close() }
                            return false
                        }
                        openingSocket = null
                        runCatching { socketRemote?.close() }
                        socketRemote = opened.link
                    }
                    true
                }
                Link.Lg -> {
                    val key = store.getString(KEY_LG_KEY + host, null) ?: return false
                    val pinned = store.getString(KEY_LG_PIN + host, null)
                    val preferSigned = store.getBoolean(KEY_LG_SIGNED + host, true)
                    val opened = LgTvLink.open(host, key, pinned, LgTvLink.ENDPOINTS, track(mine), { e -> linkClosed(mine, e) }, preferSigned)
                    val newLink = opened.link
                    synchronized(transition) {
                        if (mine != generation) {
                            runCatching { newLink.close() }
                            return false
                        }
                        openingSocket = null
                        runCatching { socketRemote?.close() }
                        newLink.onInputsLoaded = { list ->
                            if (mine == generation) {
                                _inputs.value = list
                                _foregroundAppId.value?.let(::updateActiveInputForApp)
                            }
                        }
                        newLink.onAppsLoaded = { list -> if (mine == generation) publishApps(list) }
                        newLink.onForegroundApp = { appId ->
                            if (mine == generation) updateActiveInputForApp(appId)
                        }
                        newLink.onKeyboardFocus = { focused, isPassword ->
                            if (mine == generation) updateKeyboardFocus(focused, isPassword)
                        }
                        socketRemote = newLink
                    }
                    enqueue { newLink.refreshMetadata() }
                    true
                }
                Link.AndroidTv -> {
                    val pinned = store.getString(KEY_ATV_PREFIX + host, null) ?: return false
                    val identity = AndroidTvIdentity.loadOrCreate(app.filesDir)
                    val opened = AndroidTvLink.open(host, identity, pinned, { error -> linkClosed(mine, error) })
                    if (mine != generation) {
                        runCatching { opened.close() }
                        return false
                    }
                    atvOpening = opened
                    val ready = opened.awaitReady(ATV_READY_MS)
                    if (mine == generation) atvOpening = null
                    if (!ready || mine != generation) {
                        runCatching { opened.close() }
                        return false
                    }
                    synchronized(transition) {
                        if (mine != generation) {
                            runCatching { opened.close() }
                            return false
                        }
                        runCatching { atv?.close() }
                        atv = opened
                    }
                    true
                }
                Link.Adb -> {
                    if (!adbSupported) return false
                    val target = TvCommands.parseTarget(host) ?: return false
                    val opened = Dadb.create(target.host, target.port, keyPair(app), 3_000, 0)
                    opening = opened
                    try {
                        shellGuarded(opened, "echo caster")
                    } catch (t: Throwable) {
                        runCatching { opened.close() }
                        if (opening === opened) opening = null
                        return false
                    }
                    synchronized(transition) {
                        if (mine != generation) {
                            runCatching { opened.close() }
                            return false
                        }
                        opening = null
                        runCatching { connection?.close() }
                        connection = opened
                    }
                    true
                }
            }
        } catch (_: Throwable) {
            false
        } finally {
            reconnecting = false
        }
        if (ready) linkEpoch++
        ready
    }

    private fun lostLocked(error: Throwable) {
        val link = fire
        // A TV that refuses the token has forgotten this phone: drop the saved pairing so the next connect asks for a code.
        if (error is FireTvAuthException && link != null) {
            appContext?.let { prefs(it).edit().remove(KEY_TOKEN_PREFIX + link.host).apply() }
        }
        runCatching { connection?.close() }
        connection = null
        fire = null
        runCatching { atv?.close() }
        atv = null
        runCatching { socketRemote?.close() }
        socketRemote = null
        sender?.cancel() // when the connection ended on the reader's side, the sender is still waiting for buttons
        closeVolume()
        newQueue()
        pending.set(0)
        _state.value = State.Failed(
            if (error is FireTvAuthException && link != null) "The TV has forgotten this phone. Connect again and enter the new code."
            else "Lost the connection to the TV. Connect again.",
        )
    }

    /**
     * Runs [command] on the TV. The ADB connection has no read timeout (it sits idle between presses), so a TV that went
     * to sleep or left the network would make this wait forever and freeze every later button. A watchdog closes the
     * connection after [SHELL_DEADLINE_MS], which turns the wait into an error that is handled like any lost connection.
     */
    private fun shellGuarded(adb: Dadb, command: String): AdbShellResponse {
        val guard = scope.launch {
            delay(SHELL_DEADLINE_MS)
            runCatching { adb.close() }
        }
        try {
            return adb.shell(command)
        } finally {
            guard.cancel()
        }
    }

    private fun enqueue(task: suspend () -> Unit) {
        pending.incrementAndGet()
        if (!commands.trySend(task).isSuccess) donePending() // the connection just ended
    }

    private fun donePending() {
        pending.updateAndGet { if (it > 0) it - 1 else 0 }
    }

    /** Throws away what is still queued and starts a fresh queue for the next connection. */
    private fun newQueue() {
        commands.cancel()
        commands = Channel(Channel.UNLIMITED)
    }

    /** Runs [block] (the moment a connection becomes the current one) unless it was cancelled meanwhile. Returns whether it ran. */
    private inline fun ifCurrent(mine: Int, block: () -> Unit): Boolean = synchronized(transition) {
        if (mine != generation) return false
        block()
        true
    }

    /** True when button [code] does something on the connected TV (the Fire TV service has no volume or Enter, for example). */
    fun supportsKey(link: Link, code: Int) = link != Link.FireTv || FireTvCommands.supports(code)

    /** Switches the TV's active input/port (for LG via SSAP; for other TVs opens/cycles input). */
    fun switchInput(input: TvInput) {
        val remote = socketRemote
        if (remote is LgTvLink) {
            _activeInputId.value = input.id
            enqueue { remote.switchInput(input.id) }
            return
        }
        if (remote != null) {
            _activeInputId.value = input.id
            enqueue { remote.press(TvKey.TV_INPUT) }
            return
        }
        val androidTv = atv
        if (androidTv != null) {
            _activeInputId.value = input.id
            enqueue { androidTv.key(TvKey.TV_INPUT) }
            return
        }
        val adb = connection
        if (adb != null) {
            _activeInputId.value = input.id
            enqueue { shellGuarded(adb, TvCommands.key(TvKey.TV_INPUT)) }
        }
    }

    /** Launches an app by its protocol ID (LG/Samsung) or falls back to [TvApp] if present. */
    fun launchAppById(appId: String, fallback: TvApp? = null) {
        val remote = socketRemote
        if (remote != null && fallback == null) {
            enqueue { remote.launchApp(appId) }
            return
        }
        if (fallback != null) {
            launchApp(fallback)
        } else {
            val adb = connection
            if (adb != null) {
                enqueue { shellGuarded(adb, "monkey -p $appId -c android.intent.category.LAUNCHER 1") }
            }
        }
    }

    private fun updateActiveInputForApp(appId: String) {
        _foregroundAppId.value = appId
        val list = _inputs.value
        val match = list.firstOrNull { it.appId == appId }
            ?: if (appId == "com.webos.app.livetv") list.firstOrNull { it.kind == TvInput.InputKind.LIVE_TV } else null
        // Clear activeInputId when switching to an OTT app or TV Home/OS UI so full controls re-enable.
        _activeInputId.value = match?.id
    }

    private fun updateKeyboardFocus(focused: Boolean, isPassword: Boolean) {
        val prev = _tvKeyboard.value
        _tvKeyboard.value = KeyboardInputState(
            focused = focused,
            isPassword = isPassword,
            seq = if (focused && !prev.focused) prev.seq + 1 else prev.seq,
        )
    }

    private fun defaultTvInputs(): List<TvInput> = listOf(
        TvInput("tv", "Live TV", TvInput.InputKind.LIVE_TV, connected = true),
        TvInput("stb", "Set-top Box (DTH)", TvInput.InputKind.STB, connected = true),
        TvInput("hdmi1", "HDMI 1", TvInput.InputKind.HDMI, connected = true),
        TvInput("hdmi2", "HDMI 2", TvInput.InputKind.HDMI, connected = false),
        TvInput("hdmi3", "HDMI 3", TvInput.InputKind.HDMI, connected = false),
    )

    private fun defaultInstalledApps(): List<InstalledTvApp> =
        TvApp.entries.map { InstalledTvApp(id = it.androidPackage, title = it.title, fallbackApp = it) }

    /** Saves a custom app order and re-sorts the current installed-apps list immediately. */
    fun setAppsOrder(orderedIds: List<String>) {
        appContext?.let { saveAppOrder(it, orderedIds) }
        _hasCustomAppOrder.value = orderedIds.isNotEmpty()
        val base = rawInstalledApps.ifEmpty { _installedApps.value }
        _installedApps.value = sortInstalledApps(base, orderedIds)
    }

    /** Clears any saved custom app order and falls back to alphabetical sorting. */
    fun resetAppsOrder() {
        appContext?.let { prefs(it).edit().remove(KEY_APP_ORDER).apply() }
        _hasCustomAppOrder.value = false
        val base = rawInstalledApps.ifEmpty { _installedApps.value }
        _installedApps.value = sortInstalledApps(base, emptyList())
    }

    private fun publishApps(apps: List<InstalledTvApp>) {
        rawInstalledApps = apps
        val order = appContext?.let(::loadAppOrder).orEmpty()
        _hasCustomAppOrder.value = order.isNotEmpty()
        _installedApps.value = sortInstalledApps(apps, order)
    }

    private fun sortInstalledApps(apps: List<InstalledTvApp>, orderIds: List<String>): List<InstalledTvApp> {
        if (orderIds.isEmpty()) return apps.sortedBy { it.title.lowercase() }
        val rank = HashMap<String, Int>(orderIds.size)
        orderIds.forEachIndexed { index, id -> rank.putIfAbsent(id, index) }
        return apps.sortedWith(
            compareBy<InstalledTvApp> { rank[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.title.lowercase() },
        )
    }

    private fun loadAppOrder(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_APP_ORDER, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun saveAppOrder(context: Context, orderedIds: List<String>) {
        val arr = org.json.JSONArray()
        orderedIds.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_APP_ORDER, arr.toString()).apply()
    }

    /** One press of [code]. With [repeating] (a held button) a press is skipped while the TV is still catching up. */
    fun key(code: Int, repeating: Boolean = false) {
        if (repeating && pending.get() >= 1) return // one at a time: an even pace instead of bursts and gaps
        val connectedLink = (_state.value as? State.Connected)?.link ?: return
        // A held fast-forward would keep asking the TV to speed up; only a single press is sent there.
        if (repeating && connectedLink != Link.Adb && (code == TvKey.FAST_FORWARD || code == TvKey.REWIND)) return
        if (connectedLink == Link.FireTv && (code == TvKey.VOLUME_UP || code == TvKey.VOLUME_DOWN || code == TvKey.MUTE)) {
            sendVolume(code)
            return
        }
        if (connectedLink == Link.FireTv && !FireTvCommands.supports(code)) return
        if ((connectedLink == Link.Samsung || connectedLink == Link.Lg) && socketRemote?.supports(code) == false) return
        // Resolve the active link inside the queued task so a seamless reconnect-in-place replays on the new socket.
        enqueue {
            val link = fire
            val androidTv = atv
            val remote = socketRemote
            val adb = connection
            when {
                link != null -> if (FireTvCommands.supports(code)) sendPress(link, code)
                androidTv != null -> androidTv.key(code)
                remote != null -> if (remote.supports(code)) remote.press(code)
                adb != null -> shellGuarded(adb, TvCommands.key(code))
            }
        }
    }

    /**
     * One complete press of [code] on a Fire TV. Fast-forward and rewind are sent as down and then up: a "down" alone is a
     * button that is never let go, which makes the TV scan faster and faster.
     * On a transient network hiccup the press is retried once before propagating the error.
     */
    private fun sendPress(link: FireTvLink, code: Int) {
        val press = FireTvCommands.forKey(code) ?: return
        // Retry once on a transient connection failure (e.g. brief Wi-Fi blip) before giving up.
        var lastEx: Exception? = null
        for (attempt in 0..1) {
            try {
                link.send(press)
                lastEx = null
                break
            } catch (e: FireTvHttpException) {
                throw e // TV answered with an error — no retry needed
            } catch (e: FireTvAuthException) {
                throw e // auth failure — no retry
            } catch (e: Exception) {
                lastEx = e
                if (attempt == 0) Thread.sleep(300) // brief pause before the retry
            }
        }
        lastEx?.let { throw it }
        if (code == TvKey.FAST_FORWARD || code == TvKey.REWIND) {
            try {
                FireTvCommands.hold(code, down = false)?.let { link.send(it) }
            } catch (e: FireTvHttpException) {
                // This TV takes no key up; the press itself already went through.
            } catch (_: Exception) {
                // Key-up failed transiently; the TV's own timeout will release it.
            }
        }
    }

    /**
     * [code] held down, like a hold on the real remote (Home opens the quick menu, OK on an app shows its options). With ADB this is one command; on a
     * Fire TV it is key down, a pause, then key up. A TV that doesn't take key down/up gets an ordinary press instead.
     */
    fun longPress(code: Int) {
        val link = fire
        val androidTv = atv
        val remote = socketRemote
        val adb = connection
        when {
            remote != null -> if (remote.supports(code)) enqueue { remote.longPress(code) }
            androidTv != null -> enqueue {
                androidTv.key(code, AndroidTvCommands.START_LONG)
                Thread.sleep(LONG_PRESS_MS) // the sender runs on its own IO thread; later buttons wait this one second
                androidTv.key(code, AndroidTvCommands.END_LONG)
            }
            link != null -> {
                val down = FireTvCommands.longPress(code, down = true)
                val up = FireTvCommands.longPress(code, down = false)
                if (down == null || up == null) {
                    key(code)
                    return
                }
                enqueue {
                    try {
                        link.send(down)
                    } catch (e: FireTvHttpException) {
                        sendPress(link, code) // the best this TV allows
                        return@enqueue
                    }
                    Thread.sleep(LONG_PRESS_MS) // the sender runs on its own IO thread; later buttons wait this one second
                    try {
                        link.send(up)
                    } catch (e: FireTvHttpException) {
                        // Only the release failed; the key is let go by the TV's own timeout.
                    }
                }
            }
            adb != null -> enqueue {
                val answer = shellGuarded(adb, TvCommands.longPress(code))
                // Older Fire OS doesn't know the "hold" option and prints its usage instead: press the key once then.
                if (answer.exitCode != 0 || answer.allOutput.contains("Usage", ignoreCase = true)) {
                    shellGuarded(adb, TvCommands.key(code))
                }
            }
        }
    }

    /**
     * A direction pressed and kept down, on a Fire TV: sends "key down" now and "key up" from [holdEnd], and the TV repeats
     * the move by itself. Returns false when that isn't possible (not a Fire TV, not a direction, or this TV didn't take
     * it), and the caller then repeats single presses instead.
     */
    fun holdStart(code: Int): Boolean {
        val link = fire ?: return false
        if (!holdWorks) return false
        val down = FireTvCommands.hold(code, down = true) ?: return false
        val id = holdIds.incrementAndGet()
        holding[code] = id
        enqueue {
            try {
                link.send(down)
            } catch (e: FireTvHttpException) {
                // The TV answered but doesn't take held keys: remember it, and move once the ordinary way.
                // (A TV that doesn't answer at all is a lost connection and is handled as one.)
                holdWorks = false
                holding.remove(code, id)
                sendPress(link, code)
            }
        }
        val mine = generation
        scope.launch {
            delay(HOLD_LIMIT_MS)
            // Only this very hold: a newer press of the same direction has its own timer.
            if (mine == generation && holding[code] == id) holdEnd(code)
        }
        return true
    }

    /** The held direction was let go: tells the TV to stop. Does nothing if [code] isn't the one held. */
    fun holdEnd(code: Int) {
        if (holding.remove(code) == null) return
        val link = fire ?: return
        val up = FireTvCommands.hold(code, down = false) ?: return
        enqueue {
            try {
                link.send(up)
            } catch (e: FireTvHttpException) {
                // The TV answered with an error to the stop only; nothing more to do.
            }
        }
    }

    /**
     * Android TV: the owner is holding the microphone button. The TV's voice assistant is opened (the search key) and the
     * phone's microphone is streamed to it until [voiceEnd]. Returns false when this can't start (not an Android TV, or the
     * microphone isn't allowed yet).
     */
    fun voiceStart(): Boolean {
        val link = atv ?: return false
        val app = appContext ?: return false
        if (androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return false
        voiceHeld = true
        // The session of the last press is still open and taking sound: this press carries on with it. One that is already
        // being closed can't be joined, so it gets a session of its own.
        if (voiceJob?.isActive == true && !voiceEnding) return true
        _voiceError.value = null
        voiceEnding = false
        val serial = ++voiceSerial
        val mine = generation
        voiceJob = scope.launch {
            val latest = { serial == voiceSerial && mine == generation }
            try {
                val session = link.startVoice(VOICE_BEGIN_MS)
                if (session == null) {
                    if (latest()) _voiceError.value = "This TV didn't open its voice assistant."
                    return@launch
                }
                try {
                    val keepGoing = {
                        val go = voiceHeld && mine == generation
                        if (!go && serial == voiceSerial) voiceEnding = true // from here a new press starts its own session
                        go
                    }
                    if (keepGoing()) VoiceRecorder.record(keepGoing) { link.sendVoice(session, it) }
                } finally {
                    if (serial == voiceSerial) voiceEnding = true
                    runCatching { link.endVoice(session) }
                }
            } catch (e: Throwable) {
                // Only the voice ends: the rest of the remote keeps working.
                if (latest()) _voiceError.value = "Voice stopped: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return true
    }

    /** The microphone button was let go. */
    fun voiceEnd() {
        voiceHeld = false
    }

    /** The text box on the phone changed from [old] to [new]: do the same edit on the TV, as it is typed. */
    fun typed(old: String, new: String) {
        val link = fire
        val androidTv = atv
        val remote = socketRemote
        val adb = connection
        when {
            remote != null -> enqueue { remote.typed(old, new) }
            androidTv != null -> AndroidTvKeys.edit(old, new).forEach { code -> enqueue { androidTv.key(code) } }
            // The Fire TV takes the whole text, so what is sent is always the full box (and a backspace is just a shorter text).
            link != null -> enqueue { link.send(FireTvCommands.text(new)) }
            adb != null -> TvCommands.edit(old, new).forEach { command -> enqueue { shellGuarded(adb, command) } }
        }
    }

    /** Opens [url] on the TV (ADB, Android TV, Samsung or LG). */
    fun openUrl(url: String) {
        val remote = socketRemote
        if (remote != null) {
            enqueue { remote.openUrl(url) }
            return
        }
        val androidTv = atv
        if (androidTv != null) {
            enqueue { androidTv.openLink(url) }
            return
        }
        val adb = connection ?: return
        enqueue { shellGuarded(adb, TvCommands.openUrl(url)) }
    }

    /** Launches a popular streaming app on the connected TV. */
    fun launchApp(app: TvApp) {
        val remote = socketRemote
        if (remote != null) {
            val isSamsung = (state.value as? State.Connected)?.link == Link.Samsung
            val appId = if (isSamsung) app.samsungAppId else app.lgAppId
            enqueue { remote.launchApp(appId) }
            return
        }
        val androidTv = atv
        if (androidTv != null) {
            enqueue { androidTv.openLink(app.url) }
            return
        }
        val adb = connection
        if (adb != null) {
            enqueue {
                shellGuarded(adb, "monkey -p ${app.androidPackage} -c android.intent.category.LAUNCHER 1 || " + TvCommands.openUrl(app.url))
            }
            return
        }
        openUrl(app.url)
    }

    /** Moves the pointer on a pointer-capable TV (such as LG webOS). */
    fun pointerMove(dx: Int, dy: Int, drag: Boolean = false) {
        val remote = socketRemote ?: return
        enqueue { remote.pointerMove(dx, dy, drag) }
    }

    /** Clicks at the current pointer position. */
    fun pointerClick() {
        val remote = socketRemote ?: return
        enqueue { remote.pointerClick() }
    }

    /** Fire TV: opens the TV's browser; the address then has to be typed with the keyboard. */
    fun openBrowser() {
        val link = fire ?: return
        enqueue { link.send(FireTvCommands.openBrowser()) }
    }

    /** Looks for other devices on this phone's network that answer like a TV remote service (usually only the TV). */
    fun scan(context: Context) {
        if (_scanning.value) return
        LanNetwork.refresh(context)
        val own = NetworkUtils.resolveLocalIpv4(context.applicationContext)?.hostAddress ?: run {
            _state.value = State.Failed("Connect the phone to Wi-Fi first.")
            return
        }
        _scanning.value = true
        _found.value = emptyList()
        TvDiscovery.scan(context)
        scope.launch {
            val ssdpJob = launch {
                TvDiscovery.devices.collect { ssdpList ->
                    if (ssdpList.isNotEmpty()) {
                        val existing = _found.value.associateBy { it.address }.toMutableMap()
                        for (d in ssdpList) {
                            if (d.host != own && d.host !in existing) {
                                existing[d.host] = FoundDevice(d.host, d.kindHint)
                            }
                        }
                        _found.value = existing.values.toList()
                    }
                }
            }
            try {
                val prefix = own.substringBeforeLast('.')
                val gate = Semaphore(48) // (the IO threads are 64: this leaves room for everything else the app does)
                // Every address is asked on each kind of TV's remote port; one that answers on any of them is listed.
                val ports = listOf(
                    AndroidTvCommands.PAIR_PORT, FireTvCommands.WAKE_PORT, SamsungTvCommands.SECURE_PORT,
                    LgTvCommands.SECURE_PORT, LgTvCommands.PLAIN_PORT, TvCommands.DEFAULT_PORT,
                )
                val kindForPort = mapOf(
                    FireTvCommands.WAKE_PORT to "Fire TV",
                    AndroidTvCommands.PAIR_PORT to "Android TV",
                    SamsungTvCommands.SECURE_PORT to "Samsung",
                    LgTvCommands.SECURE_PORT to "LG",
                    LgTvCommands.PLAIN_PORT to "LG",
                    TvCommands.DEFAULT_PORT to "ADB",
                )
                val kindPriority = listOf("Fire TV", "Android TV", "Samsung", "LG", "ADB")
                val hits = (1..254).flatMap { n ->
                    val host = "$prefix.$n"
                    if (host == own) emptyList() else ports.map { port ->
                        async {
                            val responded = gate.withPermit {
                                reachable(host, port, 300) && (port != FireTvCommands.WAKE_PORT || answersPlainHttp(host, port))
                            }
                            if (responded) Pair(host, port) else null
                        }
                    }
                }.awaitAll().filterNotNull()
                    .groupBy { it.first }
                    .map { (host, results) ->
                        val kind = results.mapNotNull { kindForPort[it.second] }
                            .minByOrNull { kindPriority.indexOf(it).takeIf { it >= 0 } ?: Int.MAX_VALUE }
                        FoundDevice(host, kind)
                    }
                val merged = _found.value.associateBy { it.address }.toMutableMap()
                for (hit in hits) {
                    merged[hit.address] = hit
                }
                _found.value = merged.values.toList()
            } finally {
                ssdpJob.cancel()
                _scanning.value = false
            }
        }
    }

    /** A Fire TV answers plain HTTP on its wake-up port; a Chromecast has the same port open but speaks TLS there. */
    private fun answersPlainHttp(host: String, port: Int): Boolean = try {
        val connection = LanNetwork.open(URL("http://$host:$port/")) as HttpURLConnection
        try {
            connection.connectTimeout = 1_000
            connection.readTimeout = 1_000
            connection.responseCode // any answer will do, even an error page
            true
        } finally {
            connection.disconnect()
        }
    } catch (e: IOException) {
        false
    }

    private fun looksLikeFireTv(host: String): Boolean =
        reachable(host, FireTvCommands.WAKE_PORT, ATV_PROBE_MS) && answersPlainHttp(host, FireTvCommands.WAKE_PORT)

    private fun reachable(host: String, port: Int, timeoutMs: Int = 2_000): Boolean =
        runCatching { Socket().use { LanNetwork.bind(it); it.connect(InetSocketAddress(host, port), timeoutMs) } }.isSuccess

    /** This phone's identity for ADB: made once, then reused so the TV's "Always allow" keeps working. */
    private fun keyPair(context: Context): AdbKeyPair = synchronized(keyLock) { // one at a time: two writers could leave a mismatched pair
        val privateKey = File(context.filesDir, "adb_key")
        val publicKey = File(context.filesDir, "adb_key.pub")
        if (privateKey.exists() && publicKey.exists()) {
            runCatching { AdbKeyPair.read(privateKey, publicKey) }.getOrNull()?.let { return it }
        }
        // Missing or unreadable (half-written, damaged): make a new one. The TV will ask to Allow again.
        AdbKeyPair.generate(privateKey, publicKey)
        AdbKeyPair.read(privateKey, publicKey)
    }

    private val keyLock = Any()
}
