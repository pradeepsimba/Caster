package mano.algo.caster.ui

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import mano.algo.caster.server.KnownDevice
import mano.algo.caster.server.PairedDevice
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.ResumeStore
import mano.algo.caster.server.ShareMode
import mano.algo.caster.server.ShareSelection
import mano.algo.caster.ui.theme.LiveGreen

/**
 * Every screen that was connected before, each with its state: green "Connected" (with a Disconnect), or "Not connected".
 * Tapping a screen starts sharing when it is off (the screen can then connect again), and opens the connect window when it is on.
 */
@Composable
fun YourScreensSection(
    known: List<KnownDevice>,
    devices: List<PairedDevice>,
    running: Boolean,
    onTap: () -> Unit,
    onDisconnect: (String) -> Unit,
    onDisconnectAll: () -> Unit,
    onClear: () -> Unit,
    onLimit: (KnownDevice) -> Unit,
) {
    // The phone's own Chromecast access is not a screen. Every other screen has its own row, found by the id its browser keeps.
    val connected = remember(devices) { devices.filter { it.label != PairingManager.CHROMECAST_LABEL } }
    // A screen that is connected but not in the saved list (approved before the list existed) is still shown.
    val entries = remember(known, connected) {
        known + connected
            .filter { d -> known.none { it.clientId == d.clientId } }
            .map { KnownDevice(it.clientId, it.label, it.pairedAt) }
    }
    val twinLabels = remember(entries) {
        entries.groupingBy { it.label }.eachCount().filterValues { it > 1 }.keys
    }
    val connectedByClient = remember(connected) { connected.groupBy { it.clientId } }
    if (entries.isEmpty()) {
        if (running) {
            Text(
                "Screens you connect will be listed here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    // "Active 2 min ago" ticks forward without anything else changing.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Your screens",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (connected.size > 1) TextButton(onClick = onDisconnectAll) { Text("Disconnect all") }
        }
        entries.forEach { entry ->
            key(entry.clientId) {
                val live = connectedByClient[entry.clientId].orEmpty()
                // Two screens with the same name get a short ending from their id, so they can be told apart.
                val name = if (entry.label in twinLabels) entry.label + " · " + entry.clientId.takeLast(4) else entry.label
                val limitedCount = if (entry.hasAnyLimit()) {
                    (entry.limit?.size ?: 0) + (entry.photoLimit?.size ?: 0) + (entry.musicLimit?.size ?: 0)
                } else null
                ScreenRow(name, live, entry.lastConnected, limitedCount, now, onTap, { onLimit(entry) }) { live.forEach { onDisconnect(it.id) } }
            }
        }
        // (A screen with a limit stays in the list, so there is nothing to clear when only those are left.)
        if (connected.isEmpty() && known.any { !it.hasAnyLimit() }) {
            TextButton(onClick = onClear) { Text("Clear list") }
        }
    }
}

private val ScreenDisplayIcon: ImageVector by lazy {
    ImageVector.Builder("ScreenDisplay", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h5v2h8v-2h5c1.1,0 1.99,-0.9 1.99,-2L23,5c0,-1.1 -0.9,-2 -2,-2zm0,14H3V5h18v12z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

@Composable
private fun ScreenRow(
    label: String,
    live: List<PairedDevice>,
    last: Long?,
    limitedCount: Int?,
    now: Long,
    onTap: () -> Unit,
    onLimit: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    CasterCard(high = live.isNotEmpty()) {
        Row(
            modifier = Modifier.clickable(onClick = onTap).padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(scheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(ScreenDisplayIcon, contentDescription = null, tint = scheme.onPrimaryContainer)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(8.dp).background(if (live.isNotEmpty()) LiveGreen else scheme.outline, CircleShape))
                    Text(
                        when {
                            live.size > 1 -> "Connected · ${live.size} devices"
                            live.isNotEmpty() -> "Connected"
                            else -> "Not connected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (live.isNotEmpty()) LiveGreen else scheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val endsAt = live.maxOfOrNull { it.expiresAt } ?: 0L
                    if (endsAt > now) {
                        Text(
                            "· ends " + DateUtils.getRelativeTimeSpanString(endsAt, now, DateUtils.MINUTE_IN_MILLIS).toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    val when_ = if (live.isNotEmpty()) live.maxOf { it.lastSeen } else last
                    if (when_ != null) {
                        Text(
                            "· " + (if (live.isNotEmpty()) "active " else "last ") + relative(when_, now),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (live.isNotEmpty()) TextButton(onClick = onDisconnect) { Text("Disconnect") }
                TextButton(onClick = onLimit) { Text(if (limitedCount == null) "Limit" else "Limited · $limitedCount", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

private fun relative(time: Long, now: Long): String =
    if (now - time < 45_000) "just now"
    else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()

/** A folder or album of media on the phone. */
internal data class FolderInfo(val id: Long, val name: String, val count: Int)

private fun queryMediaGroups(
    context: Context,
    uri: Uri,
    idCol: String,
    nameCol: String,
    selection: String?,
    fallbackName: String,
): List<FolderInfo> {
    val found = LinkedHashMap<Long, FolderInfo>()
    runCatching {
        context.contentResolver.query(uri, arrayOf(idCol, nameCol), selection, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val old = found[id]
                found[id] = if (old == null) FolderInfo(id, c.getString(1) ?: fallbackName, 1) else old.copy(count = old.count + 1)
            }
        }
    }
    return found.values.sortedBy { it.name.lowercase() }
}

private fun countMediaItems(
    context: Context,
    uri: Uri,
    idCol: String,
    selection: String? = null,
): Int? = runCatching {
    context.contentResolver.query(uri, arrayOf(idCol), selection, null, null)?.use { it.count }
}.getOrNull()

internal fun queryFolders(context: Context): List<FolderInfo> = queryMediaGroups(
    context,
    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
    MediaStore.Video.Media.BUCKET_ID,
    MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
    selection = null,
    fallbackName = "Videos",
)

internal fun queryPhotoFolders(context: Context): List<FolderInfo> = queryMediaGroups(
    context,
    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
    MediaStore.Images.Media.BUCKET_ID,
    MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
    selection = null,
    fallbackName = "Photos",
)

internal fun queryMusicFolders(context: Context): List<FolderInfo> = queryMediaGroups(
    context,
    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
    MediaStore.Audio.Media.ALBUM_ID,
    MediaStore.Audio.Media.ALBUM,
    selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0",
    fallbackName = "Album",
)

private enum class MediaKind { VIDEO, PHOTO, MUSIC }

private data class ChosenMediaItem(
    val id: Long,
    val name: String,
    val durationMs: Long,
    val size: Long,
)

/** Which media the other screens can see: all of them, folders, or only chosen items. */
@Composable
fun LibrarySection(
    selection: ShareSelection,
    hasStorageAccess: Boolean,
    onAll: () -> Unit,
    onSelected: () -> Unit,
    onChoose: () -> Unit,
    onRemove: (Long) -> Unit,
    onPlay: (id: Long, name: String) -> Unit,
    onFoldersMode: () -> Unit,
    onSaveFolders: (Set<Long>) -> Unit,
    onAllowAccess: () -> Unit,
    onPhotoFoldersMode: () -> Unit = {},
    onPhotoSelectedMode: () -> Unit = {},
    onChoosePhotos: () -> Unit = {},
    onRemovePhoto: (Long) -> Unit = {},
    onPlayPhoto: (Long, String) -> Unit = { _, _ -> },
    onSavePhotoFolders: (Set<Long>) -> Unit = {},
    onMusicFoldersMode: () -> Unit = {},
    onMusicSelectedMode: () -> Unit = {},
    onChooseMusic: () -> Unit = {},
    onRemoveMusic: (Long) -> Unit = {},
    onPlayMusic: (Long, String) -> Unit = { _, _ -> },
    onSaveMusicFolders: (Set<Long>) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MediaShareCard(
            kind = MediaKind.VIDEO,
            mode = selection.mode,
            selectedIds = selection.ids,
            selectedFolders = selection.folders,
            hasStorageAccess = hasStorageAccess,
            onAllowAccess = onAllowAccess,
            onFoldersMode = onFoldersMode,
            onSelectedMode = onSelected,
            onChoose = onChoose,
            onRemove = onRemove,
            onPlay = onPlay,
            onSaveFolders = onSaveFolders,
        )

        if (selection.shareExtras) {
            MediaShareCard(
                kind = MediaKind.PHOTO,
                mode = selection.photoMode,
                selectedIds = selection.photoIds,
                selectedFolders = selection.photoFolders,
                hasStorageAccess = hasStorageAccess,
                onAllowAccess = onAllowAccess,
                onFoldersMode = onPhotoFoldersMode,
                onSelectedMode = onPhotoSelectedMode,
                onChoose = onChoosePhotos,
                onRemove = onRemovePhoto,
                onPlay = onPlayPhoto,
                onSaveFolders = onSavePhotoFolders,
            )
            MediaShareCard(
                kind = MediaKind.MUSIC,
                mode = selection.musicMode,
                selectedIds = selection.musicIds,
                selectedFolders = selection.musicFolders,
                hasStorageAccess = hasStorageAccess,
                onAllowAccess = onAllowAccess,
                onFoldersMode = onMusicFoldersMode,
                onSelectedMode = onMusicSelectedMode,
                onChoose = onChooseMusic,
                onRemove = onRemoveMusic,
                onPlay = onPlayMusic,
                onSaveFolders = onSaveMusicFolders,
            )
        }
    }
}

@Composable
private fun MediaShareCard(
    kind: MediaKind,
    mode: ShareMode,
    selectedIds: Set<Long>,
    selectedFolders: Set<Long>,
    hasStorageAccess: Boolean,
    onAllowAccess: () -> Unit,
    onFoldersMode: () -> Unit,
    onSelectedMode: () -> Unit,
    onChoose: () -> Unit,
    onRemove: (Long) -> Unit,
    onPlay: (id: Long, name: String) -> Unit,
    onSaveFolders: (Set<Long>) -> Unit,
) {
    val context = LocalContext.current
    val total by produceState<Int?>(initialValue = null, hasStorageAccess, kind) {
        value = if (!hasStorageAccess) null else withContext(Dispatchers.IO) {
            when (kind) {
                MediaKind.VIDEO -> countMediaItems(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media._ID)
                MediaKind.PHOTO -> countMediaItems(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Images.Media._ID)
                MediaKind.MUSIC -> countMediaItems(
                    context,
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.Audio.Media._ID,
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                )
            }
        }
    }

    var showFolders by rememberSaveable(kind) { mutableStateOf(false) }
    val needFolders = hasStorageAccess && (mode == ShareMode.FOLDERS || showFolders)
    val folders by produceState<List<FolderInfo>?>(initialValue = null, needFolders, kind) {
        value = if (!needFolders) null else withContext(Dispatchers.IO) {
            when (kind) {
                MediaKind.VIDEO -> queryFolders(context)
                MediaKind.PHOTO -> queryPhotoFolders(context)
                MediaKind.MUSIC -> queryMusicFolders(context)
            }
        }
    }

    val chosenFolders = remember(folders, selectedFolders) {
        folders.orEmpty().filter { it.id in selectedFolders }
    }
    val shared = when (mode) {
        ShareMode.ALL -> total
        ShareMode.SELECTED -> selectedIds.size
        ShareMode.FOLDERS -> if (needFolders && folders == null) null else chosenFolders.sumOf { it.count }
    }

    if (showFolders) {
        val dialogTitle = when (kind) {
            MediaKind.VIDEO -> "Share these folders"
            MediaKind.PHOTO -> "Share these photo folders"
            MediaKind.MUSIC -> "Share these music albums"
        }
        FoldersDialog(folders, selectedFolders, title = dialogTitle, onDismiss = { showFolders = false }) { ids ->
            showFolders = false
            onSaveFolders(ids)
        }
    }

    val title = when (kind) {
        MediaKind.VIDEO -> "Videos to share"
        MediaKind.PHOTO -> "Photos to share"
        MediaKind.MUSIC -> "Music to share"
    }
    val itemNoun = when (kind) {
        MediaKind.VIDEO -> "videos"
        MediaKind.PHOTO -> "photos"
        MediaKind.MUSIC -> "tracks"
    }
    val accessOff = when (kind) {
        MediaKind.VIDEO -> "Video access is off"
        MediaKind.PHOTO -> "Photo access is off"
        MediaKind.MUSIC -> "Music access is off"
    }

    CasterCard(high = false) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        !hasStorageAccess -> accessOff
                        total == null || shared == null -> "Counting…"
                        mode == ShareMode.ALL -> "All $total $itemNoun are shared"
                        else -> "$shared of $total $itemNoun shared"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (kind == MediaKind.VIDEO && !hasStorageAccess) {
                    TextButton(onClick = onAllowAccess) { Text("Allow video access", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == ShareMode.FOLDERS,
                    onClick = {
                        if (kind == MediaKind.VIDEO && !hasStorageAccess) onAllowAccess()
                        else if (selectedFolders.isEmpty()) showFolders = true
                        else onFoldersMode()
                    },
                    label = { Text("Folders") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = mode == ShareMode.SELECTED,
                    onClick = onSelectedMode,
                    label = { Text("Only some") },
                    modifier = Modifier.weight(1f),
                )
            }
            when (mode) {
                ShareMode.SELECTED -> ChosenMediaList(kind, selectedIds, onChoose, onRemove, onPlay)
                ShareMode.FOLDERS -> Column(modifier = Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val folderLabel = when (kind) {
                        MediaKind.VIDEO -> "Shared folders"
                        MediaKind.PHOTO -> "Shared photo folders"
                        MediaKind.MUSIC -> "Shared music albums"
                    }
                    val autoHint = when (kind) {
                        MediaKind.VIDEO -> "New videos in these folders are shared automatically."
                        MediaKind.PHOTO -> "New photos in these folders are shared automatically."
                        MediaKind.MUSIC -> "New tracks in these albums are shared automatically."
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "$folderLabel · ${selectedFolders.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { showFolders = true }) { Text("Change") }
                    }
                    chosenFolders.forEach { folder ->
                        key(folder.id) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${folder.count} $itemNoun", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Text(autoHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                ShareMode.ALL -> Unit
            }
        }
    }
}

/** Choose the folders whose media are shared. */
@Composable
private fun FoldersDialog(
    folders: List<FolderInfo>?,
    saved: Set<Long>,
    title: String = "Share these folders",
    onDismiss: () -> Unit,
    onSave: (Set<Long>) -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(saved.toList()) }
    val pickedSet = remember(picked) { picked.toSet() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            if (folders == null) {
                Text("Looking for folders…", style = MaterialTheme.typography.bodyMedium)
            } else if (folders.isEmpty()) {
                Text("None were found on this phone.", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        val on = folder.id in pickedSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { picked = if (on) picked - folder.id else picked + folder.id }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            Column(modifier = Modifier.padding(start = 12.dp)) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${folder.count} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        // Unticking every folder is allowed: then no folder is shared.
        confirmButton = { TextButton(onClick = { onSave(pickedSet) }) { Text(if (pickedSet.isEmpty()) "Share none" else "Share ${pickedSet.size}", maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** How many chosen items are listed before "Show all". */
private const val CHOSEN_SHOWN = 4

@Composable
private fun ChosenMediaList(
    kind: MediaKind,
    ids: Set<Long>,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
    onPlay: (Long, String) -> Unit,
) {
    val context = LocalContext.current
    val chosen by produceState<List<ChosenMediaItem>?>(initialValue = null, ids, kind) {
        value = if (ids.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            queryChosenItems(context, kind, ids)
        }
    }
    var expanded by rememberSaveable(kind) { mutableStateOf(false) }
    val list = chosen.orEmpty()
    val scheme = MaterialTheme.colorScheme

    val emptyLabel = when (kind) {
        MediaKind.VIDEO -> "No videos chosen yet"
        MediaKind.PHOTO -> "No photos chosen yet"
        MediaKind.MUSIC -> "No tracks chosen yet"
    }
    val chosenPrefix = when (kind) {
        MediaKind.VIDEO -> "Chosen videos"
        MediaKind.PHOTO -> "Chosen photos"
        MediaKind.MUSIC -> "Chosen music"
    }
    val addLabel = when (kind) {
        MediaKind.VIDEO -> "Choose videos"
        MediaKind.PHOTO -> "Choose photos"
        MediaKind.MUSIC -> "Choose music"
    }

    Column(modifier = Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (ids.isEmpty()) emptyLabel else "$chosenPrefix · ${ids.size}",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onAdd) { Text(if (ids.isEmpty()) addLabel else "Add more", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (kind == MediaKind.VIDEO && ids.isNotEmpty()) {
            Text("Tap a video to play it on the connected Chromecast.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val shown = if (expanded) list else list.take(CHOSEN_SHOWN)
        shown.forEach { item ->
            key(item.id) {
                val resumePoint = if (kind == MediaKind.VIDEO) remember(item.id) { ResumeStore.get(item.id) } else null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.surfaceContainerLow)
                        .clickable { onPlay(item.id, item.name) }
                        .padding(
                            start = if (kind == MediaKind.MUSIC) 12.dp else 6.dp,
                            top = if (kind == MediaKind.MUSIC) 8.dp else 6.dp,
                            bottom = if (kind == MediaKind.MUSIC) 8.dp else 6.dp,
                            end = 2.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (kind) {
                        MediaKind.VIDEO -> Thumbnail(item.id, kind = "v")
                        MediaKind.PHOTO -> Thumbnail(item.id, kind = "i")
                        MediaKind.MUSIC -> Unit
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val meta = if (kind == MediaKind.PHOTO) {
                            formatBytes(item.size)
                        } else {
                            "${formatDuration(item.durationMs)} · ${formatBytes(item.size)}"
                        }
                        Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (resumePoint != null && resumePoint.durationSec > 0) {
                            val frac = (resumePoint.positionSec.toFloat() / resumePoint.durationSec).coerceIn(0f, 1f)
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)),
                                color = scheme.primary.copy(alpha = 0.65f),
                                trackColor = scheme.outlineVariant.copy(alpha = 0.3f),
                            )
                        }
                    }
                    IconButton(onClick = { onRemove(item.id) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove ${item.name}", tint = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (list.size > CHOSEN_SHOWN) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (expanded) "Show fewer" else "Show all ${list.size}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun queryChosenItems(context: Context, kind: MediaKind, ids: Set<Long>): List<ChosenMediaItem> = runCatching {
    val uri: Uri
    val projection: Array<String>
    val fallbackName: String
    when (kind) {
        MediaKind.VIDEO -> {
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
            )
            fallbackName = "video"
        }
        MediaKind.PHOTO -> {
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
            )
            fallbackName = "photo"
        }
        MediaKind.MUSIC -> {
            uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
            )
            fallbackName = "track"
        }
    }
    ids.toList().chunked(400).flatMap { part ->
        context.contentResolver.query(
            uri,
            projection,
            "${MediaStore.MediaColumns._ID} IN (${part.joinToString(",")})",
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    if (kind == MediaKind.PHOTO) {
                        add(ChosenMediaItem(c.getLong(0), c.getString(1) ?: fallbackName, 0L, c.getLong(2)))
                    } else {
                        add(ChosenMediaItem(c.getLong(0), c.getString(1) ?: fallbackName, c.getLong(2), c.getLong(3)))
                    }
                }
            }
        }.orEmpty()
    }
}.getOrDefault(emptyList())
