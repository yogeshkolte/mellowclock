package app.mellowclock.scheduling

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.mellowclock.MellowApp
import app.mellowclock.graph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SystemEventReceiverTest {
    private val app = ApplicationProvider.getApplicationContext<MellowApp>()

    private fun waitForPasses(n: Int) {
        val end = System.currentTimeMillis() + 5_000
        while (app.graph.reconciler.passCount < n && System.currentTimeMillis() < end) Thread.sleep(10)
    }

    @Test fun eachSystemEventRunsTheReconciler() {
        val actions = listOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED,
        )
        assertEquals(SystemEventReceiver.HANDLED, actions.toSet())
        actions.forEachIndexed { i, action ->
            SystemEventReceiver().onReceive(app, Intent(action))
            waitForPasses(i + 1)
            assertEquals("after $action", i + 1, app.graph.reconciler.passCount)
        }
    }

    @Test fun otherBroadcastsAreIgnored() {
        SystemEventReceiver().onReceive(app, Intent(Intent.ACTION_SCREEN_ON))
        Thread.sleep(100)
        assertTrue(app.graph.reconciler.passCount == 0)
    }
}
