package mano.algo.caster.cast

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineExceptionHandler
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import mano.algo.caster.server.PairingManager
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastDevice
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.MediaTrack
import mano.algo.caster.server.ResumeStore
import mano.algo.caster.server.SubtitleFinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import mano.algo.caster.server.MediaServerService
import mano.algo.caster.server.NetworkUtils
import mano.algo.caster.server.ServerState
import org.json.JSONArray
import org.json.JSONObject

/**
 * Plays a video from this phone on a Chromecast. The Chromecast fetches the file itself from the phone's media
 * server, so casting works only while sharing is on and both are on the same network. The phone is just the
 * remote: pausing, or locking the screen, doesn't interrupt the stream.
 */
object CastController {
    /** [device] is the connected Chromecast's name; [title] what it is playing or loading. */
    data class State(
        val available: Boolean = true,
        val device: String? = null,
        val title: String? = null,
        val playing: Boolean = false,
        val error: String? = null,
        /** The id the Cast library gives the connected Chromecast (what [recent] remembers it by). */
        val deviceId: String? = null,
        val kind: String = "v",
        val currentIndex: Int = 0,
        val totalCount: Int = 0,
        val muted: Boolean = false,
        val positionSec: Int = 0,
        val durationSec: Int = 0,
        val connecting: Boolean = false,
    )

    data class CastItem(val id: Long, val name: String, val kind: String = "v")

    private val _playlist = MutableStateFlow<List<CastItem>>(emptyList())
    val playlist: StateFlow<List<CastItem>> = _playlist.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentKind = MutableStateFlow("v")
    val currentKind: StateFlow<String> = _currentKind.asStateFlow()

    private var lastBaseUrl: String = ""

    /** A Chromecast that was connected before. */
    data class Recent(val id: String, val name: String)

    private const val TOKEN_LABEL = PairingManager.CHROMECAST_LABEL

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private const val PREFS = "caster_cast"
    private const val KEY_RECENT = "recent"
    private const val KEY_DIRECT_HOSTS = "direct_hosts"
    private const val RECENT_MAX = 6

    private val _recent = MutableStateFlow<List<Recent>>(emptyList())

    /** Chromecasts connected before, the newest first. */
    val recent: StateFlow<List<Recent>> = _recent.asStateFlow()

    private val _nearby = MutableStateFlow<Set<String>>(emptySet())

    /** The ids of the Chromecasts answering on this Wi-Fi right now (looked for while the Chromecast card is on screen). */
    val nearby: StateFlow<Set<String>> = _nearby.asStateFlow()

    private val _directDevices = MutableStateFlow<List<DirectCastDevice>>(emptyList())

    /** Chromecasts found directly on the local subnet (used on a phone's hotspot, where Google's scanner sees nothing). */
    val directDevices: StateFlow<List<DirectCastDevice>> = _directDevices.asStateFlow()

    private val _scanningDirect = MutableStateFlow(false)
    val scanningDirect: StateFlow<Boolean> = _scanningDirect.asStateFlow()

    private data class PendingReconnect(
        val deviceId: String,
        val deviceName: String,
        val items: List<CastItem>,
        val index: Int,
        val positionSec: Int,
        val baseUrl: String,
        val muted: Boolean,
        val autoReattach: Boolean = false,
    )

    @Volatile private var pendingReconnect: PendingReconnect? = null
    @Volatile private var userStopping = false
    @Volatile private var autoReconnectAttempts = 0
    private const val MAX_AUTO_RECONNECT = 3
    @Volatile private var transcodeFallbackId: Long? = null
    @Volatile private var transcodeFallbackStage: Int = 0 // 0=auto, 1=transcode original, 2=transcode 1080p
    @Volatile private var selectedAudioTrackIndex: Int = -1

    private var appContext: Context? = null
    private var router: MediaRouter? = null

    private var castContext: CastContext? = null
    private var client: RemoteMediaClient? = null
    @Volatile private var directSession: DirectCastSession? = null
    private var directHosts: MutableMap<String, String> = mutableMapOf()

    private val mediaCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = refresh()
        override fun onMetadataUpdated() = refresh()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = attach(session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = attach(session)
        override fun onSessionEnded(session: CastSession, error: Int) {
            val wasUserStopping = userStopping
            userStopping = false
            val current = _state.value
            var pending = pendingReconnect
            if (pending == null &&
                !wasUserStopping &&
                error != 0 &&
                current.deviceId != null &&
                MediaServerService.state.value is ServerState.Running &&
                autoReconnectAttempts < MAX_AUTO_RECONNECT
            ) {
                autoReconnectAttempts++
                appContext?.let {
                    mano.algo.caster.CrashLog.note(it, "Cast session ended (error=$error), reconnecting ($autoReconnectAttempts/$MAX_AUTO_RECONNECT)")
                }
                pending = buildPendingReconnect(current, autoReattach = true)
                pendingReconnect = pending
            }
            detach()
            if (pending != null) {
                val target = pending
                background.launch(Dispatchers.Main) {
                    if (target.autoReattach) delay(1_200L)
                    connectPendingRoute(target)
                }
            }
        }
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            pendingReconnect = null
            _state.value = _state.value.copy(error = "Couldn't connect to the Chromecast. Try again.")
        }
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            pendingReconnect = null
            detach()
        }
        override fun onSessionSuspended(session: CastSession, reason: Int) {
            appContext?.let { mano.algo.caster.CrashLog.note(it, "Cast session suspended (reason=$reason)") }
        }
    }

    /** Safe to call often. Without Google Play services the Cast library can't start, so Chromecast is reported unavailable. */
    fun init(context: Context) {
        if (castContext != null) {
            if (client == null && directSession == null) {
                castContext?.sessionManager?.currentCastSession?.let(::attach)
            }
            return
        }
        if (appContext == null) {
            appContext = context.applicationContext
            _recent.value = loadRecent(context.applicationContext)
            directHosts = loadDirectHosts(context.applicationContext)
        }
        val cc = runCatching { CastContext.getSharedInstance(context.applicationContext) }.getOrNull()
        if (cc == null) {
            _state.value = State(available = false)
            return
        }
        castContext = cc
        cc.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        cc.sessionManager.currentCastSession?.let(::attach)
    }

    private fun attach(session: CastSession) {
        directSession?.let { old ->
            directSession = null
            background.launch { runCatching { old.closeQuietly() } }
        }
        client?.unregisterCallback(mediaCallback)
        client?.removeProgressListener(progress)
        client = session.remoteMediaClient?.also {
            it.registerCallback(mediaCallback)
            it.addProgressListener(progress, 1_000L)
        }
        val device = session.castDevice
        if (device != null) {
            rememberDevice(device.deviceId, device.friendlyName ?: "Chromecast")
            @Suppress("DEPRECATION")
            device.inetAddress?.hostAddress?.takeIf { it.isNotBlank() }?.let { host ->
                saveDirectHost(device.deviceId, host)
            }
        }
        autoReconnectAttempts = 0
        _state.value = State(device = device?.friendlyName ?: "Chromecast", deviceId = device?.deviceId)
        val pending = pendingReconnect
        val ctx = appContext
        if (pending != null && ctx != null && client != null) {
            pendingReconnect = null
            if (pending.autoReattach && hasLoadedMedia()) {
                refresh()
            } else {
                restorePlayback(ctx, pending)
            }
        } else {
            refresh()
        }
    }

    private fun detach() {
        client?.removeProgressListener(progress)
        client?.unregisterCallback(mediaCallback)
        client = null
        if (directSession == null && pendingReconnect == null) _state.value = State()
    }

    private fun refresh() {
        val c = client ?: return
        val status = c.mediaStatus
        val failed = status?.playerState == MediaStatus.PLAYER_STATE_IDLE &&
            status.idleReason == MediaStatus.IDLE_REASON_ERROR
        if (failed) convertAfterFailure(c.mediaInfo?.contentId.orEmpty())
        val title = c.mediaInfo?.metadata?.getString(MediaMetadata.KEY_TITLE)
        val isMuted = runCatching { castContext?.sessionManager?.currentCastSession?.isMute }.getOrNull() ?: _state.value.muted
        val offset = offsetOf(c.mediaInfo?.contentId)
        val posSec = (c.approximateStreamPosition / 1000L).toInt().coerceAtLeast(0) + offset
        val durSec = fullDurationSec(c.mediaInfo?.contentId, ((c.mediaInfo?.streamDuration ?: 0L) / 1000L).toInt())
        _state.value = _state.value.copy(
            title = title ?: _state.value.title,
            kind = _currentKind.value,
            currentIndex = _currentIndex.value,
            totalCount = _playlist.value.size,
            muted = isMuted,
            positionSec = posSec,
            durationSec = if (durSec > 0) durSec else _state.value.durationSec,
            // Buffering and loading count as playing, so the button reads "Pause" rather than "Play" while it starts.
            playing = status?.playerState.let {
                it == MediaStatus.PLAYER_STATE_PLAYING || it == MediaStatus.PLAYER_STATE_BUFFERING || it == MediaStatus.PLAYER_STATE_LOADING
            },
            error = if (failed) "The Chromecast couldn't play this media. Its format may not be supported." else null,
        )
    }

    private fun hasActiveConnection(): Boolean = client != null || (directSession != null && !_state.value.connecting)

    private fun notConnectedMessage(): String =
        if (directSession != null && _state.value.connecting) {
            "Still connecting to the Chromecast. Try again in a moment."
        } else {
            "Not connected to a Chromecast. Choose one first."
        }

    /**
     * Starts [name] on the connected Chromecast. [baseUrl] is the media server's address (an IP, because a
     * Chromecast can't resolve `.local` names). Returns false when no Chromecast is connected.
     */
    fun cast(context: Context, id: Long, name: String, baseUrl: String, kind: String = "v"): Boolean {
        if (!hasActiveConnection()) {
            // The Chromecast went away (or is still connecting): say so instead of doing nothing.
            _state.value = _state.value.copy(error = notConnectedMessage())
            return false
        }
        _playlist.value = listOf(CastItem(id, name, kind))
        _currentIndex.value = 0
        _currentKind.value = kind
        lastBaseUrl = baseUrl
        load(context, id, name, baseUrl, kind)
        return true
    }

    /** Casts an arbitrary HTTP/HTTPS or relayed stream URL to the currently connected Chromecast. */
    fun castExternalUrl(url: String, title: String, mimeType: String = "video/mp4"): Boolean {
        if (!hasActiveConnection()) {
            _state.value = _state.value.copy(error = "Not connected to a Chromecast. Choose one first.")
            return false
        }
        val media = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mimeType)
            .setMetadata(
                MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                    putString(MediaMetadata.KEY_TITLE, title.ifBlank { "Stream" })
                },
            )
            .build()
        val gmsClient = client
        if (gmsClient != null) {
            gmsClient.load(MediaLoadRequestData.Builder().setMediaInfo(media).setAutoplay(true).build())
            return true
        }
        val direct = directSession ?: return false
        val json = JSONObject().apply {
            put("contentId", url)
            put("streamType", "BUFFERED")
            put("contentType", mimeType)
            put("metadata", JSONObject().apply {
                put("metadataType", 1)
                put("title", title.ifBlank { "Stream" })
            })
        }
        background.launch {
            runCatching { direct.load(json, autoplay = true, currentTimeSec = 0.0) }
        }
        return true
    }

    private data class ResolvedMedia(
        val contentUrl: String,
        val thumbUrl: String,
        val mime: String,
        val metadataType: Int,
        val title: String,
        val subtitleUrl: String?,
        /** Length of the whole video in ms when it is a converted stream (the Chromecast cannot learn it from the stream), else 0. */
        val convertedDurationMs: Long = 0L,
    )

    private fun resolveMedia(
        context: Context, id: Long, name: String, baseUrl: String, token: String, kind: String, startSec: Int = 0,
    ): ResolvedMedia {
        val query = "?t=" + Uri.encode(token) + "&k=" + Uri.encode(kind)
        val (contentUri, fallbackMime, metadataType) = when (kind) {
            "i" -> Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg", MediaMetadata.MEDIA_TYPE_PHOTO)
            "a" -> Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio/mpeg", MediaMetadata.MEDIA_TYPE_MUSIC_TRACK)
            else -> Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4", MediaMetadata.MEDIA_TYPE_MOVIE)
        }
        val uri = ContentUris.withAppendedId(contentUri, id)
        val rawMime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: fallbackMime
        val stage = if (kind == "v" && transcodeFallbackId == id) transcodeFallbackStage else 0
        val audioIdx = if (kind == "v") selectedAudioTrackIndex else -1
        val needsTranscode = kind == "v" && (stage > 0 || audioIdx >= 0 || hasOnlyUnplayableAudio(context, uri))
        val mime = if (needsTranscode) "video/mp4" else rawMime
        val audioParam = if (audioIdx >= 0) "&audio=$audioIdx" else ""
        val startParam = if (needsTranscode && startSec > 0) "&start=$startSec" else ""
        val videoQuery = when {
            stage >= 2 -> "$query&transcode=1&q=1080$audioParam$startParam"
            needsTranscode -> "$query&transcode=1$audioParam$startParam"
            else -> query
        }
        val convertedDurationMs = if (needsTranscode) videoDurationMs(context, uri) else 0L
        if (convertedDurationMs > 0) convertedLengthSec[id] = (convertedDurationMs / 1000L).toInt()
        val hasSub = kind == "v" && (
            runCatching { SubtitleFinder.find(context, uri) }.getOrNull() != null ||
                SubtitleFinder.hasEmbeddedSubtitle(context, uri)
            )
        val subUrl = if (hasSub) baseUrl + "api/sub/" + id + query else null
        return ResolvedMedia(
            contentUrl = baseUrl + "video/" + id + videoQuery,
            thumbUrl = baseUrl + "api/thumb/" + id + query,
            mime = mime,
            metadataType = metadataType,
            title = name,
            subtitleUrl = subUrl,
            convertedDurationMs = convertedDurationMs,
        )
    }

    private fun videoDurationMs(context: Context, uri: Uri): Long {
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { r.release() }
        }
    }

    /**
     * True only when the video has sound and all of it is DTS or TrueHD: a TV plays such a file silently without reporting an
     * error, so it has to be converted up front. Everything else is sent as the original file (full quality, seekable); if the
     * TV then says it can't play it, [convertAfterFailure] converts.
     */
    private fun hasOnlyUnplayableAudio(context: Context, uri: Uri): Boolean {
        val extractor = android.media.MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val audio = (0 until extractor.trackCount)
                .mapNotNull { extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME) }
                .filter { it.startsWith("audio/") }
            audio.isNotEmpty() && audio.all { it in UNPLAYABLE_AUDIO }
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private val UNPLAYABLE_AUDIO = setOf("audio/vnd.dts", "audio/vnd.dts.hd", "audio/true-hd")

    /** The TV reported it can't play [failedContentId]: try again converted, then converted at 1080p. */
    private fun convertAfterFailure(failedContentId: String) {
        // the same failure is reported by several status updates
        if (failedContentId == lastFailedContentId) return
        lastFailedContentId = failedContentId
        val item = _playlist.value.getOrNull(_currentIndex.value) ?: return
        val ctx = appContext ?: return
        if (item.kind != "v" || lastBaseUrl.isBlank()) return
        val nextStage = if (transcodeFallbackId == item.id) transcodeFallbackStage + 1 else 1
        if (nextStage > 2) return
        transcodeFallbackId = item.id
        transcodeFallbackStage = nextStage
        load(ctx, item.id, item.name, lastBaseUrl, item.kind)
    }

    @Volatile private var lastFailedContentId: String? = null

    /** Full length of videos sent converted: the TV only knows how much of such a stream it has received so far. */
    private val convertedLengthSec = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    /** The whole video's length, given what the TV reports for the stream it is playing. */
    private fun fullDurationSec(contentId: String?, reportedSec: Int): Int {
        if (isConverted(contentId)) {
            val id = contentId?.let { VIDEO_ID.find(it)?.groupValues?.get(1)?.toLongOrNull() }
            id?.let { convertedLengthSec[it] }?.let { return it }
        }
        return if (reportedSec > 0) reportedSec + offsetOf(contentId) else 0
    }

    /** Everything the Chromecast needs to fetch one item: the address (with the pass), a picture, and subtitles when there are any. */
    private fun mediaInfo(context: Context, id: Long, name: String, baseUrl: String, token: String, kind: String = "v", startSec: Int = 0): MediaInfo {
        val m = resolveMedia(context, id, name, baseUrl, token, kind, startSec)
        val metadata = MediaMetadata(m.metadataType).apply {
            putString(MediaMetadata.KEY_TITLE, m.title)
            addImage(WebImage(Uri.parse(m.thumbUrl)))
        }
        val builder = MediaInfo.Builder(m.contentUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(m.mime)
            .setMetadata(metadata)
        // A converted stream doesn't say how long it is; tell the Chromecast (what is left after where this stream begins).
        if (m.convertedDurationMs > 0) {
            builder.setStreamDuration((m.convertedDurationMs - startSec * 1000L).coerceAtLeast(1L))
        }
        if (m.subtitleUrl != null) {
            builder.setMediaTracks(
                listOf(
                    MediaTrack.Builder(SUBTITLE_TRACK, MediaTrack.TYPE_TEXT)
                        .setContentId(m.subtitleUrl)
                        .setContentType("text/vtt")
                        .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                        .setName("Subtitles")
                        .setLanguage("en")
                        .build(),
                ),
            )
        }
        return builder.build()
    }

    private fun directMediaJson(context: Context, id: Long, name: String, baseUrl: String, token: String, kind: String = "v", startSec: Int = 0): JSONObject {
        val m = resolveMedia(context, id, name, baseUrl, token, kind, startSec)
        val metadata = JSONObject()
            .put("metadataType", m.metadataType)
            .put("title", m.title)
            .put("images", JSONArray().put(JSONObject().put("url", m.thumbUrl)))
        val media = JSONObject()
            .put("contentId", m.contentUrl)
            .put("streamType", "BUFFERED")
            .put("contentType", m.mime)
            .put("metadata", metadata)
        if (m.convertedDurationMs > 0) media.put("duration", ((m.convertedDurationMs - startSec * 1000L).coerceAtLeast(1L)) / 1000.0)
        if (m.subtitleUrl != null) {
            val track = JSONObject()
                .put("trackId", SUBTITLE_TRACK)
                .put("type", "TEXT")
                .put("trackContentId", m.subtitleUrl)
                .put("trackContentType", "text/vtt")
                .put("subtype", "SUBTITLES")
                .put("name", "Subtitles")
                .put("language", "en")
            media.put("tracks", JSONArray().put(track))
        }
        return media
    }

    /** Hands the Chromecast the address of the selected media and starts it (where it was stopped, when that is known). */
    private fun load(context: Context, id: Long, name: String, baseUrl: String, kind: String = "v", startPositionSec: Int? = null) {
        if (transcodeFallbackId != id) {
            transcodeFallbackId = null
            transcodeFallbackStage = 0
        }
        val direct = directSession
        if (client == null && direct == null) return
        val token = PairingManager.issueLocal(TOKEN_LABEL)
        _state.value = _state.value.copy(
            title = name,
            kind = kind,
            error = null,
            positionSec = startPositionSec?.coerceAtLeast(0) ?: 0,
            durationSec = 0,
            currentIndex = _currentIndex.value,
            totalCount = _playlist.value.size.coerceAtLeast(1),
        )
        background.launch {
            // An explicit position (a seek, even to 0) wins; otherwise carry on from where this video was left.
            val resumeSec = if (startPositionSec != null) startPositionSec.takeIf { it > 0 }
            else if (kind == "v") ResumeStore.get(id)?.positionSec else null
            if (direct != null) {
                val media = directMediaJson(context, id, name, baseUrl, token, kind, resumeSec ?: 0)
                val tracks = if (kind == "v" && media.has("tracks")) longArrayOf(SUBTITLE_TRACK) else null
                // A converted stream already begins at resumeSec: the Chromecast starts it from its own 0.
                val begin = if (offsetOf(media.optString("contentId")) > 0) null else resumeSec?.toDouble()
                directContentId = media.optString("contentId")
                direct.load(media, autoplay = true, currentTimeSec = begin, activeTrackIds = tracks)
            } else {
                val info = mediaInfo(context, id, name, baseUrl, token, kind, resumeSec ?: 0)
                val request = MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true)
                if (offsetOf(info.contentId) == 0) resumeSec?.let { request.setCurrentTime(it * 1000L) }
                if (kind == "v" && !info.mediaTracks.isNullOrEmpty()) request.setActiveTrackIds(longArrayOf(SUBTITLE_TRACK))
                withContext(Dispatchers.Main) { client?.load(request.build()) }
            }
        }
    }

    private val background = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
            // A direct (socket) session throws when the Wi-Fi link drops; report it instead of closing the app.
            _state.value = _state.value.copy(error = "Lost the connection to the Chromecast (${e.message ?: e.javaClass.simpleName}).")
        },
    )

    /** At most this many items go to the Chromecast's queue at once (a long list is slow to hand over). */
    const val QUEUE_MAX = 20

    /** Plays [items] one after the other on the connected Chromecast. False when none is connected. */
    fun castPlaylist(context: Context, items: List<CastItem>, startIndex: Int = 0, baseUrl: String): Boolean =
        castPlaylistInternal(context, items, startIndex, baseUrl, startPositionSec = null)

    private fun castPlaylistInternal(
        context: Context,
        items: List<CastItem>,
        startIndex: Int,
        baseUrl: String,
        startPositionSec: Int?,
    ): Boolean {
        val direct = directSession
        if (client == null && (direct == null || _state.value.connecting)) {
            _state.value = _state.value.copy(error = notConnectedMessage())
            return false
        }
        val clamped = items.take(QUEUE_MAX)
        if (clamped.isEmpty()) return false
        val start = startIndex.coerceIn(0, clamped.size - 1)
        _playlist.value = clamped
        _currentIndex.value = start
        val current = clamped[start]
        _currentKind.value = current.kind
        lastBaseUrl = baseUrl
        lastFailedContentId = null
        transcodeFallbackId = null
        transcodeFallbackStage = 0
        val token = PairingManager.issueLocal(TOKEN_LABEL)
        _state.value = _state.value.copy(
            title = current.name,
            kind = current.kind,
            error = null,
            positionSec = startPositionSec?.coerceAtLeast(0) ?: 0,
            durationSec = 0,
            currentIndex = start,
            totalCount = clamped.size,
        )

        background.launch {
            if (direct != null) {
                val arr = JSONArray()
                clamped.parallelByFour { idx, item ->
                    val resumeSec = if (idx == start && startPositionSec != null && startPositionSec > 0) {
                        startPositionSec
                    } else if (item.kind == "v") {
                        ResumeStore.get(item.id)?.positionSec
                    } else null
                    val media = directMediaJson(context, item.id, item.name, baseUrl, token, item.kind, resumeSec ?: 0)
                    val qItem = JSONObject()
                        .put("media", media)
                        .put("autoplay", true)
                        .put("preloadTime", 20.0)
                    if (offsetOf(media.optString("contentId")) == 0) resumeSec?.let { qItem.put("startTime", it.toDouble()) }
                    if (item.kind == "v" && media.has("tracks")) {
                        qItem.put("activeTrackIds", JSONArray().put(SUBTITLE_TRACK))
                    }
                    qItem
                }.forEach(arr::put)
                directContentId = arr.optJSONObject(start)?.optJSONObject("media")?.optString("contentId")
                direct.queueLoad(arr, start)
            } else {
                val queueItems = clamped.parallelByFour { idx, item ->
                    val resumeSec = if (idx == start && startPositionSec != null && startPositionSec > 0) {
                        startPositionSec
                    } else if (item.kind == "v") {
                        ResumeStore.get(item.id)?.positionSec
                    } else null
                    val info = mediaInfo(context, item.id, item.name, baseUrl, token, item.kind, resumeSec ?: 0)
                    MediaQueueItem.Builder(info)
                        .setAutoplay(true)
                        .setPreloadTime(20.0)
                        .apply {
                            if (offsetOf(info.contentId) == 0) resumeSec?.let { setStartTime(it.toDouble()) }
                            if (item.kind == "v" && !info.mediaTracks.isNullOrEmpty()) {
                                setActiveTrackIds(longArrayOf(SUBTITLE_TRACK))
                            }
                        }
                        .build()
                }
                withContext(Dispatchers.Main) {
                    client?.queueLoad(queueItems.toTypedArray(), start, MediaStatus.REPEAT_MODE_REPEAT_OFF, null)
                }
            }
        }
        return true
    }

    /** Maps in order, four at a time: preparing one item opens the video file, which is slow one by one. */
    private suspend fun <T, R> List<T>.parallelByFour(transform: (Int, T) -> R): List<R> = coroutineScope {
        withIndex().chunked(4).flatMap { group ->
            group.map { (i, item) -> async { transform(i, item) } }.awaitAll()
        }
    }

    /** Jumps to [index] in the current Chromecast playlist. */
    fun playAt(index: Int, context: Context? = appContext): Boolean {
        if (!hasActiveConnection()) return false
        val list = _playlist.value
        if (index !in list.indices) return false
        _currentIndex.value = index
        val item = list[index]
        val ctx = context ?: appContext ?: return false
        load(ctx, item.id, item.name, lastBaseUrl, item.kind)
        return true
    }

    /** Switches to the next slide, video, or music track. */
    fun next(context: Context? = appContext): Boolean {
        val c = client
        val direct = directSession
        if (c == null && direct == null) return false
        val list = _playlist.value
        val nextIdx = _currentIndex.value + 1
        if (list.isNotEmpty() && nextIdx < list.size) {
            _currentIndex.value = nextIdx
            val item = list[nextIdx]
            val ctx = context ?: appContext ?: return false
            load(ctx, item.id, item.name, lastBaseUrl, item.kind)
            return true
        }
        c?.queueNext(null)
        if (direct != null) background.launch { runCatching { direct.queueNext() } }
        return true
    }

    /** Switches to the previous slide, video, or music track. */
    fun prev(context: Context? = appContext): Boolean {
        val c = client
        val direct = directSession
        if (c == null && direct == null) return false
        val list = _playlist.value
        val prevIdx = _currentIndex.value - 1
        if (list.isNotEmpty() && prevIdx >= 0) {
            _currentIndex.value = prevIdx
            val item = list[prevIdx]
            val ctx = context ?: appContext ?: return false
            load(ctx, item.id, item.name, lastBaseUrl, item.kind)
            return true
        }
        c?.queuePrev(null)
        if (direct != null) background.launch { runCatching { direct.queuePrev() } }
        return true
    }

    /** Remembers where the Chromecast is in what it plays, so another screen (or this one later) can carry on from there. */
    private val progress = RemoteMediaClient.ProgressListener { progressMs, durationMs ->
        val c = client ?: return@ProgressListener
        val state = c.playerState
        // Not while loading: the position is still 0 then, and would wipe the point being resumed from.
        if (durationMs <= 0 || (state != MediaStatus.PLAYER_STATE_PLAYING && state != MediaStatus.PLAYER_STATE_PAUSED)) return@ProgressListener
        val offset = offsetOf(c.mediaInfo?.contentId)
        val posSec = (progressMs / 1000L).toInt().coerceAtLeast(0) + offset
        val durSec = fullDurationSec(c.mediaInfo?.contentId, (durationMs / 1000L).toInt())
        _state.value = _state.value.copy(positionSec = posSec, durationSec = durSec)
        val id = c.mediaInfo?.contentId?.let { VIDEO_ID.find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: return@ProgressListener
        ResumeStore.record(id, posSec, durSec)
    }

    private val VIDEO_ID = Regex("/video/(\\d+)")
    private val START_PARAM = Regex("[?&]start=(\\d+)")

    /**
     * A converted (transcoded) video is a stream with no fixed byte positions, so the Chromecast cannot jump inside it: a seek
     * makes it wait for bytes that never come. Instead the phone starts a new stream at the wanted second (`&start=`), and the
     * Chromecast's own clock then counts from that second. This is how far into the video such a stream begins.
     */
    private fun offsetOf(contentId: String?): Int = contentId?.let { START_PARAM.find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0

    private fun isConverted(contentId: String?): Boolean = contentId?.contains("transcode=1") == true

    @Volatile private var directContentId: String? = null
    private const val SUBTITLE_TRACK = 1L

    // --- Chromecasts used before, and the ones in range now ---------------------------------------------------------

    private fun loadRecent(context: Context): List<Recent> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECENT, "").orEmpty()
            .lines().mapNotNull { line ->
                val parts = line.split('\t', limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank()) Recent(parts[0], parts[1]) else null
            }

    /** Puts [id] first in the list of Chromecasts used before (and keeps the list short). */
    private fun rememberDevice(id: String, name: String) {
        val context = appContext ?: return
        val updated = (listOf(Recent(id, name.replace('\t', ' ').replace('\n', ' '))) + _recent.value.filter { it.id != id }).take(RECENT_MAX)
        _recent.value = updated
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_RECENT, updated.joinToString("\n") { it.id + "\t" + it.name }).apply()
    }

    /** Forgets a Chromecast from the list of ones used before. */
    fun forget(id: String) {
        val context = appContext ?: return
        val updated = _recent.value.filter { it.id != id }
        _recent.value = updated
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_RECENT, updated.joinToString("\n") { it.id + "\t" + it.name }).apply()
    }

    private val discoveryCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshNearby()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshNearby()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshNearby()
    }

    private fun loadDirectHosts(context: Context): MutableMap<String, String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DIRECT_HOSTS, "").orEmpty()
            .lines().mapNotNull { line ->
                val parts = line.split('\t', limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) parts[0] to parts[1] else null
            }.toMap().toMutableMap()

    private fun saveDirectHost(id: String, host: String) {
        val context = appContext ?: return
        directHosts[id] = host
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_DIRECT_HOSTS, directHosts.entries.joinToString("\n") { it.key + "\t" + it.value }).apply()
    }

    /** Starts looking for Chromecasts on this Wi-Fi (the list [nearby] follows). Call [stopDiscovery] when the card goes away. */
    fun startDiscovery(context: Context) {
        init(context)
        if (_state.value.device == null) _state.value = _state.value.copy(error = null) // an old "isn't answering" doesn't stay
        val selector = castContext?.mergedSelector
        if (selector != null) {
            val r = MediaRouter.getInstance(context.applicationContext)
            router = r
            r.addCallback(selector, discoveryCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        }
        refreshNearby()
        if (NetworkUtils.isHotspot(context.applicationContext) || !hasGmsRoutes()) {
            scanDirect(context)
        }
    }

    fun stopDiscovery() {
        router?.removeCallback(discoveryCallback)
    }

    fun hasGmsRoutes(): Boolean {
        val r = router ?: return false
        val selector = castContext?.mergedSelector ?: return false
        return r.routes.any { it.matchesSelector(selector) }
    }

    /** Scans the local subnet directly for Chromecasts (needed on a phone's hotspot, where Google's scanner sees nothing). */
    fun scanDirect(context: Context) {
        if (_scanningDirect.value) return
        _scanningDirect.value = true
        background.launch {
            try {
                val found = DirectCastDiscovery.scan(context.applicationContext)
                _directDevices.value = found
                found.forEach { saveDirectHost(it.id, it.host) }
                withContext(Dispatchers.Main) { refreshNearby() }
            } finally {
                _scanningDirect.value = false
            }
        }
    }

    private fun idOf(route: MediaRouter.RouteInfo): String? = route.extras?.let { CastDevice.getFromBundle(it)?.deviceId }

    private fun refreshNearby() {
        val r = router
        val selector = castContext?.mergedSelector
        val gmsIds = if (r != null && selector != null) {
            r.routes.filter { it.matchesSelector(selector) }.mapNotNull(::idOf).toSet()
        } else emptySet()
        val directIds = _directDevices.value.map { it.id }.toSet()
        _nearby.value = gmsIds + directIds
    }

    /** Connects to a Chromecast used before. False when it isn't answering on this Wi-Fi right now. */
    fun connectTo(device: Recent): Boolean {
        val r = router
        val selector = castContext?.mergedSelector
        val route = r?.routes?.firstOrNull { (selector == null || it.matchesSelector(selector)) && idOf(it) == device.id }
        if (r != null && route != null) {
            _state.value = _state.value.copy(error = null)
            r.selectRoute(route)
            return true
        }
        val directHost = _directDevices.value.firstOrNull { it.id == device.id }?.host ?: directHosts[device.id]
        val ctx = appContext
        if (directHost != null && ctx != null) {
            connectDirect(ctx, DirectCastDevice(device.id, device.name, directHost))
            return true
        }
        _state.value = _state.value.copy(error = "${device.name} isn't answering. Check that it is on, and on the same Wi-Fi.")
        return false
    }

    /** Connects directly over Cast v2 TLS (port 8009), bypassing Google Play services' Wi-Fi-only discovery. */
    fun connectDirect(context: Context, device: DirectCastDevice) {
        init(context)
        if (castContext?.sessionManager?.currentCastSession != null) {
            userStopping = true
            castContext?.sessionManager?.endCurrentSession(true)
        }
        directSession?.let { old ->
            directSession = null
            background.launch { runCatching { old.closeQuietly() } }
        }
        userStopping = false
        saveDirectHost(device.id, device.host)
        _state.value = State(device = device.name, deviceId = device.id, connecting = true)
        val appId = DirectCastSession.receiverAppId(context.applicationContext)
        val everConnected = java.util.concurrent.atomic.AtomicBoolean(false)
        lateinit var session: DirectCastSession
        session = DirectCastSession(
            device = device,
            appId = appId,
            onStatus = { status ->
                if (directSession !== session) return@DirectCastSession
                autoReconnectAttempts = 0
                status.contentId?.let { directContentId = it }
                val offset = offsetOf(status.contentId ?: directContentId)
                _state.value = _state.value.copy(
                    title = status.title ?: _state.value.title,
                    kind = _currentKind.value,
                    currentIndex = _currentIndex.value,
                    totalCount = _playlist.value.size,
                    muted = status.muted,
                    playing = status.playing,
                    positionSec = status.positionSec + offset,
                    durationSec = fullDurationSec(status.contentId ?: directContentId, status.durationSec)
                        .takeIf { it > 0 } ?: _state.value.durationSec,
                    error = status.error,
                )
                if (status.recordResume) {
                    val effectiveContentId = status.contentId ?: directContentId
                    val id = effectiveContentId?.let { VIDEO_ID.find(it)?.groupValues?.get(1)?.toLongOrNull() }
                    if (id != null) {
                        ResumeStore.record(id, status.positionSec + offset, fullDurationSec(effectiveContentId, status.durationSec))
                    }
                }
                if (status.error != null) convertAfterFailure(directContentId.orEmpty())
            },
            onClosed = { err ->
                if (directSession === session) {
                    directSession = null
                    val wasUserStopping = userStopping
                    userStopping = false
                    val current = _state.value
                    if (!wasUserStopping &&
                        everConnected.get() &&
                        MediaServerService.state.value is ServerState.Running &&
                        autoReconnectAttempts < MAX_AUTO_RECONNECT
                    ) {
                        autoReconnectAttempts++
                        appContext?.let {
                            mano.algo.caster.CrashLog.note(it, "Direct cast dropped, reconnecting ($autoReconnectAttempts/$MAX_AUTO_RECONNECT)")
                        }
                        val pending = buildPendingReconnect(current.copy(deviceId = device.id, device = device.name), autoReattach = true)
                        pendingReconnect = pending
                        background.launch {
                            delay(1_200L)
                            if (pendingReconnect === pending) {
                                connectDirect(context.applicationContext, device)
                            }
                        }
                    } else {
                        _state.value = if (err != null) State(error = err) else State()
                    }
                }
            },
        )
        directSession = session
        background.launch {
            if (session.connect()) {
                if (directSession !== session) return@launch
                everConnected.set(true)
                autoReconnectAttempts = 0
                _state.value = _state.value.copy(connecting = false, error = null)
                rememberDevice(device.id, device.name)
                val pending = pendingReconnect
                if (pending != null && pending.deviceId == device.id && directSession === session) {
                    pendingReconnect = null
                    if (pending.autoReattach) {
                        delay(800L)
                        if (directSession === session && !session.hasActiveMedia()) {
                            restorePlayback(context.applicationContext, pending)
                        }
                    } else {
                        restorePlayback(context.applicationContext, pending)
                    }
                }
            } else if (pendingReconnect?.deviceId == device.id) {
                pendingReconnect = null
            }
        }
    }

    private fun buildPendingReconnect(current: State, autoReattach: Boolean): PendingReconnect {
        val deviceId = current.deviceId.orEmpty()
        val deviceName = current.device ?: "Chromecast"
        val items = _playlist.value
        val index = _currentIndex.value.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        val baseUrl = lastBaseUrl.ifBlank {
            (MediaServerService.state.value as? ServerState.Running)?.baseUrl.orEmpty()
        }
        val currentItem = items.getOrNull(index)
        val resumeSec = maxOf(
            current.positionSec,
            currentItem?.let { if (it.kind == "v") ResumeStore.get(it.id)?.positionSec else null } ?: 0,
        )
        return PendingReconnect(
            deviceId = deviceId,
            deviceName = deviceName,
            items = items,
            index = index,
            positionSec = resumeSec,
            baseUrl = baseUrl,
            muted = current.muted,
            autoReattach = autoReattach,
        )
    }

    /**
     * Restores the previous Chromecast connection (for example after the TV's Home button exited the Cast app)
     * and resumes playback where it left off with the previously selected items and setup.
     */
    fun reconnect(context: Context) {
        init(context)
        val current = _state.value
        if (current.deviceId == null) return
        val pending = buildPendingReconnect(current, autoReattach = false)
        pendingReconnect = pending

        val currentDirect = directSession
        if (currentDirect != null) {
            userStopping = true
            connectDirect(context, currentDirect.device)
            return
        }

        val sm = castContext?.sessionManager
        if (sm?.currentCastSession != null) {
            // Ending the stale GMS CastSession triggers onSessionEnded, which re-selects the route.
            userStopping = true
            sm.endCurrentSession(true)
            return
        }

        connectPendingRoute(pending)
    }

    private fun connectPendingRoute(pending: PendingReconnect) {
        val ctx = appContext
        val r = router ?: ctx?.let { MediaRouter.getInstance(it).also { mr -> router = mr } }
        val selector = castContext?.mergedSelector
        val route = r?.routes?.firstOrNull { (selector == null || it.matchesSelector(selector)) && idOf(it) == pending.deviceId }
        if (r != null && route != null) {
            _state.value = _state.value.copy(device = pending.deviceName, deviceId = pending.deviceId, error = null)
            r.selectRoute(route)
            return
        }
        val directHost = _directDevices.value.firstOrNull { it.id == pending.deviceId }?.host ?: directHosts[pending.deviceId]
        if (directHost != null && ctx != null) {
            connectDirect(ctx, DirectCastDevice(pending.deviceId, pending.deviceName, directHost))
            return
        }
        pendingReconnect = null
        _state.value = State(error = "${pending.deviceName} isn't answering. Check that it is on, and on the same Wi-Fi.")
    }

    private fun restorePlayback(context: Context, pending: PendingReconnect) {
        if (pending.muted) {
            directSession?.let { s ->
                background.launch { runCatching { s.toggleMute() } }
            } ?: runCatching { castContext?.sessionManager?.currentCastSession?.isMute = true }
        }
        if (pending.items.isEmpty() || pending.baseUrl.isBlank()) return
        _playlist.value = pending.items
        val idx = pending.index.coerceIn(0, pending.items.size - 1)
        _currentIndex.value = idx
        val current = pending.items[idx]
        _currentKind.value = current.kind
        lastBaseUrl = pending.baseUrl
        if (pending.items.size == 1) {
            load(context, current.id, current.name, pending.baseUrl, current.kind, startPositionSec = pending.positionSec)
        } else {
            castPlaylistInternal(context, pending.items, idx, pending.baseUrl, startPositionSec = pending.positionSec)
        }
    }

    private val _chooserRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Something asked for Google's Chromecast chooser to be opened; the Chromecast card (which owns its button) opens it. */
    val chooserRequests: SharedFlow<Unit> = _chooserRequests.asSharedFlow()

    fun requestChooser() {
        _chooserRequests.tryEmit(Unit)
    }

    fun hasLoadedMedia(): Boolean {
        directSession?.let { return it.hasActiveMedia() }
        val ps = client?.mediaStatus?.playerState ?: return false
        return ps == MediaStatus.PLAYER_STATE_PLAYING ||
            ps == MediaStatus.PLAYER_STATE_PAUSED ||
            ps == MediaStatus.PLAYER_STATE_BUFFERING ||
            ps == MediaStatus.PLAYER_STATE_LOADING
    }

    fun togglePlayback() {
        if (!hasLoadedMedia() && _playlist.value.isNotEmpty() && lastBaseUrl.isNotBlank()) {
            playAt(_currentIndex.value)
            return
        }
        directSession?.let { s ->
            background.launch { runCatching { s.togglePlayback() } }
            return
        }
        client?.togglePlayback()
    }

    /** Seeks to an absolute [positionMs] milliseconds on the active Chromecast stream. */
    fun seekTo(positionMs: Long) {
        val clampedMs = positionMs.coerceAtLeast(0L)
        if (reloadToSeek(clampedMs)) return
        MultiCastSync.updateHost(
            mediaTitle = _state.value.title.orEmpty(),
            positionMs = clampedMs,
            playing = _state.value.playing,
            targetCount = if (_state.value.device != null) 1 else 0,
        )
        _state.value = _state.value.copy(positionSec = (clampedMs / 1000L).toInt())
        directSession?.let { s ->
            background.launch { runCatching { s.seek(clampedMs / 1000.0) } }
            return
        }
        val c = client ?: return
        c.seek(com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(clampedMs).build())
    }

    /** For a converted stream a seek is a new stream beginning at the wanted second. False when the video isn't one. */
    private fun reloadToSeek(positionMs: Long): Boolean {
        if (!isConverted(client?.mediaInfo?.contentId ?: directContentId)) return false
        val ctx = appContext ?: return false
        val item = _playlist.value.getOrNull(_currentIndex.value) ?: return false
        if (item.kind != "v" || lastBaseUrl.isBlank()) return false
        val sec = (positionMs / 1000L).toInt()
        MultiCastSync.updateHost(
            mediaTitle = _state.value.title.orEmpty(),
            positionMs = positionMs,
            playing = _state.value.playing,
            targetCount = 1,
        )
        _state.value = _state.value.copy(positionSec = sec)
        load(ctx, item.id, item.name, lastBaseUrl, item.kind, startPositionSec = sec)
        return true
    }

    /** Seeks forward or backward by [deltaMs] milliseconds on the active Chromecast stream. */
    fun seekBy(deltaMs: Long) {
        if (isConverted(client?.mediaInfo?.contentId ?: directContentId)) {
            reloadToSeek((_state.value.positionSec * 1000L + deltaMs).coerceAtLeast(0L))
            return
        }
        directSession?.let { s ->
            val targetMs = ((s.approximatePositionSec() * 1000.0) + deltaMs).toLong().coerceAtLeast(0L)
            MultiCastSync.updateHost(
                mediaTitle = _state.value.title.orEmpty(),
                positionMs = targetMs,
                playing = _state.value.playing,
                targetCount = if (_state.value.device != null) 1 else 0,
            )
            background.launch { runCatching { s.seek(targetMs / 1000.0) } }
            return
        }
        val c = client ?: return
        val target = (c.approximateStreamPosition + deltaMs).coerceAtLeast(0L)
        MultiCastSync.updateHost(
            mediaTitle = _state.value.title.orEmpty(),
            positionMs = target,
            playing = _state.value.playing,
            targetCount = if (_state.value.device != null) 1 else 0,
        )
        c.seek(com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(target).build())
    }

    /** Adjusts the Chromecast receiver volume by [delta] (clamped to 0.0..1.0). */
    fun adjustVolume(delta: Double) {
        directSession?.let { s ->
            background.launch { runCatching { s.adjustVolume(delta) } }
            return
        }
        val session = castContext?.sessionManager?.currentCastSession ?: return
        runCatching { session.volume = (session.volume + delta).coerceIn(0.0, 1.0) }
    }

    /** Toggles mute on the active Chromecast session. */
    fun toggleMute() {
        directSession?.let { s ->
            val next = !_state.value.muted
            _state.value = _state.value.copy(muted = next)
            background.launch { runCatching { _state.value = _state.value.copy(muted = s.toggleMute()) } }
            return
        }
        val session = castContext?.sessionManager?.currentCastSession ?: return
        val next = !session.isMute
        runCatching { session.isMute = next }
        _state.value = _state.value.copy(muted = next)
    }

    /** Stops the video and disconnects from the Chromecast. */
    fun stop() {
        MultiCastSync.stopFollowers()
        userStopping = true
        autoReconnectAttempts = 0
        pendingReconnect = null
        _playlist.value = emptyList()
        _currentIndex.value = 0
        lastBaseUrl = ""
        directContentId = null
        lastFailedContentId = null
        transcodeFallbackId = null
        transcodeFallbackStage = 0
        directSession?.let { s ->
            directSession = null
            background.launch { runCatching { s.stopAndClose() } }
            _state.value = State()
            userStopping = false
            return
        }
        val sm = castContext?.sessionManager
        if (sm?.currentCastSession != null) {
            sm.endCurrentSession(true)
        } else {
            userStopping = false
            _state.value = State()
        }
    }
}
