package app.mellowclock.ringing

import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** The real ticker stops for good, including when the task cancels itself while running. */
@RunWith(RobolectricTestRunner::class)
class HandlerTickerTest {
    private val looper = shadowOf(Looper.getMainLooper())

    @Test fun aTaskThatCancelsItselfIsNotPostedAgain() {
        var runs = 0
        var cancel: (() -> Unit)? = null
        cancel = HandlerTicker(Looper.getMainLooper()).every(50) {
            runs++
            if (runs == 3) cancel?.invoke()
        }
        looper.idleFor(Duration.ofSeconds(5))
        assertEquals(3, runs)
        assertTrue("nothing left queued", looper.isIdle && looper.nextScheduledTaskTime == java.time.Duration.ZERO)
    }

    @Test fun cancellingFromOutsideStopsIt() {
        var runs = 0
        val cancel = HandlerTicker(Looper.getMainLooper()).every(50) { runs++ }
        looper.idleFor(Duration.ofMillis(120))
        val before = runs
        cancel()
        looper.idleFor(Duration.ofSeconds(5))
        assertEquals(before, runs)
    }
}
