package app.mellowclock.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mellowclock.AlarmRepository
import app.mellowclock.diagnostics.EventLog
import app.mellowclock.graph
import app.mellowclock.model.AlarmState
import app.mellowclock.model.MellowAlarm
import app.mellowclock.ringing.AlarmService
import kotlinx.coroutines.launch

/**
 * Receives the `setAlarmClock` alarm (design file 52). If the alarm is still armed it starts
 * `AlarmService`, then runs the Reconciler, which sets a repeating alarm's next occurrence.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val g = context.graph
        val id = AndroidAlarmScheduler.idFrom(intent) ?: return
        val scheduledAt = intent.getLongExtra(AndroidAlarmScheduler.EXTRA_SCHEDULED_AT, System.currentTimeMillis())
        val alarm = runCatching { g.store.load() }.getOrNull()?.alarm(id)
        if (id != AlarmRepository.TEST_ALARM_ID && alarm?.state != AlarmState.Armed && !justPassed(alarm, scheduledAt)) {
            g.log.record(EventLog.Type.FIRED, id, detail = "ignored: alarm is not armed (${alarm?.state?.code ?: "deleted"})")
            return
        }
        context.startForegroundService(AlarmService.startIntent(context, id, scheduledAt))
        val done = goAsync()
        g.scope.launch {
            try { g.reconciler.run() } finally { done.finish() }
        }
    }

    /**
     * A one-time alarm the Reconciler turned off because its time had come, in the moment between
     * the alarm time and this broadcast arriving (for example, the app was opened at exactly that
     * time). It still rings. An alarm the person turned off before its time has an earlier
     * updatedAt and stays silent.
     */
    private fun justPassed(alarm: MellowAlarm?, scheduledAt: Long): Boolean {
        if (alarm == null || alarm.isRepeating || alarm.state != AlarmState.UserOff || alarm.nextFireAt != null) return false
        val offAt = alarm.updatedAt.toEpochMilli()
        return offAt >= scheduledAt - 1_000 && offAt < scheduledAt + AlarmService.AUTO_STOP_MS
    }
}
