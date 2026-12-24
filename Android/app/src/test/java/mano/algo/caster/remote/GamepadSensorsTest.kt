package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadSensorsTest {
    private val medium = GamepadOptions(sensor = SensorMode.TILT_STICK)

    @Test
    fun forwardTiltIsUpAndRightDipIsRightWhenTheScreenIsUpright() {
        // top of the phone pushed away: negative turn about the device's x axis
        val (x, y) = GamepadSensors.axes(SensorMode.TILT_STICK, floatArrayOf(-30f, 0f, 0f), 0, medium)
        assertEquals(0, x)
        assertTrue("up is negative", y < -100)
        // right edge down: positive turn about the y axis
        val (x2, y2) = GamepadSensors.axes(SensorMode.TILT_STICK, floatArrayOf(0f, 30f, 0f), 0, medium)
        assertTrue(x2 > 100)
        assertEquals(0, y2)
    }

    @Test
    fun theSameMovementGivesTheSameAxesInEveryScreenRotation() {
        // The player always tilts "forward" about the screen's right-hand axis; the device axis that is differs per rotation.
        val forward = mapOf(
            0 to floatArrayOf(-30f, 0f, 0f),
            1 to floatArrayOf(0f, -30f, 0f),
            2 to floatArrayOf(30f, 0f, 0f),
            3 to floatArrayOf(0f, 30f, 0f),
        )
        for ((rotation, rot) in forward) {
            val (_, y) = GamepadSensors.axes(SensorMode.TILT_STICK, rot, rotation, medium)
            assertTrue("rotation $rotation gave $y", y < -100)
        }
    }

    @Test
    fun toScreenMapsTheAxesPerDisplayRotation() {
        val rot = floatArrayOf(1f, 2f, 3f)
        assertEquals(1f to 2f, GamepadSensors.toScreen(rot, 0))
        assertEquals(2f to -1f, GamepadSensors.toScreen(rot, 1))
        assertEquals(-1f to -2f, GamepadSensors.toScreen(rot, 2))
        assertEquals(-2f to 1f, GamepadSensors.toScreen(rot, 3))
        assertEquals(1f to 2f, GamepadSensors.toScreen(rot, 7)) // unknown: treated as upright
    }

    @Test
    fun theWheelTurnsRightWhenTurnedClockwise() {
        val steer = GamepadOptions(sensor = SensorMode.STEERING)
        val (right, none) = GamepadSensors.axes(SensorMode.STEERING, floatArrayOf(0f, 0f, -30f), 1, steer)
        assertTrue(right > 100)
        assertEquals(0, none)
        assertTrue(GamepadSensors.axes(SensorMode.STEERING, floatArrayOf(0f, 0f, 30f), 1, steer).first < -100)
    }

    @Test
    fun smallMovementsInsideTheDeadZoneDoNothingAndOffIsAlwaysZero() {
        assertEquals(0 to 0, GamepadSensors.axes(SensorMode.TILT_STICK, floatArrayOf(2f, -3f, 1f), 0, medium))
        assertEquals(0 to 0, GamepadSensors.axes(SensorMode.OFF, floatArrayOf(40f, 40f, 40f), 0, medium))
    }

    @Test
    fun sensitivityAndFlipsChangeTheAmount() {
        val rot = floatArrayOf(0f, 16f, 0f)
        val low = GamepadSensors.axes(SensorMode.TILT_STICK, rot, 0, medium.copy(sensitivity = Sensitivity.LOW)).first
        val mid = GamepadSensors.axes(SensorMode.TILT_STICK, rot, 0, medium).first
        val high = GamepadSensors.axes(SensorMode.TILT_STICK, rot, 0, medium.copy(sensitivity = Sensitivity.HIGH)).first
        assertTrue("$low < $mid < $high", low < mid && mid < high)
        assertEquals(-mid, GamepadSensors.axes(SensorMode.TILT_STICK, rot, 0, medium.copy(flipX = true)).first)
        assertEquals(0, GamepadSensors.axes(SensorMode.TILT_STICK, rot, 0, medium.copy(flipY = true)).second)
    }

    @Test
    fun valuesComeInStepsAndNeverPassTheAxisLimit() {
        for (deg in -90..90) {
            val v = GamepadSensors.axes(SensorMode.TILT_STICK, floatArrayOf(0f, deg.toFloat(), 0f), 0, medium).first
            assertTrue(v in -GamepadState.AXIS_MAX..GamepadState.AXIS_MAX)
            assertTrue(v == -GamepadState.AXIS_MAX || v == GamepadState.AXIS_MAX || v % 8 == 0)
        }
    }

    @Test
    fun theSensorOnlyFillsInSticksThatAreNotTouched() {
        val touched = GamepadState(lx = 50)
        assertEquals(touched, GamepadSensors.merge(touched, SensorMode.STEERING, 90, 0))
        assertEquals(GamepadState(lx = 90), GamepadSensors.merge(GamepadState(), SensorMode.STEERING, 90, 0))
        assertEquals(GamepadState(lx = 10, ly = -20), GamepadSensors.merge(GamepadState(), SensorMode.TILT_STICK, 10, -20))
        assertEquals(GamepadState(ly = 5), GamepadSensors.merge(GamepadState(ly = 5), SensorMode.TILT_STICK, 10, -20))
        assertEquals(GamepadState(buttons = 1, rx = 7, ry = 8), GamepadSensors.merge(GamepadState(buttons = 1), SensorMode.TILT_MOUSE, 7, 8))
        assertEquals(GamepadState(rx = 1), GamepadSensors.merge(GamepadState(rx = 1), SensorMode.TILT_MOUSE, 7, 8))
        assertEquals(GamepadState(buttons = 3), GamepadSensors.merge(GamepadState(buttons = 3), SensorMode.OFF, 7, 8))
    }

    @Test
    fun optionsSurviveSavingAndBadTextGivesDefaults() {
        val o = GamepadOptions(GamepadStyle.PLAYSTATION, SensorMode.TILT_MOUSE, Sensitivity.HIGH, flipX = true, flipY = true)
        assertEquals(o, GamepadOptions.fromJson(o.toJson()))
        assertEquals(GamepadOptions(), GamepadOptions.fromJson(null))
        assertEquals(GamepadOptions(), GamepadOptions.fromJson("not json"))
        assertEquals(GamepadOptions(), GamepadOptions.fromJson("""{"style":"nope","sensor":"zzz","sens":9}"""))
    }

    @Test
    fun buttonNamesFollowTheStyleButTheBitsDoNot() {
        assertEquals("✕", GamepadStyle.GENERIC.label(GamepadControl.CROSS))
        assertEquals("A", GamepadStyle.XBOX.label(GamepadControl.CROSS))
        assertEquals("✕", GamepadStyle.PLAYSTATION.label(GamepadControl.CROSS))
        assertEquals("B", GamepadStyle.NINTENDO.label(GamepadControl.CROSS))
        assertEquals("Create", GamepadStyle.PLAYSTATION.label(GamepadControl.SELECT))
        assertEquals("ZR", GamepadStyle.NINTENDO.label(GamepadControl.R2))
        assertEquals("LT", GamepadStyle.XBOX.label(GamepadControl.L2))
        // every control has a non-empty title in every style; sticks have no label text
        for (style in GamepadStyle.entries) for (c in GamepadControl.entries) {
            assertTrue(style.title(c).isNotBlank())
            if (!c.stick) assertTrue(style.label(c).isNotBlank())
        }
        assertNotEquals(GamepadStyle.XBOX.label(GamepadControl.SQUARE), GamepadStyle.NINTENDO.label(GamepadControl.SQUARE))
        assertEquals(GamepadStyle.GENERIC, GamepadStyle.fromId("???"))
        assertEquals(GamepadStyle.XBOX, GamepadStyle.fromId("xbox"))
    }
}
