package mano.algo.caster.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mano.algo.caster.remote.GamepadControl
import mano.algo.caster.remote.GamepadMath
import mano.algo.caster.remote.GamepadState
import mano.algo.caster.remote.GamepadStyle
import mano.algo.caster.remote.LayoutItem
import kotlin.math.hypot
import kotlin.math.roundToInt

// The pieces the controller screen is made of (buttons, sticks, the editor frame) and the numbers they share.

internal val HANDLE_SIZE = 40.dp
internal const val WIDE_W = 1.45f
internal const val WIDE_H = 0.77f
internal val ACCENT = Color(0xFF7AD0FF)
internal val DANGER = Color(0xFFFFB4AB)
internal val PANEL = Color(0xFF1B2029)
private val BUTTON_UP = Color.White.copy(alpha = 0.10f)
private val BUTTON_DOWN = Color(0xFF3B82F6)

/** One control of the layout, as it is played: a button or a stick. */
@Composable
internal fun ControlView(
    control: GamepadControl,
    style: GamepadStyle,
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
        PadButton(control, style, current.buttons and control.bit != 0, interactive, modifier) { down -> update { it.withButton(control.bit, down) } }
    }
}

/** A control in the editor: it looks the same, does nothing when touched, and follows a finger that drags it. */
@Composable
internal fun EditableControl(
    item: LayoutItem,
    style: GamepadStyle,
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
        ControlView(item.control, style, GamepadState(), { }, interactive = false, modifier = Modifier.fillMaxSize())
    }
}

/** One button: down while a finger is on it. Compose gives every finger to the control it landed on, so any number work at once. */
@Composable
private fun PadButton(control: GamepadControl, style: GamepadStyle, down: Boolean, interactive: Boolean, modifier: Modifier, onDown: (Boolean) -> Unit) {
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
    val label = style.label(control)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(if (down) BUTTON_DOWN else BUTTON_UP)
            .semantics { contentDescription = style.title(control) }
            .then(touch),
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (control.wide || label.length > 1) 13.sp else 18.sp)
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
