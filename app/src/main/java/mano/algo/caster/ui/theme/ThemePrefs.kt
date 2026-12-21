package mano.algo.caster.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AccentPreset(
    val label: String,
    val darkPrimary: Color,
    val darkContainer: Color,
    val lightPrimary: Color,
    val lightContainer: Color,
) {
    IRIS("Iris", Indigo80, IndigoDeep, Indigo40, Indigo90),
    CYAN("Cyan", Sky80, Color(0xFF0E3A4C), Sky40, Color(0xFFD6F3FA)),
    EMERALD("Emerald", Color(0xFF34D399), Color(0xFF064E3B), Color(0xFF059669), Color(0xFFD1FAE5)),
    AMBER("Amber", Amber80, Color(0xFF78350F), Amber40, Color(0xFFFEF3C7)),
}

data class ThemeConfig(
    val amoledBlack: Boolean = false,
    val accent: AccentPreset = AccentPreset.IRIS,
)

object ThemePrefs {
    private const val PREFS = "caster_theme"
    private const val KEY_AMOLED = "amoled_black"
    private const val KEY_ACCENT = "accent"

    @Volatile private var loaded = false
    private val _state = MutableStateFlow(ThemeConfig())
    val state: StateFlow<ThemeConfig> = _state.asStateFlow()

    fun init(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val amoled = prefs.getBoolean(KEY_AMOLED, false)
        val accentName = prefs.getString(KEY_ACCENT, AccentPreset.IRIS.name)
        val accent = AccentPreset.entries.firstOrNull { it.name == accentName } ?: AccentPreset.IRIS
        _state.value = ThemeConfig(amoledBlack = amoled, accent = accent)
        loaded = true
    }

    fun setAmoledBlack(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AMOLED, enabled).apply()
        _state.value = _state.value.copy(amoledBlack = enabled)
    }

    fun setAccent(context: Context, preset: AccentPreset) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACCENT, preset.name).apply()
        _state.value = _state.value.copy(accent = preset)
    }
}
