package app.mellowclock.spike

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduled = intent.getLongExtra(Spike.EXTRA_SCHEDULED, 0)
        val now = System.currentTimeMillis()
        Spike.prefs(context).edit().remove(Spike.KEY_PENDING).apply()
        Spike.log(context, "receiver fired: scheduled ${Spike.stamp(scheduled)}, late by ${now - scheduled} ms")
        val svc = Intent(context, AlarmService::class.java).putExtra(Spike.EXTRA_SCHEDULED, scheduled)
        try {
            context.startForegroundService(svc)
        } catch (e: Exception) {
            Spike.log(context, "startForegroundService failed: $e")
        }
    }
}

/**
 * setAlarmClock alarms are cleared by a reboot. This re-arms the pending one so the
 * "fires before first unlock" test works (LOCKED_BOOT_COMPLETED arrives before unlock).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Spike.log(context, "boot: ${intent.action}")
        val at = Spike.prefs(context).getLong(Spike.KEY_PENDING, 0)
        if (at > System.currentTimeMillis()) Spike.schedule(context, at)
    }
}

/**
 * Test-only remote control over adb, so tests can run with the phone locked:
 *   adb shell am broadcast -n app.mellowclock.spike/.DebugReceiver --ei inSeconds 60
 *   adb shell am broadcast -n app.mellowclock.spike/.DebugReceiver --es fgs mediaPlayback --es player exoplayer
 *   adb shell am broadcast -n app.mellowclock.spike/.DebugReceiver --ez cancel true
 * Exported, so never copy this into the real app.
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = Spike.prefs(context).edit()
        intent.getStringExtra("fgs")?.let { p.putString(Spike.KEY_FGS, it) }
        intent.getStringExtra("player")?.let { p.putString(Spike.KEY_PLAYER, it) }
        p.apply()
        if (intent.getBooleanExtra("cancel", false)) { Spike.cancel(context); return }
        val s = intent.getIntExtra("inSeconds", -1)
        if (s >= 0) {
            val t = System.currentTimeMillis() + s * 1000L
            Spike.schedule(context, t - t % 1000)
        }
        Spike.log(context, "debug: fgs=${Spike.fgsType(context)} player=${Spike.player(context)}")
    }
}
