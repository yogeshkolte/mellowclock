package app.mellowclock.ringing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.mellowclock.R
import app.mellowclock.ui.MainActivity
import java.util.UUID

/**
 * The ringing notification and its channels (design file 58). The `alarm` channel makes no
 * sound and never vibrates: `AlarmService` plays the audio. Dismiss in the notification is the
 * only way to stop the alarm when full-screen intent is denied (Spike 0).
 */
object AlarmNotifications {
    const val CHANNEL_ALARM = "alarm"
    const val CHANNEL_BLOCKED = "blocked"
    const val RINGING_ID = 1
    const val BLOCKED_ID = 2

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALARM, context.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_BLOCKED, context.getString(R.string.channel_blocked), NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
        })
    }

    fun ringing(context: Context, alarmId: UUID, title: String, text: String): Notification {
        val screen = PendingIntent.getActivity(
            context, 0, Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismiss = PendingIntent.getService(
            context, 1, AlarmService.dismissIntent(context, alarmId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(screen, true)
            .setContentIntent(screen)
            .addAction(Notification.Action.Builder(null, context.getString(R.string.dismiss), dismiss).build())
            .build()
    }

    /** Posted when the service blocks an alarm because its sound is missing. */
    fun blocked(context: Context, text: String): Notification {
        // An explicit intent: before the first unlock the launch intent is null, because MainActivity
        // isn't direct-boot aware, and a null intent here would crash the ringing service.
        val main = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(
            context, 2, main, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(context, CHANNEL_BLOCKED)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
    }
}
