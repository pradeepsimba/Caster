package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class TiltPointerTest {
    private val identity = floatArrayOf(1f, 0f, 0f, 0f)

    /** Quaternion for a rotation of [deg] degrees about the unit axis ([ax], [ay], [az]). */
    private fun rot(deg: Double, ax: Double, ay: Double, az: Double): FloatArray {
        val h = Math.toRadians(deg) / 2
        return floatArrayOf(cos(h).toFloat(), (ax * sin(h)).toFloat(), (ay * sin(h)).toFloat(), (az * sin(h)).toFloat())
    }

    @Test
    fun firstReadingIsTheNeutralPose() {
        val p = TiltPointer()
        assertEquals(0 to 0, p.step(rot(30.0, 0.0, 1.0, 0.0)))
        // the same pose again: no movement
        assertEquals(0 to 0, p.step(rot(30.0, 0.0, 1.0, 0.0)))
    }

    @Test
    fun smallTiltStaysInTheDeadZone() {
        val p = TiltPointer()
        p.step(identity)
        assertEquals(0 to 0, p.step(rot(2.0, 0.0, 1.0, 0.0)))
        assertEquals(0 to 0, p.step(rot(-2.0, 1.0, 0.0, 0.0)))
    }

    @Test
    fun rotatingAboutYMovesRightAndAboutNegativeYMovesLeft() {
        val p = TiltPointer()
        p.step(identity)
        val (dx, dy) = p.step(rot(10.0, 0.0, 1.0, 0.0))
        assertTrue("dx=$dx", dx > 0)
        assertEquals(0, dy)
        val q = TiltPointer()
        q.step(identity)
        assertTrue(q.step(rot(-10.0, 0.0, 1.0, 0.0)).first < 0)
    }

    @Test
    fun topEdgeAwayMovesUp() {
        val p = TiltPointer()
        p.step(identity)
        val (dx, dy) = p.step(rot(-10.0, 1.0, 0.0, 0.0))
        assertEquals(0, dx)
        assertTrue("dy=$dy", dy < 0)
    }

    @Test
    fun movementIsMeasuredFromTheNeutralPoseNotFromTheWorld() {
        val p = TiltPointer()
        val held = rot(40.0, 0.0, 0.0, 1.0) // phone already held at an angle
        p.step(held)
        assertEquals(0 to 0, p.step(held))
    }

    @Test
    fun higherSensitivityMovesFarther() {
        val slow = TiltPointer(0.5f)
        val fast = TiltPointer(2f)
        slow.step(identity); fast.step(identity)
        val q = rot(8.0, 0.0, 1.0, 0.0)
        assertTrue(fast.step(q).first > slow.step(q).first)
    }

    @Test
    fun stepSizeIsCapped() {
        val p = TiltPointer(3f)
        p.step(identity)
        assertTrue(p.step(rot(80.0, 0.0, 1.0, 0.0)).first <= TiltPointer.MAX_STEP_PX.toInt())
    }

    @Test
    fun fractionsOfAPixelAreCarriedOver() {
        val p = TiltPointer(0.2f)
        p.step(identity)
        val q = rot(5.0, 0.0, 1.0, 0.0) // (5-3)*1.4*0.2 = 0.56 px per reading
        var total = 0
        repeat(10) { total += p.step(q).first }
        assertEquals(5, total) // 5.6 px in ten readings, whole pixels only
    }

    @Test
    fun recenterTakesTheNextReadingAsNeutral() {
        val p = TiltPointer()
        p.step(identity)
        assertTrue(p.step(rot(10.0, 0.0, 1.0, 0.0)).first > 0)
        p.recenter()
        assertEquals(0 to 0, p.step(rot(10.0, 0.0, 1.0, 0.0)))
    }
}
