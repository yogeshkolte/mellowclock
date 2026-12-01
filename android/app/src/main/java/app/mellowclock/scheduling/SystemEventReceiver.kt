package app.mellowclock.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mellowclock.graph
import kotlinx.coroutines.launch

/**
 * Runs the Reconciler after a restart (before and after first unlock), a clock or time-zone
 * change, and an app update. Spike 0 showed an update cancels every pending alarm, so
 * `MY_PACKAGE_REPLACED` must reschedule them (design file 53).
 */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val g = context.graph
        val done = goAsync()
        g.scope.launch {
            try { g.reconciler.run() } finally { done.finish() }
        }
    }

    companion object {
        val HANDLED = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
