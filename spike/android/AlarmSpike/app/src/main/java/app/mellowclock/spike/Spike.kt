package app.mellowclock.spike

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Shared spike state. Everything lives in device-protected storage so the alarm can
 * fire, and the log can be written, before the first unlock after a reboot.
 */
object Spike {
    const val CHANNEL_ALARM = "alarm"
    const val NOTIF_ID = 1
    const val EXTRA_SCHEDULED = "scheduledAt"
    const val ACTION_DISMISS = "app.mellowclock.spike.DISMISS"
    const val AUTO_STOP_MS = 3 * 60 * 1000L

    /** FGS type: "systemExempted" or "mediaPlayback" (Q8). */
    const val KEY_FGS = "fgsType"
    /** Player: "mediaplayer" or "exoplayer" (loop seam test). */
    const val KEY_PLAYER = "player"
    const val KEY_PENDING = "pendingAt"

    fun dp(c: Context): Context = c.createDeviceProtectedStorageContext()
    fun prefs(c: Context) = dp(c).getSharedPreferences("spike", Context.MODE_PRIVATE)
    fun soundFile(c: Context) = File(dp(c).filesDir, "flat_29_5s.wav")
    private fun logFile(c: Context) = File(dp(c).filesDir, "spike_log.txt")

    private val fmt = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
    fun stamp(ms: Long): String = fmt.format(Instant.ofEpochMilli(ms))

    fun log(c: Context, line: String) {
        val entry = "${stamp(System.currentTimeMillis())} $line"
        android.util.Log.i("AlarmSpike", entry)
        logFile(c).appendText(entry + "\n")
    }

    fun readLog(c: Context): String = logFile(c).takeIf { it.exists() }?.readText() ?: ""
    fun clearLog(c: Context) { logFile(c).delete() }

    /** Copies the test sound from resources into device-protected storage. */
    fun installSound(c: Context) {
        val f = soundFile(c)
        if (!f.exists()) {
            c.resources.openRawResource(R.raw.flat_29_5s).use { input ->
                f.outputStream().use { input.copyTo(it) }
            }
        }
    }

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL_ALARM, "Alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun firePendingIntent(c: Context, at: Long): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
            .setData(Uri.parse("mellowclock://alarm/spike"))
            .putExtra(EXTRA_SCHEDULED, at)
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun schedule(c: Context, at: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), firePendingIntent(c, at))
        prefs(c).edit().putLong(KEY_PENDING, at).apply()
        log(c, "scheduled setAlarmClock for ${stamp(at)} fgs=${fgsType(c)} player=${player(c)}")
    }

    fun cancel(c: Context) {
        val at = prefs(c).getLong(KEY_PENDING, 0)
        c.getSystemService(AlarmManager::class.java).cancel(firePendingIntent(c, at))
        prefs(c).edit().remove(KEY_PENDING).apply()
        log(c, "cancelled")
    }

    fun fgsType(c: Context) = prefs(c).getString(KEY_FGS, "systemExempted")!!
    fun player(c: Context) = prefs(c).getString(KEY_PLAYER, "mediaplayer")!!
}
