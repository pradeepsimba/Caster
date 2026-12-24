package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.delay
import mano.algo.caster.remote.GamepadMath
import mano.algo.caster.remote.GamepadState
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.TiltPointer
import kotlin.math.roundToInt

/**
 * A game controller on the whole screen (landscape): D-pad, left and right stick, four face buttons, L1/L2/R1/R2,
 * Select and Start, and an optional steering mode that turns the phone into a wheel.
 *
 * The PC app turns it into keyboard keys and mouse movement (no driver needed); which key each button presses is
 * written in the PC app's README. Several fingers work at the same time, as every control follows its own finger.
 * The state is sent as a whole about 12 times a second while something is held, and straight away on every change.
 */
@Composable
internal fun PcGamepadScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var pad by remember { mutableStateOf(GamepadState()) }
    var steering by remember { mutableStateOf(false) }
    var invert by remember { mutableStateOf(false) }
    var wheel by remember { mutableIntStateOf(0) }
    var sensorMissing by remember { mutableStateOf(false) }

    // Each control changes only its own part of the state, from the latest state (two fingers can land in one frame).
    val update: ((GamepadState) -> GamepadState) -> Unit = { change -> pad = change(pad) }

    // Steering overrides the left stick's sideways axis while the stick is not used sideways.
    val shown = if (steering && pad.lx == 0) pad.copy(lx = if (invert) -wheel else wheel) else pad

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
    // A finger that went up while the app was not looking must not leave a button down.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        pad = GamepadState()
        wheel = 0
        repeat(3) { PcRemoteController.sendGamepad(GamepadState()) }
    }

    SteeringEffect(enabled = steering, onWheel = { wheel = it }, onUnavailable = {
        steering = false
        sensorMissing = true
    })

    // Send on every change, and repeat while something is held so the PC knows the phone is still there.
    val latest by androidx.compose.runtime.rememberUpdatedState(shown)
    LaunchedEffect(shown) { PcRemoteController.sendGamepad(shown) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(HEARTBEAT_MS)
            if (!latest.isIdle()) PcRemoteController.sendGamepad(latest)
        }
    }

    Dialog(
        onDismissRequest = onClose,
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
            Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                // Top bar: leave, steering
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = onClose) { Text("Exit", color = Color.White) }
                        TextButton(onClick = { steering = !steering; sensorMissing = false; wheel = 0 }) {
                            Text(if (steering) "Steering: ON" else "Steering", color = if (steering) ACCENT else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (steering) {
                            TextButton(onClick = { invert = !invert }) {
                                Text(if (invert) "Flipped" else "Flip", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (sensorMissing) {
                    Text(
                        "This phone has no rotation sensor.",
                        color = Color(0xFFFFB4AB),
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }

                // Left side: shoulder buttons, D-pad, left stick
                Row(Modifier.align(Alignment.TopStart).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PadButton("L2", GamepadState.L2, pad, update, wide = true)
                    PadButton("L1", GamepadState.L1, pad, update, wide = true)
                }
                Column(
                    Modifier.align(Alignment.CenterStart).padding(start = 14.dp, bottom = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PadButton("▲", GamepadState.UP, pad, update, description = "Up")
                    Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                        PadButton("◀", GamepadState.LEFT, pad, update, description = "Left")
                        PadButton("▶", GamepadState.RIGHT, pad, update, description = "Right")
                    }
                    PadButton("▼", GamepadState.DOWN, pad, update, description = "Down")
                }
                PadStick(
                    description = "Left stick",
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 130.dp),
                    onChange = { x, y -> update { it.copy(lx = x, ly = y) } },
                )

                // Right side: shoulder buttons, face buttons, right stick (the mouse on the PC)
                Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PadButton("R1", GamepadState.R1, pad, update, wide = true)
                    PadButton("R2", GamepadState.R2, pad, update, wide = true)
                }
                Column(
                    Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, bottom = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PadButton("△", GamepadState.TRIANGLE, pad, update, description = "Triangle")
                    Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                        PadButton("□", GamepadState.SQUARE, pad, update, description = "Square")
                        PadButton("○", GamepadState.CIRCLE, pad, update, description = "Circle")
                    }
                    PadButton("✕", GamepadState.CROSS, pad, update, description = "Cross")
                }
                PadStick(
                    description = "Right stick (mouse)",
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 130.dp),
                    onChange = { x, y -> update { it.copy(rx = x, ry = y) } },
                )

                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PadButton("Select", GamepadState.SELECT, pad, update, wide = true)
                    PadButton("Start", GamepadState.START, pad, update, wide = true)
                }
            }
        }
    }
}

private const val HEARTBEAT_MS = 80L
private val ACCENT = Color(0xFF7AD0FF)
private val BUTTON_UP = Color.White.copy(alpha = 0.10f)
private val BUTTON_DOWN = Color(0xFF3B82F6)

/** One button: down while a finger is on it. Compose gives every finger to the control it landed on, so any number work at once. */
@Composable
private fun PadButton(
    label: String,
    bit: Int,
    current: GamepadState,
    update: ((GamepadState) -> GamepadState) -> Unit,
    wide: Boolean = false,
    description: String = label,
) {
    val down = current.buttons and bit != 0
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = if (wide) 76.dp else 52.dp, height = if (wide) 40.dp else 52.dp)
            .clip(if (wide) RoundedCornerShape(14.dp) else CircleShape)
            .background(if (down) BUTTON_DOWN else BUTTON_UP)
            .semantics { contentDescription = description }
            .pointerInput(bit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    update { it.withButton(bit, true) }
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        update { it.withButton(bit, false) }
                    }
                }
            },
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (wide) 13.sp else 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An analog stick: drag the knob, let go and it springs back to the middle. */
@Composable
private fun PadStick(description: String, modifier: Modifier = Modifier, onChange: (Int, Int) -> Unit) {
    val sizeDp = 128.dp
    var knob by remember { mutableStateOf(Offset.Zero) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.width / 2f * 0.62f
                    fun follow(at: Offset) {
                        val d = at - centre
                        val (x, y) = GamepadMath.stick(d.x, d.y, radius)
                        knob = if (x == 0 && y == 0) Offset.Zero else {
                            val len = kotlin.math.hypot(d.x, d.y)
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
            },
    ) {
        Box(
            Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(52.dp)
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
