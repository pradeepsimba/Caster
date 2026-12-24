package mano.algo.caster.ui

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.VncSession
import mano.algo.caster.server.ClipboardSync
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.VncViolet
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Full-screen VNC (RFB 3.8) remote desktop viewer with Trackpad Pointer Mode,
 * keyboard input, and two-way clipboard sync.
 */
@Composable
fun VncScreen(
    state: VncSession.State,
    onDisconnect: () -> Unit,
    onReconnect: (ConnectionProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDisconnect)
    val context = LocalContext.current
    val frameTick by VncSession.frameTick.collectAsStateWithLifecycle()
    val serverClip by VncSession.serverClipboard.collectAsStateWithLifecycle()

    LaunchedEffect(serverClip) {
        if (serverClip.isNotBlank()) {
            ClipboardSync.push(serverClip, "VNC")
        }
    }

    var pointerMode by remember { mutableStateOf(true) }
    var zoom by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var showInputBar by remember { mutableStateOf(false) }
    var typedText by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0C10))
            .imePadding(),
    ) {
        // Top control bar
        Surface(color = Color(0xFF131720), tonalElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDisconnect) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Disconnect", tint = Color.White)
                }
                val title = when (state) {
                    is VncSession.State.Connected -> state.desktopName
                    is VncSession.State.Connecting -> "Connecting ${state.profile.host}…"
                    is VncSession.State.Error -> "VNC Error"
                    VncSession.State.Idle -> "VNC"
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state is VncSession.State.Connected) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(7.dp).background(LiveGreen, RoundedCornerShape(50)))
                            Text("${state.width}×${state.height} · RFB", color = Color(0xFF9CA3AF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (zoom > 1.01f) {
                    TextButton(onClick = { zoom = 1f; pan = androidx.compose.ui.geometry.Offset.Zero }) {
                        Text("1x", color = Color.White, fontSize = 11.sp)
                    }
                }
                FilterChip(
                    selected = pointerMode,
                    onClick = { pointerMode = !pointerMode },
                    label = { Text(if (pointerMode) "Trackpad" else "Touch", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VncViolet.copy(alpha = 0.25f),
                        selectedLabelColor = Color.White,
                        labelColor = Color(0xFFD1D5DB),
                    ),
                )
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()
                            ?.takeIf { it.isNotBlank() }
                            ?: ClipboardSync.latest.value?.text.orEmpty()
                        if (clip.isNotBlank()) {
                            VncSession.sendClipboard(clip)
                            VncSession.sendText(clip)
                            Toast.makeText(context, "Pasted to VNC", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text("Paste", color = Color.White, fontSize = 11.sp)
                }
                IconButton(onClick = { VncSession.requestFullRefresh() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = Color.White)
                }
            }
        }

        // Canvas area
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (state) {
                is VncSession.State.Connecting -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = VncViolet)
                        Text("Connecting to ${state.profile.host}:${state.profile.port}…", color = Color(0xFFD1D5DB), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                is VncSession.State.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(state.message, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { onReconnect(state.profile) }) { Text("Retry") }
                            TextButton(onClick = onDisconnect) { Text("Close", color = Color.White) }
                        }
                    }
                }
                is VncSession.State.Connected -> {
                    val bmp = VncSession.bitmap
                    if (bmp != null) {
                        var cursorX by remember { mutableIntStateOf(state.width / 2) }
                        var cursorY by remember { mutableIntStateOf(state.height / 2) }
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = pan.x
                                    translationY = pan.y
                                }
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, panChange, zoomChange, _ ->
                                        if (zoomChange != 1f || zoom > 1.01f) {
                                            zoom = (zoom * zoomChange).coerceIn(1f, 4f)
                                            pan = if (zoom <= 1.01f) androidx.compose.ui.geometry.Offset.Zero else pan + panChange
                                        }
                                    }
                                }
                                .pointerInput(state.width, state.height, pointerMode) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val startPos = down.position
                                        var moved = false
                                        var lastPos = startPos

                                        if (!pointerMode) {
                                            cursorX = (startPos.x / size.width * state.width).roundToInt().coerceIn(0, state.width - 1)
                                            cursorY = (startPos.y / size.height * state.height).roundToInt().coerceIn(0, state.height - 1)
                                            VncSession.sendPointer(1, cursorX, cursorY)
                                        }

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                if (!pointerMode) {
                                                    VncSession.sendPointer(0, cursorX, cursorY)
                                                } else if (!moved) {
                                                    VncSession.sendPointer(1, cursorX, cursorY)
                                                    VncSession.sendPointer(0, cursorX, cursorY)
                                                }
                                                break
                                            }
                                            val delta = change.position - lastPos
                                            if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > 8f) {
                                                moved = true
                                            }
                                            if (pointerMode) {
                                                val scaleX = state.width.toFloat() / size.width.coerceAtLeast(1)
                                                val scaleY = state.height.toFloat() / size.height.coerceAtLeast(1)
                                                cursorX = (cursorX + (delta.x * scaleX * 1.4f)).roundToInt().coerceIn(0, state.width - 1)
                                                cursorY = (cursorY + (delta.y * scaleY * 1.4f)).roundToInt().coerceIn(0, state.height - 1)
                                                VncSession.sendPointer(0, cursorX, cursorY)
                                            } else {
                                                cursorX = (change.position.x / size.width * state.width).roundToInt().coerceIn(0, state.width - 1)
                                                cursorY = (change.position.y / size.height * state.height).roundToInt().coerceIn(0, state.height - 1)
                                                VncSession.sendPointer(1, cursorX, cursorY)
                                            }
                                            lastPos = change.position
                                            change.consume()
                                        }
                                    }
                                },
                        ) {
                            @Suppress("UNUSED_EXPRESSION")
                            frameTick
                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                            )
                            if (pointerMode) {
                                val cx = cursorX.toFloat() / state.width * size.width
                                val cy = cursorY.toFloat() / state.height * size.height
                                val arrow = Path().apply {
                                    moveTo(cx, cy)
                                    lineTo(cx, cy + 24f)
                                    lineTo(cx + 7f, cy + 18f)
                                    lineTo(cx + 15f, cy + 20f)
                                    close()
                                }
                                drawPath(arrow, Color.White)
                                drawPath(arrow, Color.Black, style = Stroke(width = 2f))
                            }
                        }
                    }
                }
                VncSession.State.Idle -> Unit
            }
        }

        // Optional inline text input bar
        if (showInputBar) {
            Surface(color = Color(0xFF171B26)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicTextField(
                        value = typedText,
                        onValueChange = { typedText = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(VncViolet),
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xFF232836), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .focusRequester(focusRequester),
                    )
                    Button(onClick = {
                        if (typedText.isNotEmpty()) {
                            VncSession.sendText(typedText)
                            typedText = ""
                        }
                    }) { Text("Send") }
                }
            }
        }

        // Quick key bar
        Surface(color = Color(0xFF131720)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VncKeyPill("Type") {
                    showInputBar = !showInputBar
                    if (showInputBar) keyboard?.show()
                }
                VncKeyPill("Esc") { tapKeysym(0xFF1B) }
                VncKeyPill("Tab") { tapKeysym(0xFF09) }
                VncKeyPill("Enter") { tapKeysym(0xFF0D) }
                VncKeyPill("Bksp") { tapKeysym(0xFF08) }
                VncKeyPill("Super") { tapKeysym(0xFFEB) }
                VncKeyPill("Right Click") {
                    VncSession.sendPointer(4, 0, 0)
                    VncSession.sendPointer(0, 0, 0)
                }
                VncKeyPill("Paste Clip") {
                    val clip = context.getSystemService(ClipboardManager::class.java)
                        ?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                    if (clip.isNotEmpty()) {
                        VncSession.sendClipboard(clip)
                        Toast.makeText(context, "Sent clipboard to VNC", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

private fun tapKeysym(keysym: Int) {
    VncSession.sendKey(keysym, true)
    VncSession.sendKey(keysym, false)
}

@Composable
private fun VncKeyPill(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF232836),
        contentColor = Color.White,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
