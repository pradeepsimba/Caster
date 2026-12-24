package mano.algo.caster.remote

import org.json.JSONObject

/** What the phone's motion sensor does in the game controller. */
enum class SensorMode(val id: String, val title: String, val hint: String) {
    OFF("off", "Off", "The sensor is not used."),
    STEERING("steering", "Steering wheel", "Turn the phone like a wheel: left stick, left and right."),
    TILT_STICK("tilt_stick", "Tilt → left stick", "Tilt forward/back/left/right to move the left stick."),
    TILT_MOUSE("tilt_mouse", "Tilt → mouse look", "Tilt to move the right stick, which moves the mouse on the PC."),
    ;

    companion object {
        fun fromId(id: String?): SensorMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/** How far the phone must be tilted for a full push (smaller = touchier). */
enum class Sensitivity(val id: String, val title: String, val fullDegrees: Float) {
    LOW("low", "Low", 40f),
    MEDIUM("medium", "Medium", 28f),
    HIGH("high", "High", 18f),
    ;

    companion object {
        fun fromId(id: String?): Sensitivity = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/** The controller choices that are kept between uses: button names and the sensor settings. */
data class GamepadOptions(
    val style: GamepadStyle = GamepadStyle.GENERIC,
    val sensor: SensorMode = SensorMode.OFF,
    val sensitivity: Sensitivity = Sensitivity.MEDIUM,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
) {
    fun toJson(): String = JSONObject()
        .put("style", style.id).put("sensor", sensor.id).put("sens", sensitivity.id)
        .put("flipX", flipX).put("flipY", flipY).toString()

    companion object {
        /** Reads what [toJson] wrote; anything unreadable gives the defaults. */
        fun fromJson(text: String?): GamepadOptions {
            if (text.isNullOrBlank()) return GamepadOptions()
            return runCatching {
                val o = JSONObject(text)
                GamepadOptions(
                    GamepadStyle.fromId(o.optString("style")),
                    SensorMode.fromId(o.optString("sensor")),
                    Sensitivity.fromId(o.optString("sens")),
                    o.optBoolean("flipX"),
                    o.optBoolean("flipY"),
                )
            }.getOrDefault(GamepadOptions())
        }
    }
}

/**
 * Turns the phone's rotation (degrees about the device axes, from the pose when it was centred; see
 * `TiltPointer.relativeRotationDegrees`) into stick axes. No Android classes, so it is unit-tested; the Android side
 * only reads the sensor and the display rotation.
 */
object GamepadSensors {
    private const val DEAD_DEGREES = 4f
    private const val STEP = 8

    /**
     * Rotation about the axes of the screen as the player holds it: `first` is about the screen's right-hand side
     * (forward/back tilt), `second` about its upper side (left/right roll). [displayRotation] is 0, 1, 2, 3 for
     * `Surface.ROTATION_0..270`.
     */
    fun toScreen(rot: FloatArray, displayRotation: Int): Pair<Float, Float> = when (displayRotation) {
        1 -> rot[1] to -rot[0]
        2 -> -rot[0] to -rot[1]
        3 -> -rot[1] to rot[0]
        else -> rot[0] to rot[1]
    }

    /**
     * The two axes the sensor gives in [mode] (x to the right, y downwards like a stick): pushing the top of the phone
     * away is "up", dipping its right edge is "right". [SensorMode.OFF] gives 0, 0.
     */
    fun axes(mode: SensorMode, rot: FloatArray, displayRotation: Int, options: GamepadOptions): Pair<Int, Int> {
        val full = options.sensitivity.fullDegrees
        val x: Int
        val y: Int
        when (mode) {
            SensorMode.OFF -> return 0 to 0
            SensorMode.STEERING -> {
                // clockwise, seen from the front, is a turn to the right: that is a negative turn about the axis out of the screen
                x = GamepadMath.tilt(-rot[2], DEAD_DEGREES, full)
                y = 0
            }
            SensorMode.TILT_STICK, SensorMode.TILT_MOUSE -> {
                val (pitch, roll) = toScreen(rot, displayRotation)
                x = GamepadMath.tilt(roll, DEAD_DEGREES, full)
                y = GamepadMath.tilt(pitch, DEAD_DEGREES, full)
            }
        }
        return step(if (options.flipX) -x else x) to step(if (options.flipY) -y else y)
    }

    /** Axis values in steps of [STEP], so a hand that shakes a little does not make the phone send a packet for every wobble. */
    private fun step(v: Int): Int = (Math.round(v / STEP.toFloat()) * STEP).coerceIn(-GamepadState.AXIS_MAX, GamepadState.AXIS_MAX)

    /**
     * Puts the sensor's axes on top of the touch state: a stick the player is touching keeps the finger's value; the
     * sensor fills in only the axes that are at rest.
     */
    fun merge(touch: GamepadState, mode: SensorMode, x: Int, y: Int): GamepadState = when (mode) {
        SensorMode.OFF -> touch
        SensorMode.STEERING -> if (touch.lx == 0) touch.copy(lx = x) else touch
        SensorMode.TILT_STICK -> if (touch.lx == 0 && touch.ly == 0) touch.copy(lx = x, ly = y) else touch
        SensorMode.TILT_MOUSE -> if (touch.rx == 0 && touch.ry == 0) touch.copy(rx = x, ry = y) else touch
    }
}
