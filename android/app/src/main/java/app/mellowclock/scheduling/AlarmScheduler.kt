package app.mellowclock.scheduling

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import app.mellowclock.ui.MainActivity
import java.time.Instant
import java.util.UUID

/** What the app needs from `AlarmManager`, behind an interface so tests can use a fake (design file 51). */
interface AlarmScheduling {
    /** Sets (or replaces) the one OS alarm for [id] at [triggerAt]. */
    fun schedule(id: UUID, triggerAt: Instant)
    fun cancel(id: UUID)
}

/**
 * One `setAlarmClock` alarm per armed alarm. The `PendingIntent` carries the alarm ID in its
 * data URI and the scheduled time as an extra; `FLAG_UPDATE_CURRENT` replaces the old extra.
 */
class AndroidAlarmScheduler(private val context: Context) : AlarmScheduling {
    private val manager = context.getSystemService(AlarmManager::class.java)

    // Lint only knows SCHEDULE_EXACT_ALARM; the app holds USE_EXACT_ALARM, checked just below.
    @SuppressLint("MissingPermission")
    override fun schedule(id: UUID, triggerAt: Instant) {
        // USE_EXACT_ALARM is granted at install, so this only fails if that ever changes.
        if (!manager.canScheduleExactAlarms()) throw SecurityException("exact alarms not allowed")
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt.toEpochMilli(), show), operation(id, triggerAt))
    }

    override fun cancel(id: UUID) {
        manager.cancel(operation(id, null))
    }

    private fun operation(id: UUID, triggerAt: Instant?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setData(uri(id))
        if (triggerAt != null) intent.putExtra(EXTRA_SCHEDULED_AT, triggerAt.toEpochMilli())
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object {
        const val EXTRA_SCHEDULED_AT = "scheduledAt"
        fun uri(id: UUID) = "mellowclock://alarm/$id".toUri()
        fun idFrom(intent: Intent): UUID? =
            intent.data?.lastPathSegment?.let { runCatching { UUID.fromString(it) }.getOrNull() }
    }
}
