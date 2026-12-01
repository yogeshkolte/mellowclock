package app.mellowclock.model

import java.time.DayOfWeek
import java.time.Instant
import java.util.UUID

/** A day of the week, stored as "mon"…"sun" (design: Data model). Declared Monday first. */
enum class Weekday(val code: String, val dayOfWeek: DayOfWeek, val letter: String, val shortName: String) {
    MON("mon", DayOfWeek.MONDAY, "M", "Mon"),
    TUE("tue", DayOfWeek.TUESDAY, "T", "Tue"),
    WED("wed", DayOfWeek.WEDNESDAY, "W", "Wed"),
    THU("thu", DayOfWeek.THURSDAY, "T", "Thu"),
    FRI("fri", DayOfWeek.FRIDAY, "F", "Fri"),
    SAT("sat", DayOfWeek.SATURDAY, "S", "Sat"),
    SUN("sun", DayOfWeek.SUNDAY, "S", "Sun");

    companion object {
        fun fromCode(code: String): Weekday? = entries.firstOrNull { it.code == code }
        fun of(day: DayOfWeek): Weekday = entries.first { it.dayOfWeek == day }
        val weekdays = setOf(MON, TUE, WED, THU, FRI)
        val weekend = setOf(SAT, SUN)
    }
}

enum class BlockedReason(val code: String) {
    ABSENT("absent"), INVALID("invalid"), DELETED("deleted");

    companion object {
        fun fromCode(code: String): BlockedReason? = entries.firstOrNull { it.code == code }
    }
}

/** `armed`, `userOff` or `blocked(reason)`, stored as the flat `state` + `blockedReason` fields. */
sealed class AlarmState(val code: String) {
    data object Armed : AlarmState("armed")
    data object UserOff : AlarmState("userOff")
    data class Blocked(val reason: BlockedReason) : AlarmState("blocked")

    val blockedReason: BlockedReason? get() = (this as? Blocked)?.reason
}

data class MellowAlarm(
    val id: UUID,
    val hour: Int,
    val minute: Int,
    /** Sorted Monday first. Empty means one-time. */
    val repeatDays: List<Weekday>,
    val label: String?,
    val soundId: String,
    val state: AlarmState,
    val blockedSoundName: String?,
    val nextFireAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val isRepeating: Boolean get() = repeatDays.isNotEmpty()

    /** The label to show, or "Alarm" when there is none (PARITY.md). */
    val displayLabel: String get() = label?.takeIf { it.isNotBlank() } ?: "Alarm"

    val isValid: Boolean get() = hour in 0..23 && minute in 0..59 && (label?.length ?: 0) <= MAX_LABEL_LENGTH

    companion object {
        const val MAX_LABEL_LENGTH = 40

        fun new(hour: Int, minute: Int, soundId: String, now: Instant): MellowAlarm {
            val t = Timestamps.truncate(now)
            return MellowAlarm(UUID.randomUUID(), hour, minute, emptyList(), null, soundId, AlarmState.UserOff,
                null, null, t, t)
        }
    }
}

/** An imported sound (v1.1). Kept in the store so v1.0 round-trips files v1.1 writes. */
data class ImportedSound(
    val id: UUID,
    val displayName: String,
    val fileName: String,
    val durationMs: Int,
    val createdAt: Instant,
)

data class AlarmStoreFile(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val alarms: List<MellowAlarm> = emptyList(),
    val sounds: List<ImportedSound> = emptyList(),
) {
    fun alarm(id: UUID): MellowAlarm? = alarms.firstOrNull { it.id == id }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        val EMPTY = AlarmStoreFile()
    }
}

/** `YYYY-MM-DDTHH:MM:SSZ` in UTC, no fractional seconds (PARITY.md). */
object Timestamps {
    fun format(i: Instant): String = truncate(i).toString()
    fun parse(s: String): Instant? = runCatching { Instant.parse(s) }.getOrNull()
    fun truncate(i: Instant): Instant = Instant.ofEpochSecond(i.epochSecond)
}
