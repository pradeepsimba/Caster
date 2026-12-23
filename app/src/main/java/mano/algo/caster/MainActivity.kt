package mano.algo.caster

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import mano.algo.caster.cast.ShareIntake
import mano.algo.caster.tv.TvKey
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.ui.CasterApp
import mano.algo.caster.ui.theme.CasterTheme
import mano.algo.caster.ui.theme.ThemePrefs

// FragmentActivity (still a ComponentActivity) because the Chromecast device chooser is a dialog fragment.
class MainActivity : FragmentActivity() {
    private var pendingQrScan by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemePrefs.init(this)
        enableEdgeToEdge()
        // Only the very first start: a recreated activity (rotation) still holds the same intent, which was already taken.
        if (savedInstanceState == null) takeShared(intent)
        setContent {
            CasterTheme {
                CasterApp(
                    pendingQrScan = pendingQrScan,
                    onQrScanHandled = { pendingQrScan = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeShared(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (TvRemote.state.value is TvRemote.State.Connected) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    TvRemote.key(TvKey.VOLUME_UP, repeating = (event?.repeatCount ?: 0) > 0)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    TvRemote.key(TvKey.VOLUME_DOWN, repeating = (event?.repeatCount ?: 0) > 0)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_MUTE -> {
                    TvRemote.key(TvKey.MUTE)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (TvRemote.state.value is TvRemote.State.Connected) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE -> return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    /** Handles incoming share intents or launcher shortcuts such as Scan QR. */
    private fun takeShared(intent: Intent?) {
        when (intent?.action) {
            ACTION_SCAN_QR -> {
                pendingQrScan = true
                intent.action = null
            }
            Intent.ACTION_SEND -> {
                if (!ShareIntake.handle(this, intent)) {
                    Toast.makeText(this, "Caster can only play videos from this phone's gallery. Share it from the Gallery app.", Toast.LENGTH_LONG).show()
                }
                intent.action = null // taken: a later recreation must not do it again
            }
        }
    }

    companion object {
        const val ACTION_SCAN_QR = "mano.algo.caster.action.SCAN_QR"
    }
}
