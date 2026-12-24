package mano.algo.caster.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the game controller layouts in `caster_gamepad.xml` (excluded from backups like the other preference files). */
object GamepadLayoutStore {
    private const val PREFS = "caster_gamepad"
    private const val KEY = "book"

    private val _book = MutableStateFlow(GamepadLayoutBook())
    val book: StateFlow<GamepadLayoutBook> = _book.asStateFlow()
    @Volatile private var loaded = false
    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val app = context.applicationContext
            appContext = app
            _book.value = GamepadLayoutBook.fromJson(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
            loaded = true
        }
    }

    /** Applies [change] to the saved layouts and saves the result. */
    fun update(change: (GamepadLayoutBook) -> GamepadLayoutBook) {
        val next = synchronized(this) { change(_book.value).also { _book.value = it } }
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(KEY, next.toJson())?.apply()
    }
}
