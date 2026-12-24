package mano.algo.caster.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import mano.algo.caster.remote.GamepadOptions
import mano.algo.caster.remote.GamepadSensors
import mano.algo.caster.remote.SensorMode
import mano.algo.caster.remote.TiltPointer

/**
 * Reads the phone's rotation while [mode] is not off and reports the stick axes it makes ([onAxes], -127..127). The pose
 * when the sensor starts, or when [recenter] changes, is "straight". The maths is in [GamepadSensors].
 */
@Composable
internal fun GamepadSensorEffect(
    mode: SensorMode,
    options: GamepadOptions,
    recenter: Int,
    onAxes: (Int, Int) -> Unit,
    onUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val latestOptions = rememberUpdatedState(options)
    val latestAxes = rememberUpdatedState(onAxes)
    DisposableEffect(mode, recenter) {
        if (mode == SensorMode.OFF) return@DisposableEffect onDispose { }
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
                val (x, y) = GamepadSensors.axes(mode, rot, view.display?.rotation ?: 0, latestOptions.value)
                latestAxes.value(x, y)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            latestAxes.value(0, 0)
        }
    }
}
