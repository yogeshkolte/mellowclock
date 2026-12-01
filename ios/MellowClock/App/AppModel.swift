import Foundation
import Observation

/// Owns the store, sound library, scheduler, Reconciler and event log, and runs the user's
/// actions (design file 24). Every change saves the store, then runs a Reconciler pass.
@MainActor
@Observable
final class AppModel {
    enum ActionResult: Equatable {
        case done
        /// Another armed alarm rings at the same minute on a shared day.
        case conflict(MellowAlarm)
        /// 50 alarms already.
        case limitReached
        case invalid
        case saveFailed(String)
    }

    let store: AlarmStore
    let library: SoundLibrary
    let scheduler: AlarmScheduling
    let log: EventLog
    let reconciler: Reconciler
    let testAlarms: TestAlarmRegistry
    private let now: () -> Date
    private let zone: () -> TimeZone

    init(store: AlarmStore, library: SoundLibrary, scheduler: AlarmScheduling, log: EventLog,
         testAlarms: TestAlarmRegistry = TestAlarmRegistry(),
         now: @escaping () -> Date = Date.init, zone: @escaping () -> TimeZone = { .current }) {
        self.store = store
        self.library = library
        self.scheduler = scheduler
        self.log = log
        self.testAlarms = testAlarms
        self.now = now
        self.zone = zone
        reconciler = Reconciler(store: store, library: library, scheduler: scheduler, log: log,
                                testAlarms: testAlarms, now: now, zone: zone)
    }

    static func live() -> AppModel {
        #if DEBUG
        let scheduler: AlarmScheduling = UserDefaults.standard.bool(forKey: "MellowScreenshots")
            ? ScreenshotScheduler() : AlarmKitScheduler()
        #else
        let scheduler: AlarmScheduling = AlarmKitScheduler()
        #endif
        return AppModel(store: AlarmStore(url: AlarmStore.defaultURL()), library: .main(),
                        scheduler: scheduler, log: EventLog(url: EventLog.defaultURL()))
    }

    var alarms: [MellowAlarm] { store.alarms }
    var canAddAlarm: Bool { AlarmRules.canAdd(count: store.alarms.count) }

    func reconcile() async { await reconciler.run() }

    // MARK: Actions

    /// Saves a new or edited alarm. Saving arms it (state table: userOff → armed on save),
    /// unless its sound is missing, in which case it stays blocked.
    func save(_ draft: MellowAlarm) async -> ActionResult {
        guard draft.isValid else { return .invalid }
        let existing = store.alarm(draft.id)
        if existing == nil, !canAddAlarm { return .limitReached }
        var a = draft
        a.label = a.label?.trimmingCharacters(in: .whitespaces)
        if a.label?.isEmpty == true { a.label = nil }
        a.repeatDays = Array(Set(a.repeatDays)).sorted()

        if let reason = library.check(a.soundId, imported: store.file.sounds).blockedReason {
            a.state = .blocked(reason)
            a.blockedSoundName = library.displayName(a.soundId, imported: store.file.sounds) ?? a.soundId
        } else {
            if let c = AlarmRules.conflict(for: a, among: store.alarms, now: now(), in: zone()) { return .conflict(c) }
            a.state = .armed
            a.blockedSoundName = nil
        }
        a.nextFireAt = nil
        a.updatedAt = Timestamp.truncated(now())
        if existing == nil { a.createdAt = a.updatedAt }
        // An edited alarm is cancelled so the Reconciler schedules it again with the new
        // time, sound and label.
        if existing != nil { cancelQuietly(a.id) }
        return await commit { file in
            if let i = file.alarms.firstIndex(where: { $0.id == a.id }) { file.alarms[i] = a } else { file.alarms.append(a) }
        }
    }

    /// The switch on an alarm card. Turning on applies the same-minute rule.
    func setArmed(_ id: UUID, on: Bool) async -> ActionResult {
        guard var a = store.alarm(id) else { return .invalid }
        if on {
            guard a.state == .userOff else { return .done }
            if let c = AlarmRules.conflict(for: a, among: store.alarms, now: now(), in: zone()) { return .conflict(c) }
            a.state = .armed
        } else {
            guard a.state == .armed else { return .done }
            cancelQuietly(id)
            a.state = .userOff
        }
        a.nextFireAt = nil
        a.updatedAt = Timestamp.truncated(now())
        let updated = a
        return await commit { file in
            if let i = file.alarms.firstIndex(where: { $0.id == id }) { file.alarms[i] = updated }
        }
    }

    /// "Sound available again. Turn alarm on?" → yes.
    func turnOnAfterSoundBack(_ id: UUID) async -> ActionResult {
        guard var a = store.alarm(id), case .blocked = a.state else { return .invalid }
        if let c = AlarmRules.conflict(for: a, among: store.alarms, now: now(), in: zone()) { return .conflict(c) }
        a.state = .armed
        a.blockedSoundName = nil
        a.updatedAt = Timestamp.truncated(now())
        let updated = a
        return await commit { file in
            if let i = file.alarms.firstIndex(where: { $0.id == id }) { file.alarms[i] = updated }
        }
    }

    /// Cancels the AlarmKit alarm first, then removes the alarm from the store.
    func deleteAlarm(_ id: UUID) async -> ActionResult {
        cancelQuietly(id)
        return await commit { file in file.alarms.removeAll { $0.id == id } }
    }

    /// Onboarding "Test in 1 minute": a temporary AlarmKit alarm that is never stored and does
    /// not count toward the limit or the same-minute rule.
    func scheduleTestAlarm(soundId: String = SoundLibrary.defaultSoundId) async -> Date? {
        let t = now()
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = zone()
        // The first whole minute at least 45 s away, so the user has time to lock the phone.
        let soon = t.addingTimeInterval(45)
        let start = cal.dateInterval(of: .minute, for: soon)!.start
        let at = start < soon ? start.addingTimeInterval(60) : start
        let c = cal.dateComponents([.hour, .minute], from: at)
        guard let sound = library.alarmKitSoundName(soundId, imported: store.file.sounds) else { return nil }
        let id = UUID()
        testAlarms.add(id, ringsAt: at)
        do {
            try await scheduler.schedule(id: id, hour: c.hour!, minute: c.minute!, repeatDays: [], title: "Test alarm", soundName: sound)
            log.record(.scheduled, alarmId: id, soundId: soundId, "test alarm")
            return at
        } catch {
            log.record(.scheduleFailed, alarmId: id, soundId: soundId, "test alarm: \(error)")
            return nil
        }
    }

    func requestAuthorization() async -> AlarmAuthorization {
        let r = await scheduler.requestAuthorization()
        await reconcile()
        return r
    }

    // MARK: Helpers

    private func commit(_ change: (inout AlarmStoreFile) -> Void) async -> ActionResult {
        do { try store.update(change) } catch { return .saveFailed(String(describing: error)) }
        await reconcile()
        return .done
    }

    private func cancelQuietly(_ id: UUID) {
        do { try scheduler.cancel(id: id) } catch {
            // Not scheduled, or AlarmKit refused: the Reconciler cancels anything not armed.
        }
    }
}
