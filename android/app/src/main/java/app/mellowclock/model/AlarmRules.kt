package app.mellowclock.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The alarm rules shared with iOS (design: Alarm rules; PAR-09). */
object AlarmRules {
    const val MAX_ALARMS = 50

    /**
     * The next time the alarm rings strictly after [after], in [zone]. A local time in a skipped
     * hour (spring) rings at the transition instant; a repeated hour (autumn) at the earlier
     * instant. `ZonedDateTime.of` would move 2:30 to 3:30, so the gap is handled explicitly.
     */
    fun nextOccurrence(hour: Int, minute: Int, repeatDays: List<Weekday>, after: Instant, zone: ZoneId): Instant {
        val today = after.atZone(zone).toLocalDate()
        for (offset in 0L..8L) {
            val day = today.plusDays(offset)
            if (repeatDays.isNotEmpty() && Weekday.of(day.dayOfWeek) !in repeatDays) continue
            val t = instant(day, hour, minute, zone)
            if (t.isAfter(after)) return t
        }
        return after.plusSeconds(86_400) // Unreachable for valid input.
    }

    fun nextOccurrence(a: MellowAlarm, after: Instant, zone: ZoneId): Instant =
        nextOccurrence(a.hour, a.minute, a.repeatDays, after, zone)

    /** The instant a local wall-clock time happens, with the gap and overlap rules above. */
    fun instant(day: LocalDate, hour: Int, minute: Int, zone: ZoneId): Instant {
        val local = LocalDateTime.of(day, LocalTime.of(hour, minute))
        val rules = zone.rules
        val offsets = rules.getValidOffsets(local)
        if (offsets.isNotEmpty()) return offsets.map { local.toInstant(it) }.min()
        // In a gap: ring at the transition, the first valid instant after the jump.
        return rules.getTransition(local).instant
    }

    /**
     * The same-minute rule: an armed alarm (other than [candidate]) that rings at the same hour
     * and minute on a shared day, or null. One-time alarms use the day of their next occurrence.
     */
    fun conflict(candidate: MellowAlarm, alarms: List<MellowAlarm>, now: Instant, zone: ZoneId): MellowAlarm? =
        alarms.firstOrNull { other ->
            other.id != candidate.id && other.state == AlarmState.Armed && other.hour == candidate.hour &&
                other.minute == candidate.minute && days(candidate, now, zone).any { it in days(other, now, zone) }
        }

    private fun days(a: MellowAlarm, now: Instant, zone: ZoneId): Set<Weekday> =
        if (a.isRepeating) a.repeatDays.toSet()
        else setOf(Weekday.of(nextOccurrence(a, now, zone).atZone(zone).dayOfWeek))

    fun canAdd(count: Int): Boolean = count < MAX_ALARMS

    /** A one-time alarm whose ring time has passed: the Reconciler turns it off. */
    fun isPast(a: MellowAlarm, now: Instant): Boolean {
        if (a.isRepeating) return false
        val next = a.nextFireAt ?: return false
        return !next.isAfter(now)
    }
}
