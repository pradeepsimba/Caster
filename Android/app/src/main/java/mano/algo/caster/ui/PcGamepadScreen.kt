package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import mano.algo.caster.remote.GamepadLayout
import mano.algo.caster.remote.GamepadLayoutStore
import mano.algo.caster.remote.GamepadOptions
import mano.algo.caster.remote.GamepadSensors
import mano.algo.caster.remote.GamepadState
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.SensorMode
import kotlin.math.roundToInt

private enum class PadMode { PLAY, LAYOUTS, OPTIONS, EDIT }

/**
 * A game controller on the whole screen (landscape). The controls come from a layout: the built-in one has a D-pad,
 * two sticks, four face buttons, L1/L2/R1/R2, Select and Start, and the owner can make a layout for each game
 * (add, move, resize and remove controls) and switch between them. The buttons can be named like an Xbox, PlayStation 5
 * or Nintendo controller, and the motion sensor can steer, tilt the left stick or look around with the mouse (see
 * [GamepadOptions]; the maths is in [GamepadSensors]). The pieces live in `PcGamepadControls`, `PcGamepadPanels` and
 * `PcGamepadSensor`.
 *
 * The PC app turns it into keyboard keys and mouse movement (no driver needed); which key each button presses is
 * written in the PC app's README, and a layout can have its own keys there (matched by the layout's name). Several
 * fingers work at the same time, as every control follows its own finger. The state is sent as a whole about 12
 * times a second while something is held, and straight away on every change.
 */
@Composable
internal fun PcGamepadScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    GamepadLayoutStore.init(context) // reads the saved layouts once; later calls do nothing
    val book by GamepadLayoutStore.book.collectAsStateWithLifecycle()
    val options by GamepadLayoutStore.options.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(PadMode.PLAY) }
    var draft by remember { mutableStateOf<GamepadLayout?>(null) } // the layout being edited
    var selected by remember { mutableStateOf<Long?>(null) }
    var picking by remember { mutableStateOf(false) }
    val layout = if (mode == PadMode.EDIT) draft ?: book.current() else book.current()

    var pad by remember { mutableStateOf(GamepadState()) }
    var tilt by remember { mutableStateOf(0 to 0) } // what the motion sensor says (x, y)
    var recenter by remember { mutableIntStateOf(0) }
    var sensorMissing by remember { mutableStateOf(false) }
    var barOpen by remember { mutableStateOf(true) }

    // Each control changes only its own part of the state, from the latest state (two fingers can land in one frame).
    val update: ((GamepadState) -> GamepadState) -> Unit = { change -> pad = change(pad) }

    // The sensor fills in the stick it drives while that stick is not being touched.
    val shown = if (mode == PadMode.PLAY) GamepadSensors.merge(pad, options.sensor, tilt.first, tilt.second) else pad

    fun idle() {
        pad = GamepadState()
        tilt = 0 to 0
    }

    fun finishEditing() {
        draft?.let { done -> GamepadLayoutStore.update { it.with(done) } }
        draft = null
        selected = null
        mode = PadMode.PLAY
    }

    fun startEditing(target: GamepadLayout) {
        idle()
        if (GamepadLayoutStore.book.value.isBuiltIn(target.name)) {
            // The built-in layout cannot be changed: edit a copy of it.
            GamepadLayoutStore.update { it.create("My layout", target) }
            draft = GamepadLayoutStore.book.value.current()
        } else {
            GamepadLayoutStore.update { it.use(target.name) }
            draft = target
        }
        selected = null
        mode = PadMode.EDIT
    }

    // Landscape while the controller is open, then back to what it was.
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (before != null) activity.requestedOrientation = before
            // Every key the PC holds must come up, whatever way the screen was left.
            repeat(3) { PcRemoteController.sendGamepad(GamepadState()) }
        }
    }
    // Do not lose a layout that is being edited when the screen is closed or the app goes away.
    val latestDraft by rememberUpdatedState(draft)
    DisposableEffect(Unit) {
        onDispose { latestDraft?.let { done -> GamepadLayoutStore.update { it.with(done) } } }
    }
    // A finger that went up while the app was not looking must not leave a button down.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        idle()
        repeat(3) { PcRemoteController.sendGamepad(GamepadState()) }
        latestDraft?.let { done -> GamepadLayoutStore.update { it.with(done) } }
    }

    GamepadSensorEffect(
        mode = if (mode == PadMode.PLAY || mode == PadMode.OPTIONS) options.sensor else SensorMode.OFF,
        options = options,
        recenter = recenter,
        onAxes = { x, y -> tilt = x to y },
        onUnavailable = {
            GamepadLayoutStore.updateOptions { it.copy(sensor = SensorMode.OFF) }
            sensorMissing = true
        },
    )

    // Send on every change, and repeat while something is held so the PC knows the phone is still there.
    val latest by rememberUpdatedState(shown)
    LaunchedEffect(shown) { PcRemoteController.sendGamepad(shown) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(HEARTBEAT_MS)
            if (!latest.isIdle()) PcRemoteController.sendGamepad(latest)
        }
    }
    // The PC may have its own keys for this game: tell it which layout is open (again and again, so one lost message does not matter).
    LaunchedEffect(layout.name) {
        while (true) {
            PcRemoteController.sendGamepadProfile(layout.name)
            delay(PROFILE_EVERY_MS)
        }
    }

    Dialog(
        onDismissRequest = {
            when (mode) {
                PadMode.PLAY -> onClose()
                PadMode.LAYOUTS, PadMode.OPTIONS -> mode = PadMode.PLAY
                PadMode.EDIT -> finishEditing()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = true),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (window != null) {
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                window.setDimAmount(0f)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, view).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0E1116)) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }
                val unit = minOf(widthPx, heightPx)

                // The empty background: in the editor a tap there clears the selection.
                if (mode == PadMode.EDIT) {
                    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { selected = null } })
                }

                layout.items.forEach { item -> key(item.id) {
                    val control = item.control
                    val w = item.size * unit * (if (control.wide) WIDE_W else 1f)
                    val h = item.size * unit * (if (control.wide) WIDE_H else 1f)
                    val itemModifier = Modifier
                        .offset { IntOffset((item.x * widthPx - w / 2).roundToInt(), (item.y * heightPx - h / 2).roundToInt()) }
                        .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    if (mode == PadMode.EDIT) {
                        EditableControl(
                            item = item,
                            style = options.style,
                            selected = selected == item.id,
                            modifier = itemModifier,
                            onSelect = { selected = item.id },
                            onDrag = { dx, dy ->
                                selected = item.id
                                draft = (draft ?: layout).move(item.id, dx / widthPx, dy / heightPx)
                            },
                        )
                    } else {
                        ControlView(item.control, options.style, pad, update, interactive = mode == PadMode.PLAY, modifier = itemModifier)
                    }
                } }

                // The resize handle on the corner of the selected control: drag it to make the control bigger or smaller
                if (mode == PadMode.EDIT) {
                    layout.items.firstOrNull { it.id == selected }?.let { sel ->
                        val wf = if (sel.control.wide) WIDE_W else 1f
                        val hf = if (sel.control.wide) WIDE_H else 1f
                        val handle = with(density) { HANDLE_SIZE.toPx() }
                        val cornerX = sel.x * widthPx + sel.size * unit * wf / 2
                        val cornerY = sel.y * heightPx + sel.size * unit * hf / 2
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (cornerX - handle / 2).coerceIn(0f, widthPx - handle).roundToInt(),
                                        (cornerY - handle / 2).coerceIn(0f, heightPx - handle).roundToInt(),
                                    )
                                }
                                .size(HANDLE_SIZE)
                                .clip(CircleShape)
                                .background(ACCENT)
                                .semantics { contentDescription = "Resize" }
                                .pointerInput(sel.id) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        // The control grows around its centre, so its corner moves twice as fast as its size.
                                        draft = (draft ?: layout).resize(sel.id, 2f * drag.x / (unit * wf))
                                    }
                                },
                        ) { Text("↔", color = Color.Black, fontWeight = FontWeight.Bold) }
                    }
                }

                // Top bar
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (barOpen || mode != PadMode.PLAY) {
                            when (mode) {
                                PadMode.PLAY -> {
                                    BarButton("Exit", onClick = onClose)
                                    BarButton("Layouts · ${layout.name.take(14)}") { idle(); mode = PadMode.LAYOUTS }
                                    BarButton("Options") { idle(); mode = PadMode.OPTIONS }
                                    if (options.sensor != SensorMode.OFF) BarButton("Recenter") { recenter++ }
                                }
                                PadMode.LAYOUTS, PadMode.OPTIONS -> BarButton("Back") { mode = PadMode.PLAY }
                                PadMode.EDIT -> {
                                    BarButton("Done", color = ACCENT) { finishEditing() }
                                    BarButton("+ Add") { picking = true }
                                    val id = selected
                                    if (id != null) {
                                        BarButton("Delete", color = DANGER) {
                                            draft = (draft ?: layout).remove(id)
                                            selected = null
                                        }
                                    }
                                }
                            }
                        }
                        if (mode == PadMode.PLAY) BarButton(if (barOpen) "▲" else "▼") { barOpen = !barOpen }
                    }
                }
                if (sensorMissing && mode == PadMode.PLAY) {
                    Text(
                        "This phone has no rotation sensor.",
                        color = DANGER,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (mode == PadMode.EDIT && layout.items.isEmpty()) {
                    Text(
                        "Tap + Add to put a control here. Drag it to move it, drag the blue ↔ corner to resize it.",
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                if (mode == PadMode.OPTIONS) {
                    OptionsPanel(
                        options = options,
                        sensorMissing = sensorMissing,
                        maxHeight = maxHeight - 24.dp,
                        onChange = { change -> sensorMissing = false; GamepadLayoutStore.updateOptions(change) },
                        onRecenter = { recenter++ },
                        onDone = { mode = PadMode.PLAY },
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                if (mode == PadMode.LAYOUTS) {
                    LayoutsPanel(
                        active = book.active,
                        layouts = book.all(),
                        builtIn = GamepadLayout.DEFAULT_NAME,
                        onUse = { name -> GamepadLayoutStore.update { it.use(name) }; mode = PadMode.PLAY },
                        onEdit = { startEditing(it) },
                        onCopy = { source ->
                            GamepadLayoutStore.update { it.create("${source.name} copy", source) }
                        },
                        onDelete = { name -> GamepadLayoutStore.update { it.delete(name) } },
                        onCreate = { name ->
                            GamepadLayoutStore.update { it.create(name) }
                            if (GamepadLayoutStore.book.value.current().name != GamepadLayout.DEFAULT_NAME) {
                                startEditing(GamepadLayoutStore.book.value.current())
                            }
                        },
                        modifier = Modifier.align(Alignment.Center).imePadding(),
                    )
                }
            }
        }

        if (picking) {
            AddControlDialog(
                style = options.style,
                onCancel = { picking = false },
                onPick = { control ->
                    val next = (draft ?: layout)
                    if (next.items.size < GamepadLayout.MAX_ITEMS) {
                        val added = next.add(control)
                        draft = added
                        selected = added.items.last().id
                    }
                    picking = false
                },
            )
        }
    }
}

private const val HEARTBEAT_MS = 80L
private const val PROFILE_EVERY_MS = 3000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
