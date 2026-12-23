package mano.algo.caster.remote

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Turns the phone's orientation into mouse movement ("tilt control").
 *
 * The first reading after [recenter] is the neutral pose, whatever way the phone is held. Rotating the phone
 * from there moves the pointer: right edge away from you (flat: right edge down) = right, top edge away from you
 * = up. Small movements inside a dead zone are ignored so a steady hand does not drift. Fractions of a pixel
 * are carried over to the next reading.
 *
 * Orientation is a quaternion `[w, x, y, z]` (what `SensorManager.getQuaternionFromVector` gives for the game
 * rotation vector sensor).
 */
class TiltPointer(var sensitivity: Float = 1f) {
    private var neutral: FloatArray? = null
    private var carryX = 0f
    private var carryY = 0f

    fun recenter() {
        neutral = null
        carryX = 0f
        carryY = 0f
    }

    /** Pointer movement in pixels for this reading (dx, dy), both 0 inside the dead zone. */
    fun step(q: FloatArray): Pair<Int, Int> {
        val n = neutral
        if (n == null) {
            neutral = q.copyOf()
            return 0 to 0
        }
        val rot = relativeRotationDegrees(n, q)
        carryX += axis(rot[1])
        carryY += axis(rot[0])
        val dx = carryX.toInt()
        val dy = carryY.toInt()
        carryX -= dx
        carryY -= dy
        return dx to dy
    }

    private fun axis(deg: Float): Float {
        val beyond = abs(deg) - DEAD_ZONE_DEG
        if (beyond <= 0f) return 0f
        val px = (beyond * GAIN_PX_PER_DEG * sensitivity).coerceAtMost(MAX_STEP_PX)
        return if (deg < 0f) -px else px
    }

    companion object {
        const val DEAD_ZONE_DEG = 3f
        const val GAIN_PX_PER_DEG = 1.4f
        const val MAX_STEP_PX = 40f

        /**
         * The rotation from the [neutral] pose to [current] as a rotation vector in degrees about the neutral
         * pose's device axes: `[about x, about y, about z]`.
         */
        fun relativeRotationDegrees(neutral: FloatArray, current: FloatArray): FloatArray {
            // rel = conj(neutral) * current
            val (w0, x0, y0, z0) = neutral.let { listOf(it[0], -it[1], -it[2], -it[3]) }
            val (w1, x1, y1, z1) = current.toList()
            var w = w0 * w1 - x0 * x1 - y0 * y1 - z0 * z1
            var x = w0 * x1 + x0 * w1 + y0 * z1 - z0 * y1
            var y = w0 * y1 - x0 * z1 + y0 * w1 + z0 * x1
            var z = w0 * z1 + x0 * y1 - y0 * x1 + z0 * w1
            if (w < 0f) { // the same rotation the short way round
                w = -w; x = -x; y = -y; z = -z
            }
            val s = sqrt(x * x + y * y + z * z)
            if (s < 1e-6f) return floatArrayOf(0f, 0f, 0f)
            val angleDeg = Math.toDegrees((2.0 * atan2(s.toDouble(), w.toDouble()))).toFloat()
            return floatArrayOf(x / s * angleDeg, y / s * angleDeg, z / s * angleDeg)
        }
    }
}
