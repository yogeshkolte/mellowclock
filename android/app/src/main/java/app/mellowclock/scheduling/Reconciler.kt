package app.mellowclock.scheduling

import app.mellowclock.diagnostics.EventLog
import app.mellowclock.model.AlarmRules
import app.mellowclock.model.AlarmState
import app.mellowclock.model.AlarmStoreFile
import app.mellowclock.model.MellowAlarm
import app.mellowclock.model.Timestamps
import app.mellowclock.sounds.SoundAvailability
import app.mellowclock.sounds.SoundLibrary
import app.mellowclock.storage.AlarmStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the OS alarms in step with the store (design file 54). Same steps as iOS, except that
 * Android can't list its alarms: step 6 re-sets every armed alarm (which replaces it) and
 * cancels every alarm that is not armed. Passes never overlap; a request during a pass runs one
 * more pass after it.
 */
class Reconciler(
    private val store: AlarmStore,
    private val library: SoundLibrary,
    private val scheduler: AlarmScheduling,
    private val log: EventLog,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** Called for each alarm this pass blocks, to post the blocked-alarm notification. */
    private val onBlocked: (MellowAlarm) -> Unit = {},
) {
    data class Status(
        val scheduleFailures: Set<UUID> = emptySet(),
        /** Blocked alarms (absent or invalid) whose sound is available again. */
        val soundBack: Set<UUID> = emptySet(),
        /** Set when the store could not be read; nothing was scheduled or cancelled. */
        val aborted: String? = null,
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    /** IDs of alarms deleted from the store whose OS alarm still needs cancelling. */
    private val pendingCancels = mutableSetOf<UUID>()

    private val mutex = Mutex()
    private val pending = AtomicBoolean(false)
    var passCount = 0
        private set

    fun cancelLater(id: UUID) = synchronized(pendingCancels) { pendingCancels += id }

    /**
     * Requests a pass and waits for one that started after the request. Requests made while a
     * pass runs share the next pass, so passes never overlap and none is lost.
     */
    suspend fun run() {
        pending.set(true)
        mutex.withLock {
            if (pending.getAndSet(false)) {
                pass()
                passCount++
            }
        }
    }

    private fun pass() {
        // 1. Load. A store that can't be read stops the pass before anything changes.
        try {
            store.load()
        } catch (e: AlarmStore.LoadException) {
            _status.value = _status.value.copy(aborted = e.message ?: e.toString())
            log.record(EventLog.Type.RECONCILE_ABORTED, detail = e.toString())
            return
        }

        // 2. Authorization: USE_EXACT_ALARM is granted at install, so there is nothing to check.
        val t = now()
        val soundBack = mutableSetOf<UUID>()
        var file = store.current
        file = file.copy(alarms = file.alarms.map { original ->
            var a = original
            // 3. One-time alarms that have rung turn off.
            if (a.state == AlarmState.Armed && AlarmRules.isPast(a, t)) {
                a = a.copy(state = AlarmState.UserOff, nextFireAt = null, updatedAt = Timestamps.truncate(t))
            }
            // 4-5. Check sounds; block armed alarms whose sound is missing or broken.
            val state = a.state
            if (state == AlarmState.Armed) {
                val availability = library.check(a.soundId, file.sounds)
                val reason = availability.blockedReason
                if (reason != null) {
                    a = a.copy(state = AlarmState.Blocked(reason), nextFireAt = null, updatedAt = Timestamps.truncate(t),
                        blockedSoundName = library.displayName(a.soundId, file.sounds) ?: a.soundId)
                    log.record(EventLog.Type.BLOCKED, a.id, a.soundId, reason.code)
                    runCatching { onBlocked(a) }
                } else if (availability is SoundAvailability.Unreadable) {
                    log.record(EventLog.Type.SOUND_CHECK, a.id, a.soundId, "unreadable: ${availability.why}")
                }
            } else if (state is AlarmState.Blocked && state.reason != app.mellowclock.model.BlockedReason.DELETED) {
                if (library.check(a.soundId, file.sounds) == SoundAvailability.Available) soundBack += a.id
            }
            a
        })
        save(file)

        // 6. Make AlarmManager match: re-set every armed alarm, cancel every other one.
        val failures = mutableSetOf<UUID>()
        val deleted = synchronized(pendingCancels) { pendingCancels.toSet() }
        for (id in deleted) {
            if (file.alarm(id) != null) continue
            runCatching { scheduler.cancel(id) }
                .onSuccess { synchronized(pendingCancels) { pendingCancels -= id } }
        }
        file = file.copy(alarms = file.alarms.map { a ->
            if (a.state != AlarmState.Armed) {
                // 7. A failed cancel is retried on the next pass.
                runCatching { scheduler.cancel(a.id) }
                    .onFailure { log.record(EventLog.Type.SCHEDULE_FAILED, a.id, detail = "cancel failed: $it") }
                return@map a
            }
            val next = AlarmRules.nextOccurrence(a, t, zone())
            try {
                scheduler.schedule(a.id, next)
                if (a.nextFireAt != next) log.record(EventLog.Type.SCHEDULED, a.id, a.soundId, Timestamps.format(next))
                a.copy(nextFireAt = next)
            } catch (e: Exception) {
                failures += a.id
                log.record(EventLog.Type.SCHEDULE_FAILED, a.id, a.soundId, e.toString())
                a
            }
        })
        save(file)
        _status.value = Status(scheduleFailures = failures, soundBack = soundBack)
    }

    private fun save(file: AlarmStoreFile) {
        try {
            store.update { file }
        } catch (e: Exception) {
            log.record(EventLog.Type.RECONCILE_ABORTED, detail = "save failed: $e")
        }
    }
}
