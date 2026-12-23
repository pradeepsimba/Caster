package mano.algo.caster.server

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

data class ShareScheduleConfig(
    val enabled: Boolean = false,
    val startHour: Int = 18,
    val startMinute: Int = 0,
    val endHour: Int = 23,
    val endMinute: Int = 0,
) {
    val startMinutesOfDay: Int get() = startHour * 60 + startMinute
    val endMinutesOfDay: Int get() = endHour * 60 + endMinute
}

/**
 * Scheduled sharing window helper (e.g. allow automatic sharing from 18:00 to 23:00,
 * or overnight windows like 22:00 to 06:00).
 */
object ShareSchedule {
    private const val PREFS = "caster_share_schedule"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_START_H = "start_h"
    private const val KEY_START_M = "start_m"
    private const val KEY_END_H = "end_h"
    private const val KEY_END_M = "end_m"

    private val _state = MutableStateFlow(ShareScheduleConfig())
    val state: StateFlow<ShareScheduleConfig> = _state.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = ShareScheduleConfig(
            enabled = p.getBoolean(KEY_ENABLED, false),
            startHour = p.getInt(KEY_START_H, 18).coerceIn(0, 23),
            startMinute = p.getInt(KEY_START_M, 0).coerceIn(0, 59),
            endHour = p.getInt(KEY_END_H, 23).coerceIn(0, 23),
            endMinute = p.getInt(KEY_END_M, 0).coerceIn(0, 59),
        )
    }

    fun save(context: Context, config: ShareScheduleConfig) {
        val clean = config.copy(
            startHour = config.startHour.coerceIn(0, 23),
            startMinute = config.startMinute.coerceIn(0, 59),
            endHour = config.endHour.coerceIn(0, 23),
            endMinute = config.endMinute.coerceIn(0, 59),
        )
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, clean.enabled)
            .putInt(KEY_START_H, clean.startHour)
            .putInt(KEY_START_M, clean.startMinute)
            .putInt(KEY_END_H, clean.endHour)
            .putInt(KEY_END_M, clean.endMinute)
            .apply()
        _state.value = clean
    }

    /** True when sharing is allowed right now: the schedule is off, or the local time is inside the chosen hours. */
    fun isAllowedNow(cal: Calendar = Calendar.getInstance()): Boolean {
        val cfg = _state.value
        if (!cfg.enabled) return true
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isWithinWindow(nowMin, cfg.startMinutesOfDay, cfg.endMinutesOfDay)
    }

    /** Pure time-window check supporting same-day and overnight (wrap-around midnight) ranges. */
    fun isWithinWindow(nowMinutes: Int, startMinutes: Int, endMinutes: Int): Boolean {
        if (startMinutes == endMinutes) return true
        return if (startMinutes < endMinutes) {
            nowMinutes in startMinutes until endMinutes
        } else {
            nowMinutes >= startMinutes || nowMinutes < endMinutes
        }
    }
}
