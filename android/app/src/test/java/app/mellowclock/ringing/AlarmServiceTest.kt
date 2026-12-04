package app.mellowclock.ringing

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import app.mellowclock.MellowApp
import app.mellowclock.diagnostics.EventLog
import app.mellowclock.graph
import app.mellowclock.model.AlarmState
import app.mellowclock.model.AlarmStoreFile
import app.mellowclock.model.BlockedReason
import app.mellowclock.model.MellowAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class AlarmServiceTest {
    private val app = ApplicationProvider.getApplicationContext<MellowApp>()
    private val audio = app.getSystemService(AudioManager::class.java)
    private var controller: ServiceController<AlarmService>? = null

    private fun alarm(sound: String, label: String? = null): MellowAlarm =
        MellowAlarm.new(7, 0, sound, Instant.now()).copy(state = AlarmState.Armed, label = label)

    private fun seed(vararg alarms: MellowAlarm) {
        app.graph.store.load()
        app.graph.store.replace(AlarmStoreFile(alarms = alarms.toList()))
    }

    private fun ring(a: MellowAlarm, scheduledAt: Long = System.currentTimeMillis()): AlarmService {
        val c = controller ?: Robolectric.buildService(AlarmService::class.java).create().also { controller = it }
        c.withIntent(AlarmService.startIntent(app, a.id, scheduledAt)).startCommand(0, 1)
        return c.get()
    }

    private fun events() = app.graph.log.entries().joinToString("\n")

    @Before fun volume() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 5, 0)
    }

    @After fun tearDown() {
        controller?.destroy()
        RingingState.mutable.value = null
    }

    @Test fun ringsInTheForegroundWithoutTouchingTheVolume() {
        val a = alarm("melody", "Gym")
        seed(a)
        val service = ring(a)
        val r = RingingState.current.value
        assertNotNull(r)
        assertEquals("Gym", r!!.label)
        assertNull(r.error)
        val shadow = shadowOf(service)
        assertTrue(shadow.isForegroundStopped.not())
        assertNotNull(shadow.lastForegroundNotification)
        assertEquals(AlarmNotifications.RINGING_ID, shadow.lastForegroundNotificationId)
        assertTrue(events().contains("\"fired\""))
        // The app never changes the system volume (design: no setStreamVolume).
        assertEquals(5, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun stopsByItselfThreeMinutesAfterTheAlarmTime() {
        val a = alarm("melody")
        seed(a)
        ring(a, scheduledAt = System.currentTimeMillis())
        ShadowLooper.idleMainLooper(179, TimeUnit.SECONDS)
        assertNotNull(RingingState.current.value)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNull(RingingState.current.value)
        assertTrue(events().contains("\"autoStopped\""))
    }

    @Test fun aLateStartStillStopsAtTheScheduledTimePlusThreeMinutes() {
        val a = alarm("melody")
        seed(a)
        ring(a, scheduledAt = System.currentTimeMillis() - 170_000)
        ShadowLooper.idleMainLooper(11, TimeUnit.SECONDS)
        assertNull(RingingState.current.value)
    }

    @Test fun dismissStopsAndLogs() {
        val a = alarm("melody")
        seed(a)
        ring(a)
        controller!!.withIntent(AlarmService.dismissIntent(app, a.id)).startCommand(0, 2)
        assertNull(RingingState.current.value)
        assertTrue(events().contains("\"dismissed\""))
    }

    @Test fun aSecondAlarmReplacesTheFirst() {
        val a = alarm("melody", "First")
        val b = alarm("ocean", "Second").copy(minute = 1)
        seed(a, b)
        ring(a)
        ring(b)
        assertEquals(b.id, RingingState.current.value!!.alarmId)
        assertTrue(events().contains("replaced by another alarm"))
    }

    @Test fun aMissingSoundShowsTheErrorAndBlocksTheAlarm() {
        val a = alarm("gone", "Gym")
        seed(a)
        ring(a)
        val r = RingingState.current.value!!
        assertEquals("Gym alarm is off: its sound 'gone' can't be found. Choose another sound.", r.error)
        assertEquals(AlarmState.Blocked(BlockedReason.ABSENT), app.graph.store.current.alarm(a.id)!!.state)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(shadowOf(nm).allNotifications.isNotEmpty())
        assertTrue(events().contains("\"${EventLog.Type.BLOCKED.code}\""))
        // It still stops by itself.
        ShadowLooper.idleMainLooper(4, TimeUnit.MINUTES)
        assertNull(RingingState.current.value)
    }
}
