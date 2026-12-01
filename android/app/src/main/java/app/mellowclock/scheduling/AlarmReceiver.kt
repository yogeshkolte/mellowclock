package app.mellowclock.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mellowclock.AlarmRepository
import app.mellowclock.diagnostics.EventLog
import app.mellowclock.graph
import app.mellowclock.model.AlarmState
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
        if (id != AlarmRepository.TEST_ALARM_ID && alarm?.state != AlarmState.Armed) {
            g.log.record(EventLog.Type.FIRED, id, detail = "ignored: alarm is not armed (${alarm?.state?.code ?: "deleted"})")
            return
        }
        context.startForegroundService(AlarmService.startIntent(context, id, scheduledAt))
        val done = goAsync()
        g.scope.launch {
            try { g.reconciler.run() } finally { done.finish() }
        }
    }
}
