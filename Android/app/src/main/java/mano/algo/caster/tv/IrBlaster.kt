package mano.algo.caster.tv

import android.content.Context
import android.hardware.ConsumerIrManager

/**
 * Hardware IR blaster helper for phones that include an infrared emitter
 * (`ConsumerIrManager`), allowing basic control of non-smart TVs.
 */
object IrBlaster {
    fun hasEmitter(context: Context): Boolean = runCatching {
        val mgr = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        mgr?.hasIrEmitter() == true
    }.getOrDefault(false)

    /** Transmits an IR pulse pattern (microseconds) at the given carrier frequency (Hz). */
    fun transmit(context: Context, carrierFrequencyHz: Int, patternMicros: IntArray): Boolean = runCatching {
        val mgr = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
            ?: return false
        if (!mgr.hasIrEmitter() || patternMicros.isEmpty()) return false
        mgr.transmit(carrierFrequencyHz, patternMicros)
        true
    }.getOrDefault(false)
}
