package mano.algo.caster.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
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
import mano.algo.caster.remote.GamepadControl
import mano.algo.caster.remote.GamepadLayout
import mano.algo.caster.remote.GamepadLayoutStore
import mano.algo.caster.remote.GamepadMath
import mano.algo.caster.remote.GamepadState
import mano.algo.caster.remote.LayoutItem
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.TiltPointer
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PadMode { PLAY, LAYOUTS, EDIT }

/**
 * A game controller on the whole screen (landscape). The controls come from a layout: the built-in one has a D-pad,
 * two sticks, four face buttons, L1/L2/R1/R2, Select and Start, and the owner can make a layout for each game
 * (add, move, resize and remove controls) and switch between them. An optional steering mode turns the phone into a wheel.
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

    var mode by remember { mutableStateOf(PadMode.PLAY) }
    var draft by remember { mutableStateOf<GamepadLayout?>(null) } // the layout being edited
    var selected by remember { mutableStateOf<Long?>(null) }
    var picking by remember { mutableStateOf(false) }
    val layout = if (mode == PadMode.EDIT) draft ?: book.current() else book.current()

    var pad by remember { mutableStateOf(GamepadState()) }
    var steering by remember { mutableStateOf(false) }
    var invert by remember { mutableStateOf(false) }
    var wheel by remember { mutableIntStateOf(0) }
    var sensorMissing by remember { mutableStateOf(false) }
    var barOpen by remember { mutableStateOf(true) }

    // Each control changes only its own part of the state, from the latest state (two fingers can land in one frame).
    val update: ((GamepadState) -> GamepadState) -> Unit = { change -> pad = change(pad) }

    // Steering overrides the left stick's sideways axis while the stick is not used sideways.
    val shown = if (steering && mode == PadMode.PLAY && pad.lx == 0) pad.copy(lx = if (invert) -wheel else wheel) else pad

    fun idle() {
        pad = GamepadState()
        wheel = 0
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

    SteeringEffect(enabled = steering, onWheel = { wheel = it }, onUnavailable = {
        steering = false
        sensorMissing = true
    })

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
                PadMode.LAYOUTS -> mode = PadMode.PLAY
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
                            selected = selected == item.id,
                            modifier = itemModifier,
                            onSelect = { selected = item.id },
                            onDrag = { dx, dy ->
                                selected = item.id
                                draft = (draft ?: layout).move(item.id, dx / widthPx, dy / heightPx)
                            },
                        )
                    } else {
                        ControlView(item.control, pad, update, interactive = mode == PadMode.PLAY, modifier = itemModifier)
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
                                    BarButton(if (steering) "Steering: ON" else "Steering", color = if (steering) ACCENT else Color.White) {
                                        steering = !steering
                                        sensorMissing = false
                                        wheel = 0
                                    }
                                    if (steering) BarButton(if (invert) "Flipped" else "Flip") { invert = !invert }
                                }
                                PadMode.LAYOUTS -> BarButton("Back") { mode = PadMode.PLAY }
                                PadMode.EDIT -> {
                                    BarButton("Done", color = ACCENT) { finishEditing() }
                                    BarButton("+ Add") { picking = true }
                                    val id = selected
                                    if (id != null) {
                                        BarButton("Delete", color = Color(0xFFFFB4AB)) {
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
                        color = Color(0xFFFFB4AB),
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
                    )
                }
                if (mode == PadMode.EDIT && layout.items.isEmpty()) {
                    Text(
                        "Tap + Add to put a control here. Drag it to move it, drag the blue ↔ corner to resize it.",
                        color = Color.White.copy(alpha = 0.7f),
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
            AlertDialog(
                onDismissRequest = { picking = false },
                title = { Text("Add a control") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(GamepadControl.entries.toList()) { control ->
                            Text(
                                control.title,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val next = (draft ?: layout)
                                    if (next.items.size < GamepadLayout.MAX_ITEMS) {
                                        val added = next.add(control)
                                        draft = added
                                        selected = added.items.last().id
                                    }
                                    picking = false
                                }.padding(vertical = 12.dp, horizontal = 4.dp),
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            )
        }
    }
}

private const val HEARTBEAT_MS = 80L
private const val PROFILE_EVERY_MS = 3000L
private val HANDLE_SIZE = 40.dp
private const val WIDE_W = 1.45f
private const val WIDE_H = 0.77f
private val ACCENT = Color(0xFF7AD0FF)
private val BUTTON_UP = Color.White.copy(alpha = 0.10f)
private val BUTTON_DOWN = Color(0xFF3B82F6)

@Composable
private fun BarButton(label: String, color: Color = Color.White, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = color, fontSize = 13.sp) }
}

/** One control of the layout, as it is played: a button or a stick. */
@Composable
private fun ControlView(
    control: GamepadControl,
    current: GamepadState,
    update: ((GamepadState) -> GamepadState) -> Unit,
    interactive: Boolean,
    modifier: Modifier,
) {
    if (control.stick) {
        PadStick(control.title, interactive, modifier) { x, y ->
            update { if (control.right) it.copy(rx = x, ry = y) else it.copy(lx = x, ly = y) }
        }
    } else {
        PadButton(control, current.buttons and control.bit != 0, interactive, modifier) { down -> update { it.withButton(control.bit, down) } }
    }
}

/** A control in the editor: it looks the same, does nothing when touched, and follows a finger that drags it. */
@Composable
private fun EditableControl(
    item: LayoutItem,
    selected: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit,
) {
    Box(
        modifier = modifier
            .border(if (selected) 2.dp else 1.dp, if (selected) ACCENT else Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .pointerInput(item.id) { detectTapGestures { onSelect() } }
            .pointerInput(item.id) {
                detectDragGestures(onDragStart = { onSelect() }) { change, drag ->
                    change.consume()
                    onDrag(drag.x, drag.y)
                }
            },
    ) {
        ControlView(item.control, GamepadState(), { }, interactive = false, modifier = Modifier.fillMaxSize())
    }
}

/** The list of layouts: pick one, edit, copy, delete, or make a new one for a game. */
@Composable
private fun LayoutsPanel(
    active: String,
    layouts: List<GamepadLayout>,
    builtIn: String,
    onUse: (String) -> Unit,
    onEdit: (GamepadLayout) -> Unit,
    onCopy: (GamepadLayout) -> Unit,
    onDelete: (String) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var newName by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1B2029),
        modifier = modifier.widthIn(max = 460.dp).fillMaxWidth(0.8f),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Game layouts", color = Color.White, fontWeight = FontWeight.SemiBold)
            LazyColumn(Modifier.heightIn(max = 150.dp)) {
                items(layouts, key = { it.name }) { l ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onUse(l.name) }, modifier = Modifier.weight(1f)) {
                            Text(
                                (if (l.name == active) "★ " else "☆ ") + l.name,
                                color = if (l.name == active) ACCENT else Color.White,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        TextButton(onClick = { onEdit(l) }) { Text(if (l.name == builtIn) "Customize" else "Edit", fontSize = 12.sp) }
                        TextButton(onClick = { onCopy(l) }) { Text("Copy", fontSize = 12.sp) }
                        if (l.name != builtIn) {
                            TextButton(onClick = {
                                if (confirm == l.name) {
                                    confirm = null
                                    onDelete(l.name)
                                } else {
                                    confirm = l.name
                                }
                            }) { Text(if (confirm == l.name) "Sure?" else "Delete", color = Color(0xFFFFB4AB), fontSize = 12.sp) }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(GamepadLayout.MAX_NAME) },
                    singleLine = true,
                    label = { Text("New layout (the game's name)") },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    enabled = GamepadLayout.cleanName(newName) != null,
                    onClick = {
                        onCreate(newName)
                        newName = ""
                    },
                ) { Text("Create") }
            }
        }
    }
}

/** One button: down while a finger is on it. Compose gives every finger to the control it landed on, so any number work at once. */
@Composable
private fun PadButton(control: GamepadControl, down: Boolean, interactive: Boolean, modifier: Modifier, onDown: (Boolean) -> Unit) {
    val shape = if (control.wide) RoundedCornerShape(14.dp) else CircleShape
    val touch = if (interactive) {
        Modifier.pointerInput(control) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onDown(true)
                try {
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                } finally {
                    onDown(false)
                }
            }
        }
    } else {
        Modifier
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(if (down) BUTTON_DOWN else BUTTON_UP)
            .semantics { contentDescription = control.title }
            .then(touch),
    ) {
        Text(control.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (control.wide) 13.sp else 18.sp)
    }
}

/** An analog stick: drag the knob, let go and it springs back to the middle. */
@Composable
private fun PadStick(description: String, interactive: Boolean, modifier: Modifier = Modifier, onChange: (Int, Int) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val touch = if (interactive) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val centre = Offset(size.width / 2f, size.height / 2f)
                val radius = size.width / 2f * 0.62f
                fun follow(at: Offset) {
                    val d = at - centre
                    val (x, y) = GamepadMath.stick(d.x, d.y, radius)
                    knob = if (x == 0 && y == 0) {
                        Offset.Zero
                    } else {
                        val len = hypot(d.x, d.y)
                        val k = if (len > radius) radius / len else 1f
                        Offset(d.x * k, d.y * k)
                    }
                    onChange(x, y)
                }
                follow(down.position)
                try {
                    do {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull { it.pressed }?.let { follow(it.position) }
                    } while (event.changes.any { it.pressed })
                } finally {
                    knob = Offset.Zero
                    onChange(0, 0)
                }
            }
        }
    } else {
        Modifier
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .semantics { contentDescription = description }
            .then(touch),
    ) {
        Box(
            Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .fillMaxSize(0.42f)
                .clip(CircleShape)
                .background(if (knob == Offset.Zero) Color.White.copy(alpha = 0.22f) else BUTTON_DOWN),
        )
    }
}

/**
 * Steering by turning the phone like a wheel (about the axis that comes out of the screen). The pose when it is
 * switched on is "straight"; [onWheel] gets -127..127.
 */
@Composable
private fun SteeringEffect(enabled: Boolean, onWheel: (Int) -> Unit, onUnavailable: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (manager == null || sensor == null) {
            onUnavailable()
            return@DisposableEffect onDispose { }
        }
        var neutral: FloatArray? = null
        val q = FloatArray(4)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getQuaternionFromVector(q, event.values)
                val n = neutral ?: q.copyOf().also { neutral = it }
                val rot = TiltPointer.relativeRotationDegrees(n, q)
                // Turning the phone anticlockwise (seen from the front) is a turn to the left.
                onWheel(GamepadMath.tilt(-rot[2]))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            onWheel(0)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
