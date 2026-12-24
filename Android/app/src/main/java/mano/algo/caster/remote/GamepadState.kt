package mano.algo.caster.remote

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The phone's game controller as one small value: which buttons are down and where the four stick axes are.
 *
 * It is always sent as a whole (never as "pressed"/"released" events), so a lost packet costs nothing and a key can
 * not stay stuck on the PC: the PC compares each state with the keys it holds, and lets go of everything when the
 * states stop coming. The button bits and the packet layout are the same numbers the PC app uses (`Gamepad.java`).
 */
data class GamepadState(
    val buttons: Int = 0,
    val lx: Int = 0,
    val ly: Int = 0,
    val rx: Int = 0,
    val ry: Int = 0,
) {
    fun isIdle(): Boolean = buttons == 0 && lx == 0 && ly == 0 && rx == 0 && ry == 0

    fun withButton(bit: Int, down: Boolean): GamepadState = copy(buttons = if (down) buttons or bit else buttons and bit.inv())

    companion object {
        const val UP = 1
        const val DOWN = 1 shl 1
        const val LEFT = 1 shl 2
        const val RIGHT = 1 shl 3
        const val TRIANGLE = 1 shl 4
        const val CROSS = 1 shl 5
        const val SQUARE = 1 shl 6
        const val CIRCLE = 1 shl 7
        const val L1 = 1 shl 8
        const val L2 = 1 shl 9
        const val R1 = 1 shl 10
        const val R2 = 1 shl 11
        const val SELECT = 1 shl 12
        const val START = 1 shl 13
        const val L3 = 1 shl 14
        const val R3 = 1 shl 15
        const val ALL_BUTTONS = (1 shl 16) - 1

        /** Axis values go from -[AXIS_MAX] to [AXIS_MAX]. */
        const val AXIS_MAX = 127
    }
}

/** How a [GamepadState] is written for the PC. */
object GamepadPacket {
    private const val MAGIC: Byte = 0xC5.toByte()
    private const val MSG_GAMEPAD: Byte = 6

    /**
     * UDP body (before the signature): `C5 version 06`, sequence (u16), buttons (u16), then lx ly rx ry as signed
     * bytes, little-endian. [version] is the same byte the other UDP messages use.
     */
    fun udpBody(version: Byte, seq: Int, s: GamepadState): ByteArray =
        ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
            .put(MAGIC).put(version).put(MSG_GAMEPAD)
            .putShort(seq.toShort())
            .putShort((s.buttons and GamepadState.ALL_BUTTONS).toShort())
            .put(axis(s.lx)).put(axis(s.ly)).put(axis(s.rx)).put(axis(s.ry))
            .array()

    /** The same state for the normal command channel (used when the PC's firewall eats UDP). */
    fun httpCommand(seq: Int, s: GamepadState): String =
        "gp:${seq and 0xFFFF},${s.buttons and GamepadState.ALL_BUTTONS},${axis(s.lx)},${axis(s.ly)},${axis(s.rx)},${axis(s.ry)}"

    private fun axis(v: Int): Byte = v.coerceIn(-GamepadState.AXIS_MAX, GamepadState.AXIS_MAX).toByte()
}

/** Touch and sensor maths of the game controller screen (no Android classes, so it is unit-tested). */
object GamepadMath {
    /**
     * A stick dragged by ([dx], [dy]) pixels from its centre, with a knob that can travel [radius] pixels. Returns
     * the axes in -127..127 (y is positive downwards, like the screen) after a small dead zone, with the pair
     * limited to the circle so diagonals do not exceed full deflection.
     */
    fun stick(dx: Float, dy: Float, radius: Float, deadZone: Float = 0.12f): Pair<Int, Int> {
        if (radius <= 0f) return 0 to 0
        val len = hypot(dx, dy)
        if (len / radius < deadZone) return 0 to 0
        val k = if (len > radius) radius / len else 1f
        val m = GamepadState.AXIS_MAX
        return Math.round(dx * k / radius * m) to Math.round(dy * k / radius * m)
    }

    /** Tilting the phone sideways by [rollDegrees] steers: nothing inside [deadDegrees], full at [fullDegrees]. */
    fun tilt(rollDegrees: Float, deadDegrees: Float = 4f, fullDegrees: Float = 28f): Int {
        val a = abs(rollDegrees)
        if (a < deadDegrees) return 0
        val f = ((a - deadDegrees) / (fullDegrees - deadDegrees)).coerceIn(0f, 1f)
        val v = Math.round(f * GamepadState.AXIS_MAX)
        return if (rollDegrees < 0) -v else v
    }
}
