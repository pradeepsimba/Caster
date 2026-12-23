package mano.algo.caster.security

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mano.algo.caster.CrashLog
import java.io.File

/**
 * Battery-friendly repeating local backup runner triggered by [AlarmManager].
 * Saves an encrypted snapshot inside app-private storage (`filesDir/caster_auto_backup.enc`).
 */
class AutoBackupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runBackupNow(app)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val PREFS = "caster_autobackup"
        private const val KEY_INTERVAL_DAYS = "interval_days"
        private const val KEY_LAST_MS = "last_backup_ms"
        private const val KEY_PASS = "passphrase"
        private const val BACKUP_FILE = "caster_auto_backup.enc"
        private const val REQ_CODE = 4071

        fun intervalDays(context: Context): Int =
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_INTERVAL_DAYS, 0)

        fun lastBackupMs(context: Context): Long =
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_MS, 0L)

        fun schedule(context: Context, days: Int) {
            val app = context.applicationContext
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_INTERVAL_DAYS, days.coerceAtLeast(0))
                .apply()

            val alarm = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = PendingIntent.getBroadcast(
                app,
                REQ_CODE,
                Intent(app, AutoBackupReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (days <= 0) {
                alarm.cancel(pi)
                return
            }
            val intervalMs = days.toLong() * 24L * 60L * 60L * 1000L
            alarm.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + intervalMs,
                intervalMs,
                pi,
            )
        }

        fun runBackupNow(context: Context): Boolean {
            val app = context.applicationContext
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val pass = prefs.getString(KEY_PASS, null)?.takeIf { it.length >= 4 } ?: "caster-local-auto"
            return runCatching {
                val bundle = BackupManager.exportBundle(app, pass)
                File(app.filesDir, BACKUP_FILE).writeText(bundle, Charsets.UTF_8)
                prefs.edit().putLong(KEY_LAST_MS, System.currentTimeMillis()).apply()
                CrashLog.note(app, "auto backup saved")
                true
            }.getOrDefault(false)
        }
    }
}
