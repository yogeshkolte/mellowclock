package app.mellowclock

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mellowclock.model.AlarmState
import app.mellowclock.model.AlarmStoreFile
import app.mellowclock.model.BlockedReason
import app.mellowclock.model.MellowAlarm
import app.mellowclock.ringing.AlarmService
import app.mellowclock.ringing.RingingState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

/**
 * The real alarm path on an emulator (design file 63): AlarmManager → AlarmReceiver →
 * AlarmService → dismiss → the one-time alarm turns off. Each test waits up to two minutes.
 */
@RunWith(AndroidJUnit4::class)
class AlarmFlowTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = context.graph

    @Before fun setUp() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        graph.store.load()
        graph.store.replace(AlarmStoreFile.EMPTY)
    }

    /** A one-time alarm at the next whole minute at least 5 s away. */
    private fun nextMinuteAlarm(soundId: String): MellowAlarm {
        val at = Instant.now().plusSeconds(65).atZone(ZoneId.systemDefault())
        return MellowAlarm.new(at.hour, at.minute, soundId, Instant.now())
    }

    private fun waitFor(timeoutMs: Long, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(250)
    }

    @Test fun alarmRingsAndDismissTurnsOneTimeAlarmOff() = runBlocking<Unit> {
        val a = nextMinuteAlarm("melody")
        assertEquals(AlarmRepository.Result.Done, graph.repository.save(a))
        waitFor(130_000) { RingingState.current.value != null }
        val ringing = checkNotNull(RingingState.current.value) { "the alarm did not ring" }
        assertEquals(a.id, ringing.alarmId)
        assertNull(ringing.error)
        context.startService(AlarmService.dismissIntent(context, a.id))
        waitFor(10_000) { RingingState.current.value == null && graph.store.current.alarm(a.id)?.state == AlarmState.UserOff }
        assertNull(RingingState.current.value)
        assertEquals(AlarmState.UserOff, graph.store.current.alarm(a.id)!!.state)
    }

    @Test fun missingSoundAtRingTimeShowsTheErrorWithNoSound() = runBlocking<Unit> {
        val a = nextMinuteAlarm("melody")
        assertEquals(AlarmRepository.Result.Done, graph.repository.save(a))
        // Swap the sound for one that doesn't exist, without a Reconciler pass.
        graph.store.update { f -> f.copy(alarms = f.alarms.map { it.copy(soundId = "gone") }) }
        waitFor(130_000) { RingingState.current.value?.error != null }
        assertNotNull(RingingState.current.value?.error)
        assertEquals(AlarmState.Blocked(BlockedReason.ABSENT), graph.store.current.alarm(a.id)!!.state)
        context.startService(AlarmService.dismissIntent(context, a.id))
    }
}
