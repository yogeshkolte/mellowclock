package app.mellowclock.diagnostics

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * Things outside the app that can stop an alarm from showing or ringing (design file 59).
 * Settings shows a warning with a button for each one that is wrong.
 */
data class Health(
    val notificationsEnabled: Boolean,
    /** Null below Android 14, where full-screen intent can't be turned off. */
    val fullScreenAllowed: Boolean?,
    val dndBlocksAlarms: Boolean,
    /** Null on makers that don't kill background apps aggressively. */
    val batteryOptimized: Boolean?,
) {
    val allGood: Boolean get() = notificationsEnabled && fullScreenAllowed != false && !dndBlocksAlarms && batteryOptimized != true

    companion object {
        private val AGGRESSIVE_MAKERS = setOf("samsung", "xiaomi", "oneplus")

        fun check(context: Context): Health {
            val nm = context.getSystemService(NotificationManager::class.java)
            val fullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) nm.canUseFullScreenIntent() else null
            val dnd = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                    nm.consolidatedNotificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS == 0)
            val battery = if (Build.MANUFACTURER.lowercase() in AGGRESSIVE_MAKERS) {
                !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
            } else null
            return Health(nm.areNotificationsEnabled(), fullScreen, dnd, battery)
        }
    }
}
