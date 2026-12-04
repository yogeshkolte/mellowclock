import Foundation
import Observation

/// Keeps AlarmKit in step with the store (design: iOS app, Reconciler; file 31). Runs on launch,
/// on return to the foreground and after any change. Passes never overlap: a request during a
/// pass runs one more pass after it.
@MainActor
@Observable
final class Reconciler {
    /// What the alarm list shows after a pass.
    struct Status: Equatable {
        var authorization: AlarmAuthorization = .notDetermined
        /// False until a pass has asked AlarmKit, so the default above isn't mistaken for an answer.
        var authorizationKnown = false
        /// Armed alarms AlarmKit refused to schedule; retried on the next pass.
        var scheduleFailures: Set<UUID> = []
        /// Blocked alarms (absent or invalid) whose sound is available again.
        var soundBack: Set<UUID> = []
        /// Set when the store could not be read; nothing was scheduled or cancelled.
        var aborted: String?
    }

    private(set) var status = Status()
    private(set) var passCount = 0

    private let store: AlarmStore
    private let library: SoundLibrary
    private let scheduler: AlarmScheduling
    private let log: EventLog
    private let testAlarms: TestAlarmRegistry
    private let now: () -> Date
    private let zone: () -> TimeZone

    private var running = false
    private var pending = false

    init(store: AlarmStore, library: SoundLibrary, scheduler: AlarmScheduling, log: EventLog,
         testAlarms: TestAlarmRegistry, now: @escaping () -> Date = Date.init,
         zone: @escaping () -> TimeZone = { .current }) {
        self.store = store
        self.library = library
        self.scheduler = scheduler
        self.log = log
        self.testAlarms = testAlarms
        self.now = now
        self.zone = zone
    }

    /// Runs a pass, or asks the running pass to run once more.
    func run() async {
        if running {
            pending = true
            return
        }
        running = true
        defer { running = false }
        repeat {
            pending = false
            await pass()
            passCount += 1
        } while pending
    }

    private func pass() async {
        // 1. Load. A store that can't be read stops the pass before anything changes.
        do {
            try store.load()
        } catch {
            status.aborted = String(describing: error)
            log.record(.reconcileAborted, "\(error)")
            return
        }
        status.aborted = nil

        // 2. Authorization. Without it steps 3-5 still run, step 6 does not.
        let auth = await scheduler.authorization()
        status.authorization = auth
        status.authorizationKnown = true

        let t = now()
        let start = store.file
        var file = start
        var soundBack: Set<UUID> = []
        for i in file.alarms.indices {
            var a = file.alarms[i]
            // 3. One-time alarms that have rung turn off.
            if a.state == .armed, AlarmRules.isPast(a, now: t) {
                a.state = .userOff
                a.nextFireAt = nil
                a.updatedAt = Timestamp.truncated(t)
            }
            // 4-5. Check sounds; block armed alarms whose sound is missing or broken.
            switch a.state {
            case .armed:
                let availability = library.check(a.soundId, imported: file.sounds)
                if let reason = availability.blockedReason {
                    a.state = .blocked(reason)
                    a.blockedSoundName = library.displayName(a.soundId, imported: file.sounds) ?? a.soundId
                    a.nextFireAt = nil
                    a.updatedAt = Timestamp.truncated(t)
                    log.record(.blocked, alarmId: a.id, soundId: a.soundId, reason.rawValue)
                } else if case .unreadable(let why) = availability {
                    log.record(.soundCheck, alarmId: a.id, soundId: a.soundId, "unreadable: \(why)")
                }
            case .blocked(let reason) where reason != .deleted:
                if library.check(a.soundId, imported: file.sounds) == .available { soundBack.insert(a.id) }
            default:
                break
            }
            file.alarms[i] = a
        }
        status.soundBack = soundBack
        save(file, from: start)

        guard auth == .authorized else { return }

        // 6. Make AlarmKit match: cancel what isn't armed, schedule what's missing or out of date.
        let scheduled: [ScheduledAlarm]
        do { scheduled = try scheduler.scheduled() } catch {
            log.record(.scheduleFailed, "listing AlarmKit alarms failed: \(error)")
            return
        }
        let byId = Dictionary(scheduled.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let armed = Dictionary(store.file.alarms.filter { $0.state == .armed }.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let keepTest = testAlarms.activeIDs(now: t)

        for s in scheduled where armed[s.id] == nil && !keepTest.contains(s.id) {
            do {
                try scheduler.cancel(id: s.id)
                log.record(.cancelled, alarmId: s.id)
            } catch {
                // 7. Failed cancels are left for the next pass.
                log.record(.scheduleFailed, alarmId: s.id, "cancel failed: \(error)")
            }
        }

        var failures: Set<UUID> = []
        let beforeScheduling = store.file
        file = beforeScheduling
        for i in file.alarms.indices where file.alarms[i].state == .armed {
            var a = file.alarms[i]
            let existing = byId[a.id]
            let matches = existing.map { $0.hour == a.hour && $0.minute == a.minute && $0.repeatDays == a.repeatDays.sorted() } ?? false
            if existing != nil && !matches { try? scheduler.cancel(id: a.id) }
            if !matches {
                guard let sound = library.alarmKitSoundName(a.soundId, imported: file.sounds) else { continue }
                do {
                    try await scheduler.schedule(id: a.id, hour: a.hour, minute: a.minute, repeatDays: a.repeatDays,
                                                 title: a.displayLabel, soundName: sound)
                    log.record(.scheduled, alarmId: a.id, soundId: a.soundId,
                               String(format: "%02d:%02d %@", a.hour, a.minute, a.isRepeating ? a.repeatDays.map(\.rawValue).joined(separator: ",") : "once"))
                } catch {
                    failures.insert(a.id)
                    log.record(.scheduleFailed, alarmId: a.id, soundId: a.soundId, "\(error)")
                    continue
                }
            }
            // nextFireAt is when it rings next; repeating alarms move on after each ring.
            if !matches || a.nextFireAt == nil || a.nextFireAt! <= t {
                a.nextFireAt = AlarmRules.nextOccurrence(of: a, after: t, in: zone())
            }
            file.alarms[i] = a
        }
        status.scheduleFailures = failures
        save(file, from: beforeScheduling)
    }

    /// Saves what this pass worked out (`computed`, from the store as it was at `base`) without
    /// undoing anything saved meanwhile. The pass waits on AlarmKit, and while it waits the person
    /// can add, edit or delete an alarm; those changes are saved straight away, and `run()` then
    /// asks for another pass. An alarm changed since `base` keeps its newer version, and new
    /// alarms and deletions are kept too.
    private func save(_ computed: AlarmStoreFile, from base: AlarmStoreFile) {
        do { try store.update { $0 = Self.merge(live: $0, base: base, computed: computed) } } catch {
            log.record(.reconcileAborted, "save failed: \(error)")
        }
    }
}

extension Reconciler {
    nonisolated static func merge(live: AlarmStoreFile, base: AlarmStoreFile, computed: AlarmStoreFile) -> AlarmStoreFile {
        if live == base { return computed }
        let before = Dictionary(base.alarms.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let after = Dictionary(computed.alarms.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        var merged = live
        merged.alarms = live.alarms.map { a in before[a.id] == a ? (after[a.id] ?? a) : a }
        return merged
    }
}

/// The onboarding "Test in 1 minute" alarm is never stored, so the Reconciler must not cancel
/// it as a stranger. Its ID is remembered until a few minutes after it rings.
@MainActor
final class TestAlarmRegistry {
    private let defaults: UserDefaults
    private let key = "testAlarms"

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    func add(_ id: UUID, ringsAt: Date) {
        var all = defaults.dictionary(forKey: key) as? [String: Double] ?? [:]
        all[id.uuidString] = ringsAt.timeIntervalSince1970
        defaults.set(all, forKey: key)
    }

    func activeIDs(now: Date) -> Set<UUID> {
        let all = defaults.dictionary(forKey: key) as? [String: Double] ?? [:]
        let live = all.filter { $0.value + 600 > now.timeIntervalSince1970 }
        if live.count != all.count { defaults.set(live, forKey: key) }
        return Set(live.keys.compactMap(UUID.init(uuidString:)))
    }
}
