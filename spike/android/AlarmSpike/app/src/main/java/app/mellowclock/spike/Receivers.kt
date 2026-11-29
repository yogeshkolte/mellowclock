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
