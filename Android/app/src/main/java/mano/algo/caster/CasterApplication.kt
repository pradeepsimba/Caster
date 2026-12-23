package mano.algo.caster

import android.app.Application
import java.io.File

class CasterApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // First thing, so a crash in the sharing service (which can start without the screen) is recorded too.
        CrashLog.install(this)
        // Load persisted LAN TOFU TLS certificate pins (Chromecast, Fire TV).
        mano.algo.caster.security.LocalTlsPin.init(File(filesDir, mano.algo.caster.security.LocalTlsPin.FILE_NAME))
        // Ensure FreeRDP has appContext/filesDir before any RDP connection attempt starts.
        mano.algo.caster.remote.RdpSession.init(this)
        // Older versions kept re-encoded copies of videos here (a feature that was removed). They can be large and were
        // only cleaned up when sharing stopped normally, so clear whatever a killed app left behind.
        // A widget or shortcut left saying "on" after the app was ended by the system is corrected off the main thread.
        Thread {
            runCatching { mano.algo.caster.quick.ShareWidget.update(this) }
            runCatching { mano.algo.caster.quick.ShareShortcut.update(this) }
            val leftovers = File(cacheDir, "converted")
            if (leftovers.exists()) runCatching { leftovers.deleteRecursively() }
        }.start()
    }
}
