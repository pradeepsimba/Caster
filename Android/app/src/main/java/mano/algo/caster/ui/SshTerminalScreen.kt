package mano.algo.caster.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.SftpEntry
import mano.algo.caster.remote.SshSession
import mano.algo.caster.remote.SshSnippetStore
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.WarnAmber

private val ANSI_COLORS = listOf(
    Color(0xFF1E1E1E), // 0 black
    Color(0xFFE06C75), // 1 red
    Color(0xFF98C379), // 2 green
    Color(0xFFE5C07B), // 3 yellow
    Color(0xFF61AFEF), // 4 blue
    Color(0xFFC678DD), // 5 magenta
    Color(0xFF56B6C2), // 6 cyan
    Color(0xFFDCDFE4), // 7 white
    Color(0xFF5C6370), // 8 bright black
    Color(0xFFFF7A85), // 9 bright red
    Color(0xFFB5E890), // 10 bright green
    Color(0xFFFFD68A), // 11 bright yellow
    Color(0xFF7CC4FF), // 12 bright blue
    Color(0xFFE29BFF), // 13 bright magenta
    Color(0xFF73DCE8), // 14 bright cyan
    Color(0xFFFFFFFF), // 15 bright white
)

internal val FolderIcon: ImageVector by lazy {
    ImageVector.Builder("Folder", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(10f, 4f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            horizontalLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            horizontalLineTo(12f)
            close()
        }
    }.build()
}

internal val FileIcon: ImageVector by lazy {
    ImageVector.Builder("File", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(14f, 2f)
            horizontalLineTo(6f)
            curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
            lineTo(4f, 20f)
            curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
            horizontalLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
            verticalLineTo(8f)
            close()
            moveTo(13f, 9f)
            verticalLineTo(3.5f)
            lineTo(18.5f, 9f)
            close()
        }
    }.build()
}

internal val UploadIcon: ImageVector by lazy {
    ImageVector.Builder("Upload", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(9f, 16f)
            horizontalLineTo(15f)
            verticalLineTo(10f)
            horizontalLineTo(19f)
            lineTo(12f, 3f)
            lineTo(5f, 10f)
            horizontalLineTo(9f)
            close()
            moveTo(5f, 18f)
            horizontalLineTo(19f)
            verticalLineTo(20f)
            horizontalLineTo(5f)
            close()
        }
    }.build()
}

internal val GridViewIcon: ImageVector by lazy {
    ImageVector.Builder("GridView", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 3f); horizontalLineTo(10f); verticalLineTo(10f); horizontalLineTo(3f); close()
            moveTo(14f, 3f); horizontalLineTo(21f); verticalLineTo(10f); horizontalLineTo(14f); close()
            moveTo(3f, 14f); horizontalLineTo(10f); verticalLineTo(21f); horizontalLineTo(3f); close()
            moveTo(14f, 14f); horizontalLineTo(21f); verticalLineTo(21f); horizontalLineTo(14f); close()
        }
    }.build()
}

internal val ListViewIcon: ImageVector by lazy {
    ImageVector.Builder("ListView", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 5f); horizontalLineTo(21f); verticalLineTo(7f); horizontalLineTo(3f); close()
            moveTo(3f, 11f); horizontalLineTo(21f); verticalLineTo(13f); horizontalLineTo(3f); close()
            moveTo(3f, 17f); horizontalLineTo(21f); verticalLineTo(19f); horizontalLineTo(3f); close()
        }
    }.build()
}

@Composable
fun SshTerminalScreen(
    state: SshSession.State,
    onDisconnect: () -> Unit,
    onReconnect: (ConnectionProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hideKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSnippets by remember { mutableStateOf(false) }
    var newSnippetLabel by remember { mutableStateOf("") }
    var newSnippetCmd by remember { mutableStateOf("") }
    val snippets by SshSnippetStore.snippets.collectAsStateWithLifecycle()
    LaunchedEffect(context) { SshSnippetStore.ensureLoaded(context) }
    var editingEntry by remember { mutableStateOf<SftpEntry?>(null) }

    BackHandler {
        hideKeyboard()
        if (state is SshSession.State.Connected && selectedTab != 0) {
            selectedTab = 0
        } else {
            onDisconnect()
        }
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { hideKeyboard() }
    }

    LaunchedEffect(state is SshSession.State.Connected) {
        if (state !is SshSession.State.Connected) hideKeyboard()
    }

    val profile = when (state) {
        is SshSession.State.Connecting -> state.profile
        is SshSession.State.Connected -> state.profile
        is SshSession.State.Failed -> state.profile
        SshSession.State.Idle -> return
    }

    val scheme = MaterialTheme.colorScheme

    if (state !is SshSession.State.Connected) {
        Column(modifier = modifier.fillMaxSize()) {
            // Minimal header: title & host only (error details and Retry live in the card below)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    hideKeyboard()
                    onDisconnect()
                }) {
                    Icon(Icons.Default.Close, contentDescription = "Disconnect")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.displayTitle(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val statusColor = when (state) {
                            is SshSession.State.Connecting -> WarnAmber
                            is SshSession.State.Failed -> scheme.error
                            else -> scheme.outline
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                        Text(
                            text = "${profile.username.ifBlank { "ssh" }}@${profile.host}:${profile.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (state is SshSession.State.Connecting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 3.dp)
                        Text(
                            text = "Connecting to ${profile.host}...",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Authenticating via SSH",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else if (state is SshSession.State.Failed) {
                val isTimeout = state.reason.contains("timeout", ignoreCase = true) ||
                    state.reason.contains("timed out", ignoreCase = true)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CasterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.error.copy(alpha = 0.14f),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = scheme.error,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (isTimeout) "Connection timed out" else "Could not connect",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = state.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onReconnect(profile) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Retry")
                            }
                            if (state.reason.startsWith("Host key changed")) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { SshSession.trustNewHostKey(profile) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                ) { Text("Trust the new key", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    editingEntry?.let { file ->
        SftpEditorScreen(
            entry = file,
            onClose = { editingEntry = null },
            modifier = modifier,
        )
        return
    }

    // ConnectionsScreen is hosted inside HorizontalPager (which consumes systemBar insets),
    // so apply imePadding() here to keep the terminal and extra-keys bar above the soft keyboard.
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Minimal top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                hideKeyboard()
                onDisconnect()
            }) {
                Icon(Icons.Default.Close, contentDescription = "Disconnect")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(LiveGreen),
                    )
                    Text(
                        text = "${profile.username.ifBlank { "ssh" }}@${profile.host}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selectedTab == 0) {
                TextButton(onClick = {
                    val text = mano.algo.caster.remote.SessionLog.read(profile.id)
                    if (text.isBlank()) {
                        Toast.makeText(context, "No saved output yet", Toast.LENGTH_SHORT).show()
                    } else {
                        val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_SUBJECT, "${profile.displayTitle()} log")
                            putExtra(android.content.Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(android.content.Intent.createChooser(share, "Save session log"))
                    }
                }) {
                    Text("Save log", fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = { showSnippets = true }) {
                    Text("Snippets", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (showSnippets) {
            AlertDialog(
                onDismissRequest = { showSnippets = false },
                title = { Text("SSH Command Snippets", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        snippets.forEach { snip ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        SshSession.sendText(snip.command + "\n")
                                        showSnippets = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(snip.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            snip.command,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = { SshSnippetStore.remove(context, snip.id) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Delete snippet", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        if (profile.privateKeyPem.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val pub = mano.algo.caster.remote.SshKeyGen.publicKeyFromPrivate(
                                        profile.privateKeyPem,
                                        profile.passphrase,
                                    )
                                    if (pub != null) {
                                        SshSession.sendText(mano.algo.caster.remote.SshKeyGen.buildInstallCommand(pub) + "\n")
                                        showSnippets = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Install Key on Server (ssh-copy-id)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedTextField(
                            value = newSnippetLabel,
                            onValueChange = { newSnippetLabel = it },
                            label = { Text("New snippet name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = newSnippetCmd,
                            onValueChange = { newSnippetCmd = it },
                            label = { Text("Command") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                if (newSnippetLabel.isNotBlank() && newSnippetCmd.isNotBlank()) {
                                    SshSnippetStore.add(context, newSnippetLabel, newSnippetCmd)
                                    newSnippetLabel = ""
                                    newSnippetCmd = ""
                                }
                            },
                            enabled = newSnippetLabel.isNotBlank() && newSnippetCmd.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Save Snippet")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSnippets = false }) { Text("Close") }
                },
            )
        }

        // Sleek pill switcher for Terminal / SFTP
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            shape = RoundedCornerShape(16.dp),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ModePill(
                    label = "Terminal",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                ModePill(
                    label = "SFTP Files",
                    selected = selectedTab == 1,
                    onClick = {
                        hideKeyboard()
                        selectedTab = 1
                        SshSession.openSftp()
                    },
                    modifier = Modifier.weight(1f),
                )
                ModePill(
                    label = "Quick",
                    selected = selectedTab == 2,
                    onClick = {
                        hideKeyboard()
                        selectedTab = 2
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        when (selectedTab) {
            0 -> TerminalPane(
                autoShowKeyboard = false,
                onHideKeyboard = hideKeyboard,
                modifier = Modifier.weight(1f),
            )
            1 -> SftpPane(
                onEditFile = { editingEntry = it },
                modifier = Modifier.weight(1f),
            )
            else -> ServerDashboardPane(
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) scheme.primaryContainer else Color.Transparent,
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TerminalPane(
    autoShowKeyboard: Boolean,
    onHideKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snapshot by SshSession.terminal.collectAsStateWithLifecycle()
    val latestSnapshot by rememberUpdatedState(snapshot)
    val listState = rememberLazyListState()
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var inputView by remember { mutableStateOf<TerminalInputView?>(null) }
    val scheme = MaterialTheme.colorScheme

    val showKeyboard = {
        inputView?.let { view ->
            view.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            @Suppress("DEPRECATION")
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    val sendCharWithModifiers: (Char) -> Unit = { ch ->
        if (ctrlActive) {
            val ctrlByte = ctrlCharToByte(ch)
            if (ctrlByte != null) {
                if (altActive) {
                    SshSession.sendBytes(byteArrayOf(0x1B, ctrlByte))
                } else {
                    SshSession.sendBytes(byteArrayOf(ctrlByte))
                }
            } else {
                SshSession.sendText(ch.toString())
            }
            ctrlActive = false
            altActive = false
        } else if (altActive) {
            SshSession.sendText("\u001B$ch")
            altActive = false
        } else {
            SshSession.sendText(ch.toString())
        }
    }

    val sendArrowOrNav: (String, String) -> Unit = { normalCode, modCode ->
        val seq = when {
            ctrlActive && altActive -> "\u001B[1;7$modCode"
            ctrlActive -> "\u001B[1;5$modCode"
            altActive -> "\u001B[1;3$modCode"
            snapshot.applicationCursorKeys -> "\u001BO$normalCode"
            else -> "\u001B[$normalCode"
        }
        ctrlActive = false
        altActive = false
        SshSession.sendText(seq)
    }

    // Keep live state synced onto the Android InputConnection view.
    LaunchedEffect(inputView, ctrlActive, altActive, snapshot.applicationCursorKeys) {
        inputView?.onCommitText = { text ->
            for (ch in text) {
                if (ch == '\n' || ch == '\r') {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\r")
                } else {
                    sendCharWithModifiers(ch)
                }
            }
        }
        inputView?.onSpecialKey = { keyCode ->
            when (keyCode) {
                KeyEvent.KEYCODE_DEL -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendBytes(byteArrayOf(0x7F))
                }
                KeyEvent.KEYCODE_FORWARD_DEL -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\u001B[3~")
                }
                KeyEvent.KEYCODE_ENTER -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\r")
                }
                KeyEvent.KEYCODE_TAB -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendBytes(byteArrayOf(0x09))
                }
                KeyEvent.KEYCODE_ESCAPE -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendBytes(byteArrayOf(0x1B))
                }
                KeyEvent.KEYCODE_DPAD_UP -> sendArrowOrNav("A", "A")
                KeyEvent.KEYCODE_DPAD_DOWN -> sendArrowOrNav("B", "B")
                KeyEvent.KEYCODE_DPAD_RIGHT -> sendArrowOrNav("C", "C")
                KeyEvent.KEYCODE_DPAD_LEFT -> sendArrowOrNav("D", "D")
                KeyEvent.KEYCODE_MOVE_HOME -> sendArrowOrNav("H", "H")
                KeyEvent.KEYCODE_MOVE_END -> sendArrowOrNav("F", "F")
                KeyEvent.KEYCODE_PAGE_UP -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\u001B[5~")
                }
                KeyEvent.KEYCODE_PAGE_DOWN -> {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\u001B[6~")
                }
            }
        }
    }

    // Open keyboard automatically once the input view is attached (when connected), and hide it when leaving.
    androidx.compose.runtime.DisposableEffect(inputView, autoShowKeyboard) {
        val view = inputView
        val showRunnable = Runnable { showKeyboard() }
        if (autoShowKeyboard) {
            view?.post(showRunnable)
        }
        onDispose {
            view?.removeCallbacks(showRunnable)
            view?.clearFocus()
            onHideKeyboard()
        }
    }

    // Scroll to bottom when new terminal output arrives.
    LaunchedEffect(snapshot) {
        if (snapshot.lines.isNotEmpty()) {
            listState.scrollToItem(snapshot.lines.lastIndex)
        }
    }

    // Keep the bottom line visible when the keyboard resizes the viewport, without recomposing per animation frame.
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.viewportSize.height }
            .distinctUntilChanged()
            .collect {
                val lines = latestSnapshot.lines
                if (lines.isNotEmpty()) {
                    listState.scrollToItem(lines.lastIndex)
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Hidden 1dp InputConnection view streaming keystrokes live like Termux.
        AndroidView(
            factory = { ctx -> TerminalInputView(ctx).also { inputView = it } },
            modifier = Modifier.size(1.dp),
        )

        // Framed terminal surface (tap anywhere to show keyboard)
        val density = LocalDensity.current
        val charMetrics = remember(density) {
            val textPx = with(density) { 12.sp.toPx() }
            val linePx = with(density) { 17.sp.toPx() }.coerceAtLeast(1f)
            val paint = Paint().apply {
                typeface = Typeface.MONOSPACE
                textSize = textPx
            }
            val charWidth = (paint.measureText("0123456789") / 10f).coerceAtLeast(1f)
            charWidth to linePx
        }
        var surfaceSize by remember { mutableStateOf(IntSize.Zero) }
        LaunchedEffect(surfaceSize, charMetrics) {
            if (surfaceSize.width > 0 && surfaceSize.height > 0) {
                // Debounce resize during IME open/close animations so we don't flood the SSH PTY channel.
                delay(120)
                val padX = with(density) { 24.dp.toPx() }
                val padY = with(density) { 20.dp.toPx() }
                val cols = ((surfaceSize.width - padX) / charMetrics.first).toInt().coerceIn(20, 200)
                val rows = ((surfaceSize.height - padY) / charMetrics.second).toInt().coerceIn(6, 100)
                SshSession.resizePty(cols, rows)
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { surfaceSize = it }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { showKeyboard() },
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0B0E14),
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    count = snapshot.lines.size,
                    contentType = { "terminal_line" },
                ) { idx ->
                    val line = snapshot.lines[idx]
                    val isCursorLine = idx == snapshot.cursorRow
                    val cursorCol = snapshot.cursorCol
                    val annotated = remember(line, isCursorLine, cursorCol) {
                        buildAnnotatedString {
                            var lastNonSpace = line.cells.indexOfLast { it.ch != ' ' || it.inverse }
                            if (isCursorLine) lastNonSpace = maxOf(lastNonSpace, cursorCol)
                            val maxCol = (lastNonSpace + 1).coerceAtLeast(0)
                            for (col in 0 until maxCol) {
                                val cell = line.cells.getOrNull(col)
                                val ch = cell?.ch ?: ' '
                                val isCursor = isCursorLine && col == cursorCol
                                val baseFg = if (cell != null && cell.fgIndex in ANSI_COLORS.indices) {
                                    ANSI_COLORS[cell.fgIndex]
                                } else {
                                    Color(0xFFE6EDF3)
                                }
                                val fg = when {
                                    isCursor -> Color(0xFF0B0E14)
                                    cell?.inverse == true -> Color(0xFF0B0E14)
                                    else -> baseFg
                                }
                                val bg = when {
                                    isCursor -> Color(0xFF7CC4FF)
                                    cell?.inverse == true -> baseFg
                                    else -> Color.Unspecified
                                }
                                pushStyle(
                                    SpanStyle(
                                        color = fg,
                                        background = bg,
                                        fontWeight = if (cell?.bold == true) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                )
                                append(ch)
                                pop()
                            }
                        }
                    }
                    Text(
                        text = annotated,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }

        // Termux-style 2-row extra-keys bar (ESC, TAB, CTRL, ALT, symbols, navigation, arrows)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ExtraKey("ESC", Modifier.weight(1f)) {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendBytes(byteArrayOf(0x1B))
                }
                ExtraKey("/", Modifier.weight(1f)) { sendCharWithModifiers('/') }
                ExtraKey("-", Modifier.weight(1f)) { sendCharWithModifiers('-') }
                ExtraKey("HOME", Modifier.weight(1f)) { sendArrowOrNav("H", "H") }
                ExtraKey("↑", Modifier.weight(1f)) { sendArrowOrNav("A", "A") }
                ExtraKey("END", Modifier.weight(1f)) { sendArrowOrNav("F", "F") }
                ExtraKey("PGUP", Modifier.weight(1f)) {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\u001B[5~")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ExtraKey("TAB", Modifier.weight(1f)) {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendBytes(byteArrayOf(0x09))
                }
                ExtraKey("CTRL", Modifier.weight(1f), active = ctrlActive) {
                    ctrlActive = !ctrlActive
                }
                ExtraKey("ALT", Modifier.weight(1f), active = altActive) {
                    altActive = !altActive
                }
                ExtraKey("←", Modifier.weight(1f)) { sendArrowOrNav("D", "D") }
                ExtraKey("↓", Modifier.weight(1f)) { sendArrowOrNav("B", "B") }
                ExtraKey("→", Modifier.weight(1f)) { sendArrowOrNav("C", "C") }
                ExtraKey("PGDN", Modifier.weight(1f)) {
                    ctrlActive = false
                    altActive = false
                    SshSession.sendText("\u001B[6~")
                }
            }
        }
    }
}

/**
 * Lightweight focusable View that streams Android soft/hardware keyboard input directly to [SshSession],
 * matching Termux's live character-by-character terminal input.
 */
private class TerminalInputView(context: Context) : View(context) {
    var onCommitText: ((CharSequence) -> Unit)? = null
    var onSpecialKey: ((Int) -> Unit)? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_NULL
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (!text.isNullOrEmpty()) onCommitText?.invoke(text)
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength.coerceAtLeast(1)) {
                    onSpecialKey?.invoke(KeyEvent.KEYCODE_DEL)
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    handleKey(event)
                }
                return true
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleKey(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    private fun handleKey(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DEL,
            KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_MOVE_HOME,
            KeyEvent.KEYCODE_MOVE_END,
            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN -> {
                onSpecialKey?.invoke(event.keyCode)
                return true
            }
            else -> {
                if (event.isCtrlPressed) {
                    val u = event.getUnicodeChar(0)
                    if (u > 0) {
                        val ctrlByte = ctrlCharToByte(u.toChar())
                        if (ctrlByte != null) {
                            onCommitText?.invoke(ctrlByte.toInt().toChar().toString())
                            return true
                        }
                    }
                }
                val u = event.unicodeChar
                if (u > 0) {
                    onCommitText?.invoke(u.toChar().toString())
                    return true
                }
            }
        }
        return false
    }
}

@Composable
private fun ExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(32.dp),
        shape = RoundedCornerShape(9.dp),
        color = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (active) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) scheme.onPrimaryContainer else scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SftpPane(
    onEditFile: (SftpEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentPath by SshSession.sftpPath.collectAsStateWithLifecycle()
    val entries by SshSession.sftpEntries.collectAsStateWithLifecycle()
    val busy by SshSession.sftpBusy.collectAsStateWithLifecycle()
    val error by SshSession.sftpError.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    var isGridView by rememberSaveable { mutableStateOf(true) }
    var pathHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDownload by remember { mutableStateOf<SftpEntry?>(null) }

    fun navigateTo(targetPath: String) {
        if (currentPath.isNotBlank() && currentPath != targetPath) {
            pathHistory = pathHistory + currentPath
        }
        SshSession.openSftp(targetPath)
    }

    BackHandler(enabled = pathHistory.isNotEmpty() || currentPath != "/") {
        if (pathHistory.isNotEmpty()) {
            val prev = pathHistory.last()
            pathHistory = pathHistory.dropLast(1)
            SshSession.openSftp(prev)
        } else {
            val parent = currentPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
            SshSession.openSftp(parent)
        }
    }
    var pendingDelete by remember { mutableStateOf<SftpEntry?>(null) }
    var showMkdir by remember { mutableStateOf(false) }
    var newDirName by remember { mutableStateOf("") }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val target = pendingDownload
        pendingDownload = null
        if (uri != null && target != null) {
            scope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        SshSession.downloadFile(target.path, out)
                    } ?: Result.failure(IllegalStateException("Cannot open destination"))
                }
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Downloaded ${target.name}" else "Download failed: ${res.exceptionOrNull()?.message}",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val (fileName, res) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val name = resolveDisplayName(context, uri)
                    val remotePath = if (currentPath == "/") "/$name" else "${currentPath.trimEnd('/')}/$name"
                    val r = context.contentResolver.openInputStream(uri)?.use { input ->
                        SshSession.uploadFile(input, remotePath)
                    } ?: Result.failure(IllegalStateException("Cannot read file"))
                    name to r
                }
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Uploaded $fileName" else "Upload failed: ${res.exceptionOrNull()?.message}",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Path & actions bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        val parent = currentPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
                        navigateTo(parent)
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Up",
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = currentPath,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { isGridView = !isGridView },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (isGridView) ListViewIcon else GridViewIcon,
                        contentDescription = if (isGridView) "List view" else "Grid view",
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = { showMkdir = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Folder", modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(4.dp))
                FilledTonalButton(
                    onClick = { uploadLauncher.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(UploadIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upload", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (error != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = scheme.errorContainer.copy(alpha = 0.5f),
            ) {
                Text(
                    text = error ?: "",
                    color = scheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (busy) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 3.dp)
            }
        } else if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = "Empty folder",
                    message = "Upload files or create a new folder to get started.",
                )
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 108.dp),
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(entries.size, key = { entries[it].path }) { idx ->
                    val entry = entries[idx]
                    val openPrimary: () -> Unit = {
                        when {
                            entry.isDir -> navigateTo(entry.path)
                            isLikelyTextFile(entry.name) -> onEditFile(entry)
                            else -> {
                                pendingDownload = entry
                                saveLauncher.launch(entry.name)
                            }
                        }
                    }
                    SftpGridCard(
                        entry = entry,
                        onOpen = openPrimary,
                        onEdit = { onEditFile(entry) },
                        onDownload = {
                            pendingDownload = entry
                            saveLauncher.launch(entry.name)
                        },
                        onDelete = { pendingDelete = entry },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(entries.size, key = { entries[it].path }) { idx ->
                    val entry = entries[idx]
                    val openPrimary: () -> Unit = {
                        when {
                            entry.isDir -> navigateTo(entry.path)
                            isLikelyTextFile(entry.name) -> onEditFile(entry)
                            else -> {
                                pendingDownload = entry
                                saveLauncher.launch(entry.name)
                            }
                        }
                    }
                    SftpEntryRow(
                        entry = entry,
                        onOpen = openPrimary,
                        onEdit = { onEditFile(entry) },
                        onDownload = {
                            pendingDownload = entry
                            saveLauncher.launch(entry.name)
                        },
                        onDelete = { pendingDelete = entry },
                    )
                }
            }
        }
    }

    if (showMkdir) {
        AlertDialog(
            onDismissRequest = { showMkdir = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newDirName,
                    onValueChange = { newDirName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    enabled = newDirName.isNotBlank(),
                    onClick = {
                        val name = newDirName.trim()
                        newDirName = ""
                        showMkdir = false
                        scope.launch {
                            val res = SshSession.mkdir(name)
                            if (res.isFailure) {
                                Toast.makeText(
                                    context,
                                    "Create folder failed: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showMkdir = false }) { Text("Cancel") }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (target.isDir) "Delete folder?" else "Delete file?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("Delete \"${target.name}\" from the remote server?") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            val res = SshSession.deleteEntry(target)
                            if (res.isFailure) {
                                Toast.makeText(
                                    context,
                                    "Delete failed: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

internal fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                val name = cursor.getString(idx)?.trim()
                if (!name.isNullOrEmpty()) return name
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
        ?: "upload.bin"
}

@Composable
private fun SftpGridCard(
    entry: SftpEntry,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val ext = remember(entry.name) { entry.name.substringAfterLast('.', "").uppercase().take(4) }
    val badgeTint = remember(entry.isDir, ext) { sftpBadgeColor(entry.isDir, ext, scheme.primary) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                SftpEntryMenu(
                    entry = entry,
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    onOpen = onOpen,
                    onEdit = onEdit,
                    onDownload = onDownload,
                    onDelete = onDelete,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = badgeTint.copy(alpha = 0.14f),
                    modifier = Modifier.size(50.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (entry.isDir) {
                            Icon(
                                imageVector = FolderIcon,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(26.dp),
                            )
                        } else if (ext.isNotEmpty() && !entry.name.startsWith('.')) {
                            Text(
                                text = ext,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeTint,
                                maxLines = 1,
                            )
                        } else {
                            Icon(
                                imageVector = FileIcon,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (entry.isDir) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = if (entry.isDir) "Folder" else formatBytes(entry.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SftpEntryRow(
    entry: SftpEntry,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (entry.isDir) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerHigh,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (entry.isDir) FolderIcon else FileIcon,
                        contentDescription = null,
                        tint = if (entry.isDir) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (entry.isDir) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (entry.isDir) entry.permissions else "${formatBytes(entry.sizeBytes)} · ${entry.permissions}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (entry.isDir) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                SftpEntryMenu(
                    entry = entry,
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    onOpen = onOpen,
                    onEdit = onEdit,
                    onDownload = onDownload,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun SftpEntryMenu(
    entry: SftpEntry,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        if (entry.isDir) {
            DropdownMenuItem(
                text = { Text("Open") },
                onClick = {
                    onDismiss()
                    onOpen()
                },
            )
        } else {
            DropdownMenuItem(
                text = { Text("Edit") },
                onClick = {
                    onDismiss()
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text("Download") },
                onClick = {
                    onDismiss()
                    onDownload()
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Delete", color = scheme.error) },
            onClick = {
                onDismiss()
                onDelete()
            },
        )
    }
}

private val BINARY_EXTENSIONS = setOf(
    "mp4", "mkv", "avi", "mov", "webm", "mp3", "wav", "flac", "ogg", "m4a",
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "ico",
    "zip", "tar", "gz", "bz2", "xz", "7z", "rar",
    "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "jar", "class", "dat", "ttf", "otf", "apk", "so", "exe", "dll", "bin", "iso", "img", "db", "sqlite",
)

internal fun isLikelyTextFile(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext.isEmpty() || ext !in BINARY_EXTENSIONS
}

internal fun sftpBadgeColor(isDir: Boolean, ext: String, primary: Color): Color {
    if (isDir) return primary
    return when (ext) {
        "PY", "SH", "BASH", "ZSH" -> Color(0xFF22C55E)
        "JSON", "YML", "YAML", "TOML" -> Color(0xFFF59E0B)
        "JS", "TS", "TSX", "KT", "JAVA" -> Color(0xFF38BDF8)
        "MD", "TXT", "LOG", "CONF", "ENV" -> Color(0xFFA78BFA)
        else -> Color(0xFF94A3B8)
    }
}

private fun ctrlCharToByte(ch: Char): Byte? = when (val lower = ch.lowercaseChar()) {
    in 'a'..'z' -> (lower.code - 'a'.code + 1).toByte()
    '@', ' ' -> 0x00.toByte()
    '[' -> 0x1B.toByte()
    '\\' -> 0x1C.toByte()
    ']' -> 0x1D.toByte()
    '^' -> 0x1E.toByte()
    '_' -> 0x1F.toByte()
    else -> null
}

