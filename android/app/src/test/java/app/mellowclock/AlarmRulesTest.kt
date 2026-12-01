package app.mellowclock

import app.mellowclock.model.AlarmRules
import app.mellowclock.model.AlarmState
import app.mellowclock.model.Weekday.FRI
import app.mellowclock.model.Weekday.MON
import app.mellowclock.model.Weekday.SAT
import app.mellowclock.model.Weekday.SUN
import app.mellowclock.model.Weekday.THU
import app.mellowclock.model.Weekday.TUE
import app.mellowclock.model.Weekday.WED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** PAR-09: the same cases as iOS AlarmRulesTests. */
class AlarmRulesTest {
    private fun next(zone: ZoneId, after: String, hour: Int, minute: Int, days: List<app.mellowclock.model.Weekday> = emptyList()) =
        AlarmRules.nextOccurrence(hour, minute, days, T.utc(after), zone)

    @Test fun oneTimeLaterTodayElseTomorrow() {
        // 2026-11-30 10:00 in New York is 15:00Z.
        assertEquals(T.utc("2026-11-30T16:00:00Z"), next(T.newYork, "2026-11-30T15:00:00Z", 11, 0))
        assertEquals(T.utc("2026-12-01T14:00:00Z"), next(T.newYork, "2026-11-30T15:00:00Z", 9, 0))
        // The same minute that is ringing now is tomorrow's.
        assertEquals(T.utc("2026-12-01T15:00:00Z"), next(T.newYork, "2026-11-30T15:00:00Z", 10, 0))
    }

    @Test fun repeatingSkipsToNextListedDay() {
        assertEquals(T.utc("2026-12-05T12:00:00Z"), next(T.newYork, "2026-11-30T15:00:00Z", 7, 0, listOf(SAT, SUN)))
        assertEquals(T.utc("2026-12-07T12:00:00Z"), next(T.newYork, "2026-11-30T15:00:00Z", 7, 0, listOf(MON)))
    }

    @Test fun dstGapRingsAtTransition() {
        assertEquals(T.utc("2027-03-14T07:00:00Z"), next(T.newYork, "2027-03-13T12:00:00Z", 2, 30))
        assertEquals(T.utc("2027-03-28T01:00:00Z"), next(T.london, "2027-03-27T12:00:00Z", 1, 30))
        assertEquals(T.utc("2027-10-02T16:00:00Z"), next(T.sydney, "2027-10-02T00:00:00Z", 2, 30))
    }

    @Test fun dstOverlapRingsAtEarlierInstant() {
        assertEquals(T.utc("2027-11-07T05:30:00Z"), next(T.newYork, "2027-11-06T12:00:00Z", 1, 30))
        assertEquals(T.utc("2027-10-31T00:30:00Z"), next(T.london, "2027-10-30T12:00:00Z", 1, 30))
        assertEquals(T.utc("2027-04-03T15:30:00Z"), next(T.sydney, "2027-04-03T00:00:00Z", 2, 30))
    }

    @Test fun sameMinuteRule() {
        val now = T.utc("2026-11-30T15:00:00Z") // Monday 10:00 New York
        val weekdays = T.alarm(7, 0, listOf(MON, TUE, WED, THU, FRI))
        val weekend = T.alarm(7, 0, listOf(SAT, SUN))
        fun conflict(a: app.mellowclock.model.MellowAlarm, others: List<app.mellowclock.model.MellowAlarm>) =
            AlarmRules.conflict(a, others, now, T.newYork)
        assertNull(conflict(weekend, listOf(weekdays)))
        assertEquals(weekdays, conflict(T.alarm(7, 0, listOf(FRI)), listOf(weekdays)))
        assertNull(conflict(T.alarm(7, 1, listOf(FRI)), listOf(weekdays)))
        // A one-time 7:00 alarm set on Monday 10:00 rings Tuesday.
        val once = T.alarm(7, 0)
        assertEquals(weekdays, conflict(once, listOf(weekdays)))
        assertNull(conflict(once, listOf(weekend)))
        val other = T.alarm(7, 0)
        assertEquals(other, conflict(once, listOf(other)))
        assertNull(conflict(once, listOf(T.alarm(7, 0, state = AlarmState.UserOff))))
        assertNull(conflict(once, listOf(once)))
    }

    @Test fun fiftyAlarmLimit() {
        assertTrue(AlarmRules.canAdd(49))
        assertFalse(AlarmRules.canAdd(50))
    }

    @Test fun oneTimeAlarmIsPastOnceItsTimeHasPassed() {
        val now = T.utc("2026-11-30T15:00:00Z")
        assertTrue(AlarmRules.isPast(T.alarm(7, 0, next = T.utc("2026-11-30T12:00:00Z")), now))
        assertFalse(AlarmRules.isPast(T.alarm(7, 0, next = T.utc("2026-12-01T12:00:00Z")), now))
        assertFalse(AlarmRules.isPast(T.alarm(7, 0, listOf(MON), next = T.utc("2026-11-30T12:00:00Z")), now))
        assertFalse(AlarmRules.isPast(T.alarm(7, 0), now))
    }
}
