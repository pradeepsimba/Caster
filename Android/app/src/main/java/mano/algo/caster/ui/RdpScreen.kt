package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.FreeRdpNative
import mano.algo.caster.remote.RdpSession

@Composable
fun RdpScreen(
    state: RdpSession.State,
    onDisconnect: () -> Unit,
    onReconnect: (ConnectionProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(context) { RdpSession.init(context) }
    val hostView = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val gestureScope = rememberCoroutineScope()
    var keyboardView by remember { mutableStateOf<RdpKeyboardInputView?>(null) }

    val hideKeyboard = {
        keyboardView?.clearFocus()
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    BackHandler {
        hideKeyboard()
        onDisconnect()
    }

    DisposableEffect(Unit) {
        onDispose { hideKeyboard() }
    }

    LaunchedEffect(state is RdpSession.State.Connected) {
        if (state !is RdpSession.State.Connected) hideKeyboard()
    }

    val profile = when (state) {
        is RdpSession.State.Connecting -> state.profile
        is RdpSession.State.Connected -> state.profile
        is RdpSession.State.Failed -> state.profile
        RdpSession.State.Idle -> return
    }

    val frame by RdpSession.frame.collectAsStateWithLifecycle()
    val initialFrameReady by RdpSession.initialFrameReady.collectAsStateWithLifecycle()
    val remoteClipboard by RdpSession.remoteClipboard.collectAsStateWithLifecycle()

    val showKeyboard = {
        keyboardView?.let { view ->
            view.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            @Suppress("DEPRECATION")
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    // Automatically open the soft keyboard when the host switches to an I-beam text cursor after a tap.
    // Text copied on the PC lands on the phone's clipboard.
    LaunchedEffect(remoteClipboard) {
        if (remoteClipboard.isNotEmpty()) {
            context.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("Remote desktop", remoteClipboard))
        }
    }

    // Hide Android status/nav bars while viewing the remote desktop so nothing overlaps the RDP screen.
    DisposableEffect(state is RdpSession.State.Connected) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, hostView) }
        if (state is RdpSession.State.Connected && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    if (state !is RdpSession.State.Connected) {
        val scheme = MaterialTheme.colorScheme
        Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
            // Minimal header: title & host only (no error text or retry clutter in the header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (profile.username.isNotBlank()) "${profile.username}@${profile.host}" else profile.host,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (state is RdpSession.State.Connecting) {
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
                            text = "Negotiating RDP session",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else if (state is RdpSession.State.Failed) {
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
                                text = "Could not connect",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = state.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            val mismatch = state.certMismatch
                            if (mismatch != null) {
                                Text(
                                    text = "Old: ${mismatch.oldFingerprint.take(24)}…\nNew: ${mismatch.newFingerprint.take(24)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { RdpSession.connect(profile, trustChangedCert = true) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                ) {
                                    Text("Trust New Certificate & Connect", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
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
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // Windows App-style session state: Touch vs Trackpad Pointer mode, zoom/pan, and collapsible top pill.
    var pointerMode by remember { mutableStateOf(false) }
    var barExpanded by remember { mutableStateOf(false) }
    var keysMenuOpen by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var cursorX by remember { mutableIntStateOf(frame.width / 2) }
    var cursorY by remember { mutableIntStateOf(frame.height / 2) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .imePadding(),
    ) {
        // Hidden 1dp input view that pipes Android IME keystrokes directly into the RDP session.
        AndroidView(
            factory = { ctx ->
                RdpKeyboardInputView(ctx).also { keyboardView = it }
            },
            modifier = Modifier.size(1.dp),
        )

        val reusableBitmap = remember(frame.width, frame.height) {
            Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
        }
        val imageBitmap = remember(reusableBitmap) { reusableBitmap.asImageBitmap() }

        var bitmapTick by remember(reusableBitmap) { mutableIntStateOf(0) }

        // Atomically copy all accumulated dirty pixels since the last draw so no tiles are ever skipped.
        LaunchedEffect(frame.revision, initialFrameReady) {
            if (initialFrameReady && RdpSession.copyDirtyTo(reusableBitmap)) {
                bitmapTick++
            }
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val viewW = constraints.maxWidth
            val viewH = constraints.maxHeight
            LaunchedEffect(viewW, viewH) {
                if (viewW > 200 && viewH > 200) {
                    delay(450L)
                    val targetW = viewW.coerceIn(640, 1920)
                    val targetH = viewH.coerceIn(480, 1200)
                    RdpSession.requestResize(targetW, targetH)
                }
            }
            val aspect = frame.width.toFloat() / frame.height.toFloat()
            val maxW = maxWidth
            val maxH = maxHeight
            val (fitW, fitH) = if (maxW / maxH > aspect) {
                (maxH * aspect) to maxH
            } else {
                maxW to (maxW / aspect)
            }

            Canvas(
                modifier = Modifier
                    .size(fitW, fitH)
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    }
                    // Unified mobile touch / mouse gesture handler (zero collisions between tap, long-press, scroll, and zoom/pan)
                    .pointerInput(frame.width, frame.height, pointerMode) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val downPos = down.position
                            var isMultiTouch = false
                            var isDragging = false
                            var longPressFired = false
                            var scrollAccumY = 0f

                            fun mapX(px: Float) = kotlin.math.round(px / size.width * frame.width).toInt().coerceIn(0, frame.width - 1)
                            fun mapY(py: Float) = kotlin.math.round(py / size.height * frame.height).toInt().coerceIn(0, frame.height - 1)

                            val longPressJob = gestureScope.launch {
                                delay(viewConfiguration.longPressTimeoutMillis)
                                if (!isMultiTouch && !isDragging) {
                                    longPressFired = true
                                    if (!pointerMode) {
                                        cursorX = mapX(downPos.x)
                                        cursorY = mapY(downPos.y)
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    RdpSession.sendTap(FreeRdpNative.PTRFLAGS_BUTTON2, cursorX, cursorY)
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        longPressJob.cancel()
                                        if (!isMultiTouch && !isDragging && !longPressFired) {
                                            if (!pointerMode) {
                                                cursorX = mapX(downPos.x)
                                                cursorY = mapY(downPos.y)
                                            }
                                            RdpSession.sendTap(FreeRdpNative.PTRFLAGS_BUTTON1, cursorX, cursorY)
                                        }
                                        break
                                    }

                                    if (pressed.size >= 2) {
                                        if (!isMultiTouch) {
                                            isMultiTouch = true
                                            longPressJob.cancel()
                                        }
                                        val zoomDelta = event.calculateZoom()
                                        val panDelta = event.calculatePan()
                                        val newZoom = (zoom * zoomDelta).coerceIn(1f, 4f)
                                        if (newZoom > 1.01f || zoom > 1.01f) {
                                            zoom = if (newZoom <= 1.01f) 1f else newZoom
                                            if (zoom == 1f) {
                                                pan = Offset.Zero
                                            } else {
                                                val maxPanX = (size.width * (zoom - 1f)) / 2f
                                                val maxPanY = (size.height * (zoom - 1f)) / 2f
                                                pan = Offset(
                                                    (pan.x + panDelta.x).coerceIn(-maxPanX, maxPanX),
                                                    (pan.y + panDelta.y).coerceIn(-maxPanY, maxPanY),
                                                )
                                            }
                                        }
                                        pressed.forEach { it.consume() }
                                    } else if (!isMultiTouch) {
                                        val ch = pressed[0]
                                        if (!isDragging && !longPressFired && (ch.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                                            isDragging = true
                                            longPressJob.cancel()
                                            if (!pointerMode) {
                                                // Anchor wheel events at the finger's starting point so the window under it scrolls.
                                                cursorX = mapX(downPos.x)
                                                cursorY = mapY(downPos.y)
                                                RdpSession.sendMouse(FreeRdpNative.PTRFLAGS_MOVE, cursorX, cursorY)
                                            }
                                        }
                                        if (isDragging) {
                                            val delta = ch.positionChange()
                                            if (pointerMode) {
                                                val dx = (delta.x / size.width * frame.width * 1.4f).toInt()
                                                val dy = (delta.y / size.height * frame.height * 1.4f).toInt()
                                                cursorX = (cursorX + dx).coerceIn(0, frame.width - 1)
                                                cursorY = (cursorY + dy).coerceIn(0, frame.height - 1)
                                                RdpSession.sendMouse(FreeRdpNative.PTRFLAGS_MOVE, cursorX, cursorY)
                                            } else {
                                                // Mobile touch scroll: swipe up (delta.y < 0) scrolls down (negative wheel).
                                                scrollAccumY += delta.y
                                                val step = (scrollAccumY * 1.6f).toInt()
                                                if (kotlin.math.abs(step) >= 12) {
                                                    RdpSession.sendMouseWheel(step.coerceIn(-120, 120), cursorX, cursorY)
                                                    scrollAccumY -= step / 1.6f
                                                }
                                            }
                                            ch.consume()
                                        }
                                    }
                                }
                            } finally {
                                longPressJob.cancel()
                            }
                        }
                    },
            ) {
                @Suppress("UNUSED_EXPRESSION")
                bitmapTick
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    filterQuality = FilterQuality.Medium,
                )

                // Draw crisp Windows App cursor overlay when Trackpad Pointer Mode is active.
                if (pointerMode) {
                    val cx = cursorX.toFloat() / frame.width * size.width
                    val cy = cursorY.toFloat() / frame.height * size.height
                    val arrow = Path().apply {
                        moveTo(cx, cy)
                        lineTo(cx, cy + 26f)
                        lineTo(cx + 7f, cy + 20f)
                        lineTo(cx + 16f, cy + 20f)
                        close()
                    }
                    drawPath(arrow, color = Color.White)
                    drawPath(arrow, color = Color.Black, style = Stroke(width = 2.2f))
                }
            }
        }

        if (!initialFrameReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading desktop...", color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Windows App-style collapsible top-center control pill (stays minimal until tapped).
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x99161A23),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    IconButton(
                        onClick = {
                            hideKeyboard()
                            onDisconnect()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Disconnect",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    AnimatedVisibility(visible = barExpanded) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { pointerMode = !pointerMode },
                            ) {
                                Text(
                                    if (pointerMode) "Mouse" else "Touch",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = { showKeyboard() },
                            ) {
                                Text("Keyboard", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                            if (zoom > 1.01f) {
                                TextButton(
                                    onClick = {
                                        zoom = 1f
                                        pan = Offset.Zero
                                    },
                                ) {
                                    Text("1x", color = Color.White, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { keysMenuOpen = true },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "Special keys",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = keysMenuOpen,
                                    onDismissRequest = { keysMenuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Paste phone clipboard", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = {
                                            keysMenuOpen = false
                                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                            if (clip.isNotEmpty()) RdpSession.sendClipboardText(clip)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Ctrl + Alt + Del", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = {
                                            keysMenuOpen = false
                                            RdpSession.sendCtrlAltDel()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Win key") },
                                        onClick = {
                                            keysMenuOpen = false
                                            RdpSession.sendKey(0x5B, extended = true, release = false)
                                            RdpSession.sendKey(0x5B, extended = true, release = true)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Alt + Tab") },
                                        onClick = {
                                            keysMenuOpen = false
                                            RdpSession.sendAltTab()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Esc") },
                                        onClick = {
                                            keysMenuOpen = false
                                            RdpSession.sendKey(0x01, release = false)
                                            RdpSession.sendKey(0x01, release = true)
                                        },
                                    )
                                    val L = 0x5B to true
                                    val ctrl = 0x1D to false
                                    val shift = 0x2A to false
                                    listOf(
                                        "Show desktop (Win + D)" to arrayOf(L, 0x20 to false),
                                        "File Explorer (Win + E)" to arrayOf(L, 0x12 to false),
                                        "Run (Win + R)" to arrayOf(L, 0x13 to false),
                                        "Task Manager (Ctrl + Shift + Esc)" to arrayOf(ctrl, shift, 0x01 to false),
                                        "Close window (Alt + F4)" to arrayOf(0x38 to false, 0x3E to false),
                                        "Copy (Ctrl + C)" to arrayOf(ctrl, 0x2E to false),
                                        "Cut (Ctrl + X)" to arrayOf(ctrl, 0x2D to false),
                                        "Paste (Ctrl + V)" to arrayOf(ctrl, 0x2F to false),
                                        "Select all (Ctrl + A)" to arrayOf(ctrl, 0x1E to false),
                                        "Undo (Ctrl + Z)" to arrayOf(ctrl, 0x2C to false),
                                        "Tab" to arrayOf(0x0F to false),
                                        "Enter" to arrayOf(0x1C to false),
                                        "Delete" to arrayOf(0x53 to true),
                                        "Arrow up" to arrayOf(0x48 to true),
                                        "Arrow down" to arrayOf(0x50 to true),
                                        "Arrow left" to arrayOf(0x4B to true),
                                        "Arrow right" to arrayOf(0x4D to true),
                                        "F5 (refresh)" to arrayOf(0x3F to false),
                                    ).forEach { (label, keys) ->
                                        DropdownMenuItem(
                                            text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            onClick = {
                                                keysMenuOpen = false
                                                RdpSession.sendChord(*keys)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { barExpanded = !barExpanded },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            if (barExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Session controls",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lightweight focusable View that connects the Android soft/hardware keyboard directly to [RdpSession].
 */
private class RdpKeyboardInputView(context: Context) : View(context) {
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
                if (!text.isNullOrEmpty()) {
                    for (ch in text) {
                        if (ch == '\n') {
                            sendScancodeTap(0x1C)
                        } else {
                            RdpSession.sendUnicode(ch)
                        }
                    }
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength.coerceAtLeast(1)) { sendScancodeTap(0x0E) }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    handleAndroidKey(event)
                }
                return true
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleAndroidKey(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    private fun handleAndroidKey(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DEL -> sendScancodeTap(0x0E)
            KeyEvent.KEYCODE_ENTER -> sendScancodeTap(0x1C)
            KeyEvent.KEYCODE_TAB -> sendScancodeTap(0x0F)
            KeyEvent.KEYCODE_ESCAPE -> sendScancodeTap(0x01)
            KeyEvent.KEYCODE_DPAD_UP -> sendScancodeTap(0x48, extended = true)
            KeyEvent.KEYCODE_DPAD_DOWN -> sendScancodeTap(0x50, extended = true)
            KeyEvent.KEYCODE_DPAD_LEFT -> sendScancodeTap(0x4B, extended = true)
            KeyEvent.KEYCODE_DPAD_RIGHT -> sendScancodeTap(0x4D, extended = true)
            else -> {
                val u = event.unicodeChar
                if (u > 0) RdpSession.sendUnicode(u.toChar()) else return false
            }
        }
        return true
    }

    private fun sendScancodeTap(scancode: Int, extended: Boolean = false) {
        RdpSession.sendKey(scancode, extended = extended, release = false)
        RdpSession.sendKey(scancode, extended = extended, release = true)
    }
}
