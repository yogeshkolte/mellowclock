package app.mellowclock

import app.mellowclock.model.AlarmState
import app.mellowclock.model.BlockedReason
import app.mellowclock.model.MellowAlarm
import app.mellowclock.model.Weekday
import app.mellowclock.sounds.SoundAvailability
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SoundLibraryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun theFourStates() {
        val s = Sandbox(tmp.root)
        assertEquals(SoundAvailability.Available, s.library.check("birds", emptyList()))
        assertEquals(SoundAvailability.Absent, s.library.check("unknown", emptyList()))
        s.raw["mellow_ocean_v1"] = null
        assertEquals(SoundAvailability.Absent, s.library.check("ocean", emptyList()))
        s.raw["mellow_water_v1"] = ByteArray(0)
        assertEquals(SoundAvailability.Invalid, s.library.check("water", emptyList()))
        s.raw["mellow_chimes_v1"] = ByteArray(100) { 7 }
        assertEquals(SoundAvailability.Invalid, s.library.check("chimes", emptyList()))
        s.unreadable += "mellow_birds_v1"
        assertTrue(s.library.check("birds", emptyList()) is SoundAvailability.Unreadable)
    }

    @Test fun importedFilesMissingAreAbsentNotUnreadable() {
        val s = Sandbox(tmp.root)
        val sound = app.mellowclock.model.ImportedSound(java.util.UUID.randomUUID(), "Mine", "mine.wav", 5000, s.now)
        val id = sound.id.toString()
        assertEquals(SoundAvailability.Absent, s.library.check(id, listOf(sound)))
        File(tmp.root, "sounds").mkdirs()
        val f = File(tmp.root, "sounds/mine.wav").apply { writeBytes(ByteArray(0)) }
        assertEquals(SoundAvailability.Invalid, s.library.check(id, listOf(sound)))
        f.writeBytes(T.wav())
        assertEquals(SoundAvailability.Available, s.library.check(id, listOf(sound)))
        assertEquals("Mine", s.library.displayName(id, listOf(sound)))
    }

    @Test fun catalogParsesTheBundledList() {
        val list = app.mellowclock.sounds.BundledSound.parseCatalog(File(T.specDir, "sound_catalog.json").readText())
        assertEquals(
            listOf("birds", "songbirds", "brook", "woodland", "chimes", "ocean", "beach", "water", "melody"),
            list.map { it.id },
        )
        // Every sound has a line to show under its name in the picker.
        assertTrue(list.all { it.subtitle.isNotBlank() })
    }
}

class ReconcilerTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun savingAPassKeepsChangesMadeWhileItRan() {
        val a = T.alarm(7, 0)
        val b = T.alarm(8, 0)
        val c = T.alarm(9, 0)
        val base = app.mellowclock.model.AlarmStoreFile(alarms = listOf(a, b))
        val next = T.utc("2026-12-01T12:00:00Z")
        val computed = base.copy(alarms = base.alarms.map { it.copy(nextFireAt = next) })
        // Meanwhile the person edited a, deleted b and added c.
        val editedA = a.copy(hour = 6)
        val live = base.copy(alarms = listOf(editedA, c))
        assertEquals(listOf(editedA, c), app.mellowclock.scheduling.Reconciler.merge(live, base, computed).alarms)
        // Nothing changed meanwhile: the pass's result is saved as it is.
        assertEquals(computed, app.mellowclock.scheduling.Reconciler.merge(base, base, computed))
        // Only c added: a and b take the pass's result.
        assertEquals(computed.alarms + c,
            app.mellowclock.scheduling.Reconciler.merge(base.copy(alarms = listOf(a, b, c)), base, computed).alarms)
    }

    @Test fun armedAlarmsAreScheduledAndGetNextFireAt() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(11, 0)
        val off = T.alarm(12, 0, state = AlarmState.UserOff)
        s.seed(a, off)
        s.reconciler.run()
        assertEquals(T.utc("2026-11-30T16:00:00Z"), s.scheduler.scheduled[a.id])
        assertEquals(T.utc("2026-11-30T16:00:00Z"), s.alarm(a.id).nextFireAt)
        assertNull(s.scheduler.scheduled[off.id])
        assertTrue("cancel ${off.id}" in s.scheduler.calls)
    }

    @Test fun oneTimeAlarmThatRangIsTurnedOff() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0, next = T.utc("2026-11-30T12:00:00Z"))
        val r = T.alarm(7, 0, listOf(Weekday.MON), next = T.utc("2026-11-30T12:00:00Z"))
        s.seed(a, r)
        s.reconciler.run()
        assertEquals(AlarmState.UserOff, s.alarm(a.id).state)
        assertNull(s.scheduler.scheduled[a.id])
        assertEquals(T.utc("2026-12-07T12:00:00Z"), s.scheduler.scheduled[r.id])
    }

    @Test fun aOneTimeAlarmWhoseTimeJustCameKeepsItsPendingBroadcast() = runTest {
        // The pass runs 10 s after the alarm time, before AlarmManager has delivered the broadcast.
        val s = Sandbox(tmp.root)
        val a = T.alarm(10, 0, next = T.utc("2026-11-30T14:59:50Z"))
        s.seed(a)
        s.scheduler.schedule(a.id, T.utc("2026-11-30T14:59:50Z"))
        s.reconciler.run()
        assertEquals(AlarmState.UserOff, s.alarm(a.id).state)
        // Not cancelled, so the broadcast still arrives and AlarmReceiver rings it.
        assertEquals(T.utc("2026-11-30T14:59:50Z"), s.scheduler.scheduled[a.id])
    }

    @Test fun unreadableStoreStopsThePass() = runTest {
        val s = Sandbox(tmp.root)
        s.store.file.writeText("{broken")
        s.reconciler.run()
        assertNotNull(s.reconciler.status.value.aborted)
        assertTrue(s.scheduler.calls.isEmpty())
        assertEquals("{broken", s.store.file.readText())
    }

    @Test fun missingSoundBlocksAndCancels() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0, sound = "ocean")
        s.seed(a)
        s.raw["mellow_ocean_v1"] = null
        s.reconciler.run()
        assertEquals(AlarmState.Blocked(BlockedReason.ABSENT), s.alarm(a.id).state)
        assertEquals("Ocean", s.alarm(a.id).blockedSoundName)
        assertTrue("cancel ${a.id}" in s.scheduler.calls)
        assertFalse(a.id in s.scheduler.scheduled)
    }

    @Test fun unreadableSoundStaysArmed() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0)
        s.seed(a)
        s.unreadable += "mellow_birds_v1"
        s.reconciler.run()
        assertEquals(AlarmState.Armed, s.alarm(a.id).state)
        assertTrue(a.id in s.scheduler.scheduled)
    }

    @Test fun failedCancelIsRetriedForDeletedAlarms() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0)
        s.seed(a)
        s.reconciler.run()
        s.scheduler.failCancel = true
        s.repository.deleteAlarm(a.id)
        assertTrue(a.id in s.scheduler.scheduled)
        s.scheduler.failCancel = false
        s.reconciler.run()
        assertFalse(a.id in s.scheduler.scheduled)
    }

    @Test fun scheduleFailureIsShownAndRetried() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0)
        s.seed(a)
        s.scheduler.failSchedule = true
        s.reconciler.run()
        assertEquals(setOf(a.id), s.reconciler.status.value.scheduleFailures)
        s.scheduler.failSchedule = false
        s.reconciler.run()
        assertTrue(s.reconciler.status.value.scheduleFailures.isEmpty())
        assertTrue(a.id in s.scheduler.scheduled)
    }

    @Test fun soundBackRaisesThePromptButDeletedDoesNot() = runTest {
        val s = Sandbox(tmp.root)
        val absent = T.alarm(7, 0, state = AlarmState.Blocked(BlockedReason.ABSENT))
        val deleted = T.alarm(8, 0, state = AlarmState.Blocked(BlockedReason.DELETED))
        s.seed(absent, deleted)
        s.reconciler.run()
        assertEquals(setOf(absent.id), s.reconciler.status.value.soundBack)
    }

    @Test fun blockedCallbackRunsForEachNewlyBlockedAlarm() = runTest {
        val s = Sandbox(tmp.root)
        val blocked = mutableListOf<MellowAlarm>()
        val r = app.mellowclock.scheduling.Reconciler(s.store, s.library, s.scheduler, s.log, { s.now }, { T.newYork }) { blocked += it }
        val a = T.alarm(7, 0, sound = "water")
        s.seed(a)
        s.raw["mellow_water_v1"] = ByteArray(0)
        r.run()
        assertEquals(listOf(a.id), blocked.map { it.id })
        assertEquals(AlarmState.Blocked(BlockedReason.INVALID), blocked.single().state)
    }

    @Test fun concurrentRequestsShareTheNextPass() = runTest {
        val s = Sandbox(tmp.root)
        s.seed(T.alarm(7, 0))
        List(5) { async { s.reconciler.run() } }.awaitAll()
        assertTrue(s.reconciler.passCount in 1..5)
        s.reconciler.run()
        assertTrue(s.reconciler.passCount >= 2)
    }
}

class AlarmRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun savingArmsAndSchedulesAndSameMinuteIsRefused() = runTest {
        val s = Sandbox(tmp.root)
        s.seed()
        val a = MellowAlarm.new(7, 0, "birds", s.now).copy(label = "  Gym  ")
        assertEquals(AlarmRepository.Result.Done, s.repository.save(a))
        assertEquals(AlarmState.Armed, s.alarm(a.id).state)
        assertEquals("Gym", s.alarm(a.id).label)
        assertTrue(a.id in s.scheduler.scheduled)
        val clash = MellowAlarm.new(7, 0, "ocean", s.now)
        val r = s.repository.save(clash)
        assertTrue(r is AlarmRepository.Result.Conflict)
        assertNull(s.store.current.alarm(clash.id))
    }

    @Test fun invalidAlarmIsRefused() = runTest {
        val s = Sandbox(tmp.root)
        s.seed()
        assertEquals(AlarmRepository.Result.Invalid, s.repository.save(MellowAlarm.new(7, 0, "birds", s.now).copy(label = "x".repeat(41))))
    }

    @Test fun switchingOffCancelsAndOnAppliesSameMinuteRule() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0)
        val b = T.alarm(7, 0, state = AlarmState.UserOff)
        s.seed(a, b)
        s.reconciler.run()
        assertTrue(s.repository.setArmed(b.id, true) is AlarmRepository.Result.Conflict)
        assertEquals(AlarmRepository.Result.Done, s.repository.setArmed(a.id, false))
        assertEquals(AlarmState.UserOff, s.alarm(a.id).state)
        assertFalse(a.id in s.scheduler.scheduled)
        assertEquals(AlarmRepository.Result.Done, s.repository.setArmed(b.id, true))
        assertTrue(b.id in s.scheduler.scheduled)
        assertEquals(AlarmRepository.Result.Invalid, s.repository.setArmed(java.util.UUID.randomUUID(), true))
    }

    @Test fun savingWithMissingSoundKeepsItBlocked() = runTest {
        val s = Sandbox(tmp.root)
        s.seed()
        s.raw["mellow_chimes_v1"] = null
        val a = MellowAlarm.new(7, 0, "chimes", s.now)
        assertEquals(AlarmRepository.Result.Done, s.repository.save(a))
        assertEquals(AlarmState.Blocked(BlockedReason.ABSENT), s.alarm(a.id).state)
        assertFalse(a.id in s.scheduler.scheduled)
    }

    @Test fun turnOnAfterSoundBack() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0, state = AlarmState.Blocked(BlockedReason.ABSENT))
        s.seed(a)
        assertEquals(AlarmRepository.Result.Done, s.repository.turnOnAfterSoundBack(a.id))
        assertEquals(AlarmState.Armed, s.alarm(a.id).state)
        assertNull(s.alarm(a.id).blockedSoundName)
        assertEquals(AlarmRepository.Result.Invalid, s.repository.turnOnAfterSoundBack(a.id))
    }

    @Test fun deletingCancelsBeforeRemoving() = runTest {
        val s = Sandbox(tmp.root)
        val a = T.alarm(7, 0)
        s.seed(a)
        s.reconciler.run()
        assertEquals(AlarmRepository.Result.Done, s.repository.deleteAlarm(a.id))
        assertNull(s.store.current.alarm(a.id))
        assertFalse(a.id in s.scheduler.scheduled)
    }

    @Test fun limitIsFiftyAlarms() = runTest {
        val s = Sandbox(tmp.root)
        s.seed(*Array(50) { T.alarm(it % 24, it / 24, state = AlarmState.UserOff) })
        assertFalse(s.repository.canAddAlarm)
        assertEquals(AlarmRepository.Result.LimitReached, s.repository.save(MellowAlarm.new(9, 9, "birds", s.now)))
    }

    @Test fun saveFailureIsReported() = runTest {
        val s = Sandbox(tmp.root)
        s.store.file.writeText("{broken")
        runCatching { s.store.load() }
        assertTrue(s.repository.save(MellowAlarm.new(7, 0, "birds", s.now)) is AlarmRepository.Result.SaveFailed)
    }

    @Test fun testAlarmIsScheduledButNeverStored() = runTest {
        val s = Sandbox(tmp.root)
        s.seed()
        val at = s.repository.scheduleTestAlarm()
        // 15:00:00 + 45 s → the next whole minute is 15:01.
        assertEquals(T.utc("2026-11-30T15:01:00Z"), at)
        assertEquals(at, s.scheduler.scheduled[AlarmRepository.TEST_ALARM_ID])
        assertTrue(s.store.current.alarms.isEmpty())
        s.reconciler.run()
        assertTrue(AlarmRepository.TEST_ALARM_ID in s.scheduler.scheduled)
        s.scheduler.failSchedule = true
        assertNull(s.repository.scheduleTestAlarm())
    }
}
