package mano.algo.caster.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadStateTest {

    @Test
    fun buttonsAreSetAndClearedIndependently() {
        var s = GamepadState()
        assertTrue(s.isIdle())
        s = s.withButton(GamepadState.CROSS, true).withButton(GamepadState.L1, true)
        assertEquals(GamepadState.CROSS or GamepadState.L1, s.buttons)
        s = s.withButton(GamepadState.CROSS, false)
        assertEquals(GamepadState.L1, s.buttons)
        assertFalse(s.isIdle())
        assertTrue(s.withButton(GamepadState.L1, false).isIdle())
        // an axis alone is not idle either
        assertFalse(GamepadState(lx = 5).isIdle())
    }

    @Test
    fun theButtonBitsMatchThePcApp() {
        // The numbers below are the ones in PC-App Gamepad.java; change both sides together.
        assertEquals(1, GamepadState.UP)
        assertEquals(1 shl 5, GamepadState.CROSS)
        assertEquals(1 shl 7, GamepadState.CIRCLE)
        assertEquals(1 shl 8, GamepadState.L1)
        assertEquals(1 shl 11, GamepadState.R2)
        assertEquals(1 shl 13, GamepadState.START)
        assertEquals(1 shl 14, GamepadState.L3)
        assertEquals(1 shl 15, GamepadState.R3)
        assertEquals(0xFFFF, GamepadState.ALL_BUTTONS)
    }

    @Test
    fun theUdpBodyIsTheLayoutThePcReads() {
        val s = GamepadState(buttons = 0x2021, lx = 127, ly = -128, rx = -1, ry = 5)
        val body = GamepadPacket.udpBody(0x02, 513, s)
        // C5 version 06, seq 513 = 01 02, buttons 0x2021 = 21 20, lx ly rx ry
        assertArrayEquals(
            byteArrayOf(0xC5.toByte(), 2, 6, 0x01, 0x02, 0x21, 0x20, 127, -127, -1, 5),
            body,
        )
    }

    @Test
    fun theCounterWrapsAndAxesAreLimited() {
        val body = GamepadPacket.udpBody(0x02, 0x1_0005, GamepadState(lx = 1000, ly = -1000))
        assertEquals(5, body[3].toInt())
        assertEquals(0, body[4].toInt())
        assertEquals(127, body[7].toInt())
        assertEquals(-127, body[8].toInt())
    }

    @Test
    fun theHttpCommandCarriesTheSameState() {
        assertEquals("gp:7,32,-100,50,0,127", GamepadPacket.httpCommand(7, GamepadState(buttons = 32, lx = -100, ly = 50, rx = 0, ry = 127)))
        assertEquals("gp:1,0,0,0,0,0", GamepadPacket.httpCommand(0x10001, GamepadState()))
        // bits outside the 16 buttons are dropped
        assertEquals("gp:2,65535,0,0,0,0", GamepadPacket.httpCommand(2, GamepadState(buttons = -1)))
    }

    @Test
    fun aStickHasADeadZoneAndStopsAtFullDeflection() {
        assertEquals(0 to 0, GamepadMath.stick(3f, 3f, 100f))
        assertEquals(127 to 0, GamepadMath.stick(100f, 0f, 100f))
        assertEquals(-127 to 0, GamepadMath.stick(-250f, 0f, 100f)) // dragged beyond the edge
        assertEquals(0 to 127, GamepadMath.stick(0f, 100f, 100f)) // down is positive, like the screen
        val diagonal = GamepadMath.stick(300f, 300f, 100f)
        assertTrue(diagonal.first in 89..91 && diagonal.second in 89..91) // 127 * 0.707, not 127 on both
        assertEquals(0 to 0, GamepadMath.stick(50f, 50f, 0f))
    }

    @Test
    fun steeringIgnoresSmallTiltsAndSaturates() {
        assertEquals(0, GamepadMath.tilt(2f))
        assertEquals(0, GamepadMath.tilt(-3.9f))
        assertEquals(127, GamepadMath.tilt(45f))
        assertEquals(-127, GamepadMath.tilt(-45f))
        val half = GamepadMath.tilt(16f)
        assertTrue(half in 55..72)
        assertEquals(-half, GamepadMath.tilt(-16f))
    }
}
