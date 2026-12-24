package mano.algo.caster.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the game controller layouts and options in `caster_gamepad.xml` (excluded from backups like the other preference files). */
object GamepadLayoutStore {
    private const val PREFS = "caster_gamepad"
    private const val KEY = "book"
    private const val OPTIONS_KEY = "options"

    private val _book = MutableStateFlow(GamepadLayoutBook())
    val book: StateFlow<GamepadLayoutBook> = _book.asStateFlow()
    private val _options = MutableStateFlow(GamepadOptions())
    val options: StateFlow<GamepadOptions> = _options.asStateFlow()
    @Volatile private var loaded = false
    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val app = context.applicationContext
            appContext = app
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            _book.value = GamepadLayoutBook.fromJson(prefs.getString(KEY, null))
            _options.value = GamepadOptions.fromJson(prefs.getString(OPTIONS_KEY, null))
            loaded = true
        }
    }

    /** Applies [change] to the saved layouts and saves the result. */
    fun update(change: (GamepadLayoutBook) -> GamepadLayoutBook) {
        val next = synchronized(this) { change(_book.value).also { _book.value = it } }
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(KEY, next.toJson())?.apply()
    }

    /** Applies [change] to the button names and sensor settings and saves the result. */
    fun updateOptions(change: (GamepadOptions) -> GamepadOptions) {
        val next = synchronized(this) { change(_options.value).also { _options.value = it } }
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(OPTIONS_KEY, next.toJson())?.apply()
    }
}
