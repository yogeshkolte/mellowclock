package app.mellowclock

import app.mellowclock.model.AlarmRules
import app.mellowclock.model.AlarmState
import app.mellowclock.model.AlarmStoreFile
import app.mellowclock.model.MellowAlarm
import app.mellowclock.model.Timestamps
import app.mellowclock.scheduling.AlarmScheduling
import app.mellowclock.scheduling.Reconciler
import app.mellowclock.sounds.SoundLibrary
import app.mellowclock.storage.AlarmStore
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * The user's actions (design file 48; the Android equivalent of iOS `AppModel`). Every change
 * saves the store, then runs a Reconciler pass.
 */
class AlarmRepository(
    val store: AlarmStore,
    val library: SoundLibrary,
    private val scheduler: AlarmScheduling,
    val reconciler: Reconciler,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    sealed class Result {
        data object Done : Result()
        /** Another armed alarm rings at the same minute on a shared day. */
        data class Conflict(val other: MellowAlarm) : Result()
        data object LimitReached : Result()
        data object Invalid : Result()
        data class SaveFailed(val why: String) : Result()
    }

    val canAddAlarm: Boolean get() = AlarmRules.canAdd(store.current.alarms.size)

    suspend fun reconcile() = reconciler.run()

    /**
     * Saves a new or edited alarm. Saving arms it (state table: userOff → armed on save), unless
     * its sound is missing, in which case it stays blocked.
     */
    suspend fun save(draft: MellowAlarm): Result {
        if (!draft.isValid) return Result.Invalid
        val existing = store.current.alarm(draft.id)
        if (existing == null && !canAddAlarm) return Result.LimitReached
        val t = Timestamps.truncate(now())
        var a = draft.copy(
            label = draft.label?.trim()?.takeIf { it.isNotEmpty() },
            repeatDays = draft.repeatDays.toSortedSet().toList(),
            nextFireAt = null,
            updatedAt = t,
            createdAt = if (existing == null) t else draft.createdAt,
        )
        val reason = library.check(a.soundId, store.current.sounds).blockedReason
        a = if (reason != null) {
            a.copy(state = AlarmState.Blocked(reason), blockedSoundName = library.displayName(a.soundId, store.current.sounds) ?: a.soundId)
        } else {
            AlarmRules.conflict(a, store.current.alarms, now(), zone())?.let { return Result.Conflict(it) }
            a.copy(state = AlarmState.Armed, blockedSoundName = null)
        }
        val saved = a
        return commit { file ->
            val i = file.alarms.indexOfFirst { it.id == saved.id }
            file.copy(alarms = if (i >= 0) file.alarms.toMutableList().also { it[i] = saved } else file.alarms + saved)
        }
    }

    /** The switch on an alarm card. Turning on applies the same-minute rule. */
    suspend fun setArmed(id: UUID, on: Boolean): Result {
        val a = store.current.alarm(id) ?: return Result.Invalid
        val updated = if (on) {
            if (a.state != AlarmState.UserOff) return Result.Done
            AlarmRules.conflict(a, store.current.alarms, now(), zone())?.let { return Result.Conflict(it) }
            a.copy(state = AlarmState.Armed)
        } else {
            if (a.state != AlarmState.Armed) return Result.Done
            // Cancel before the store is saved (design: AlarmScheduler).
            runCatching { scheduler.cancel(id) }
            a.copy(state = AlarmState.UserOff)
        }.copy(nextFireAt = null, updatedAt = Timestamps.truncate(now()))
        return commit { file -> file.copy(alarms = file.alarms.map { if (it.id == id) updated else it }) }
    }

    /** "Sound available again. Turn alarm on?" → yes. */
    suspend fun turnOnAfterSoundBack(id: UUID): Result {
        val a = store.current.alarm(id) ?: return Result.Invalid
        if (a.state !is AlarmState.Blocked) return Result.Invalid
        AlarmRules.conflict(a, store.current.alarms, now(), zone())?.let { return Result.Conflict(it) }
        val updated = a.copy(state = AlarmState.Armed, blockedSoundName = null, updatedAt = Timestamps.truncate(now()))
        return commit { file -> file.copy(alarms = file.alarms.map { if (it.id == id) updated else it }) }
    }

    /** Cancels the OS alarm, then removes the alarm and saves. A failed cancel is retried. */
    suspend fun deleteAlarm(id: UUID): Result {
        runCatching { scheduler.cancel(id) }.onFailure { reconciler.cancelLater(id) }
        return commit { file -> file.copy(alarms = file.alarms.filterNot { it.id == id }) }
    }

    /**
     * The onboarding test alarm: the first whole minute at least 45 s away, so the user has time
     * to lock the phone. It is not in the store, so the Reconciler never cancels it.
     */
    fun scheduleTestAlarm(): Instant? {
        val soon = now().plusSeconds(45)
        val start = Instant.ofEpochSecond(soon.epochSecond / 60 * 60)
        val at = if (start < soon) start.plusSeconds(60) else start
        return runCatching { scheduler.schedule(TEST_ALARM_ID, at) }.map { at }.getOrNull()
    }

    private suspend fun commit(change: (AlarmStoreFile) -> AlarmStoreFile): Result {
        try {
            store.update(change)
        } catch (e: Exception) {
            return Result.SaveFailed(e.toString())
        }
        reconciler.run()
        return Result.Done
    }

    companion object {
        /** The onboarding test alarm's ID. `AlarmReceiver` lets it ring with the default sound. */
        val TEST_ALARM_ID: UUID = UUID.fromString("00000000-0000-4000-8000-000000000001")
    }
}
