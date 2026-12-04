import Foundation
import Testing
@testable import MellowClock

@MainActor
struct SoundLibraryTests {
    @Test("The four availability states")
    func states() throws {
        let s = Sandbox()
        #expect(s.library.check("birds", imported: []) == .available)
        #expect(s.library.check("unknown", imported: []) == .absent)
        try FileManager.default.removeItem(at: s.bundledFile("ocean"))
        #expect(s.library.check("ocean", imported: []) == .absent)
        try Data().write(to: s.bundledFile("water"))
        #expect(s.library.check("water", imported: []) == .invalid)
        try Data(repeating: 7, count: 100).write(to: s.bundledFile("chimes"))
        #expect(s.library.check("chimes", imported: []) == .invalid)
        try FileManager.default.setAttributes([.posixPermissions: 0], ofItemAtPath: s.bundledFile("birds").path)
        defer { try? FileManager.default.setAttributes([.posixPermissions: 0o644], ofItemAtPath: s.bundledFile("birds").path) }
        if case .unreadable = s.library.check("birds", imported: []) {} else { Issue.record("expected unreadable") }
    }
}

@MainActor
struct ReconcilerTests {
    let now = T.utc("2026-11-30T15:00:00Z")

    private func reconciler(_ s: Sandbox) -> Reconciler {
        Reconciler(store: s.store, library: s.library, scheduler: s.scheduler, log: s.log,
                   testAlarms: TestAlarmRegistry(defaults: s.defaults), now: { now }, zone: { T.newYork })
    }

    private func seed(_ s: Sandbox, _ alarms: [MellowAlarm]) throws {
        try s.store.load()
        var f = AlarmStoreFile.empty
        f.alarms = alarms
        try s.store.replace(f)
    }

    @Test("Armed alarms are scheduled and get nextFireAt")
    func schedules() async throws {
        let s = Sandbox()
        let a = T.alarm(7, 0, days: [.mon])
        try seed(s, [a])
        await reconciler(s).run()
        #expect(s.scheduler.alarms[a.id]?.hour == 7)
        #expect(s.scheduler.soundNames[a.id] == "mellow_birds_v1.wav")
        #expect(s.store.alarm(a.id)?.nextFireAt == T.utc("2026-12-07T12:00:00Z"))
    }

    @Test("A one-time alarm that rang is turned off, not rescheduled")
    func pastOneTime() async throws {
        let s = Sandbox()
        let a = T.alarm(7, 0, next: T.utc("2026-11-30T12:00:00Z"))
        try seed(s, [a])
        await reconciler(s).run()
        #expect(s.store.alarm(a.id)?.state == .userOff)
        #expect(s.store.alarm(a.id)?.nextFireAt == nil)
        #expect(s.scheduler.scheduleCalls.isEmpty)
    }

    @Test("Saving a pass keeps alarms added, edited or deleted while it waited on AlarmKit")
    func mergeKeepsNewerChanges() {
        let a = T.alarm(7, 0), b = T.alarm(8, 0), c = T.alarm(9, 0)
        var base = AlarmStoreFile.empty
        base.alarms = [a, b]
        // The pass worked out nextFireAt for both.
        var computed = base
        computed.alarms = [a, b].map { var x = $0; x.nextFireAt = T.utc("2026-12-01T12:00:00Z"); return x }
        // Meanwhile the person edited a, deleted b and added c.
        var editedA = a
        editedA.hour = 6
        var live = base
        live.alarms = [editedA, c]
        let merged = Reconciler.merge(live: live, base: base, computed: computed)
        #expect(merged.alarms == [editedA, c])
        // Nothing changed meanwhile: the pass's result is saved as it is.
        #expect(Reconciler.merge(live: base, base: base, computed: computed) == computed)
        // Only c added: a and b take the pass's result.
        live.alarms = [a, b, c]
        #expect(Reconciler.merge(live: live, base: base, computed: computed).alarms == computed.alarms + [c])
    }

    @Test("A store that can't be read stops the pass before anything changes")
    func abort() async throws {
        let s = Sandbox()
        let stranger = UUID()
        s.scheduler.alarms[stranger] = ScheduledAlarm(id: stranger, hour: 1, minute: 0, repeatDays: [])
        try Data("garbage".utf8).write(to: s.store.url)
        let r = reconciler(s)
        await r.run()
        #expect(r.status.aborted != nil)
        #expect(s.scheduler.cancelCalls.isEmpty)
        #expect(s.scheduler.scheduleCalls.isEmpty)
        #expect(try Data(contentsOf: s.store.url) == Data("garbage".utf8))
    }

    @Test("Without authorization nothing is scheduled, but sounds are still checked")
    func noAuthorization() async throws {
        let s = Sandbox()
        s.scheduler.auth = .denied
        let a = T.alarm(7, 0, sound: "ocean")
        try seed(s, [a])
        try FileManager.default.removeItem(at: s.bundledFile("ocean"))
        let r = reconciler(s)
        await r.run()
        #expect(r.status.authorization == .denied)
        #expect(s.scheduler.scheduleCalls.isEmpty)
        #expect(s.store.alarm(a.id)?.state == .blocked(.absent))
    }

    @Test("A missing sound blocks the alarm and cancels its AlarmKit alarm")
    func blocks() async throws {
        let s = Sandbox()
        let a = T.alarm(7, 0, sound: "water")
        try seed(s, [a])
        let r = reconciler(s)
        await r.run()
        #expect(s.scheduler.alarms[a.id] != nil)
        try Data().write(to: s.bundledFile("water"))
        await r.run()
        let after = try #require(s.store.alarm(a.id))
        #expect(after.state == .blocked(.invalid))
        #expect(after.blockedSoundName == "Water")
        #expect(s.scheduler.alarms[a.id] == nil)
    }

    @Test("AlarmKit alarms not armed in the store are cancelled; the test alarm is kept")
    func cancelsStrangers() async throws {
        let s = Sandbox()
        let stranger = UUID(), test = UUID()
        s.scheduler.alarms[stranger] = ScheduledAlarm(id: stranger, hour: 1, minute: 0, repeatDays: [])
        s.scheduler.alarms[test] = ScheduledAlarm(id: test, hour: 10, minute: 1, repeatDays: [])
        TestAlarmRegistry(defaults: s.defaults).add(test, ringsAt: now.addingTimeInterval(60))
        let off = T.alarm(8, 0, state: .userOff)
        s.scheduler.alarms[off.id] = ScheduledAlarm(id: off.id, hour: 8, minute: 0, repeatDays: [])
        try seed(s, [off])
        await reconciler(s).run()
        #expect(s.scheduler.alarms[stranger] == nil)
        #expect(s.scheduler.alarms[off.id] == nil)
        #expect(s.scheduler.alarms[test] != nil)
    }

    @Test("A failed cancel is retried on the next pass")
    func failedCancel() async throws {
        let s = Sandbox()
        let stranger = UUID()
        s.scheduler.alarms[stranger] = ScheduledAlarm(id: stranger, hour: 1, minute: 0, repeatDays: [])
        s.scheduler.failCancel = [stranger]
        try seed(s, [])
        let r = reconciler(s)
        await r.run()
        #expect(s.scheduler.alarms[stranger] != nil)
        s.scheduler.failCancel = []
        await r.run()
        #expect(s.scheduler.alarms[stranger] == nil)
    }

    @Test("A schedule failure is shown and retried")
    func scheduleFailure() async throws {
        let s = Sandbox()
        let a = T.alarm(7, 0)
        try seed(s, [a])
        s.scheduler.failSchedule = [a.id]
        let r = reconciler(s)
        await r.run()
        #expect(r.status.scheduleFailures == [a.id])
        #expect(s.store.alarm(a.id)?.state == .armed)
        s.scheduler.failSchedule = []
        await r.run()
        #expect(r.status.scheduleFailures.isEmpty)
        #expect(s.scheduler.alarms[a.id] != nil)
    }

    @Test("An alarm whose time changed is rescheduled")
    func outOfDate() async throws {
        let s = Sandbox()
        let a = T.alarm(7, 0)
        s.scheduler.alarms[a.id] = ScheduledAlarm(id: a.id, hour: 6, minute: 0, repeatDays: [])
        try seed(s, [a])
        await reconciler(s).run()
        #expect(s.scheduler.alarms[a.id]?.hour == 7)
    }

    @Test("A blocked alarm whose sound is back raises the prompt; a deleted sound does not")
    func soundBack() async throws {
        let s = Sandbox()
        let back = T.alarm(7, 0, state: .blocked(.absent), sound: "birds")
        let deleted = T.alarm(8, 0, state: .blocked(.deleted), sound: "birds")
        try seed(s, [back, deleted])
        let r = reconciler(s)
        await r.run()
        #expect(r.status.soundBack == [back.id])
        #expect(s.scheduler.scheduleCalls.isEmpty)
    }

    @Test("A request during a pass runs one more pass")
    func noOverlap() async throws {
        let s = Sandbox()
        try seed(s, [T.alarm(7, 0)])
        let r = reconciler(s)
        async let first: Void = r.run()
        async let second: Void = r.run()
        _ = await (first, second)
        #expect(r.passCount >= 2)
    }
}

@MainActor
struct AppModelTests {
    let now = T.utc("2026-11-30T15:00:00Z")

    private func model(_ s: Sandbox) -> AppModel {
        AppModel(store: s.store, library: s.library, scheduler: s.scheduler, log: s.log,
                 testAlarms: TestAlarmRegistry(defaults: s.defaults), now: { now }, zone: { T.newYork })
    }

    @Test("Saving arms and schedules; a same-minute alarm is refused")
    func save() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        var a = MellowAlarm.new(hour: 7, minute: 0, soundId: "birds", now: now)
        a.repeatDays = [.mon, .tue]
        #expect(await m.save(a) == .done)
        #expect(s.store.alarm(a.id)?.state == .armed)
        #expect(s.scheduler.alarms[a.id] != nil)
        var b = MellowAlarm.new(hour: 7, minute: 0, soundId: "ocean", now: now)
        b.repeatDays = [.tue]
        #expect(await m.save(b) == .conflict(s.store.alarm(a.id)!))
        #expect(s.store.alarm(b.id) == nil)
    }

    @Test("Editing an alarm reschedules it with the new sound")
    func edit() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        var a = MellowAlarm.new(hour: 7, minute: 0, soundId: "birds", now: now)
        _ = await m.save(a)
        a.soundId = "chimes"
        _ = await m.save(a)
        #expect(s.scheduler.soundNames[a.id] == "mellow_chimes_v1.wav")
    }

    @Test("Switching off cancels; switching on applies the same-minute rule")
    func toggle() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        let a = MellowAlarm.new(hour: 7, minute: 0, soundId: "birds", now: now)
        _ = await m.save(a)
        #expect(await m.setArmed(a.id, on: false) == .done)
        #expect(s.store.alarm(a.id)?.state == .userOff)
        #expect(s.scheduler.alarms[a.id] == nil)
        let b = MellowAlarm.new(hour: 7, minute: 0, soundId: "ocean", now: now)
        _ = await m.save(b)
        if case .conflict = await m.setArmed(a.id, on: true) {} else { Issue.record("expected a conflict") }
    }

    @Test("Saving with a missing sound keeps the alarm blocked")
    func missingSound() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        try FileManager.default.removeItem(at: s.bundledFile("ocean"))
        let a = MellowAlarm.new(hour: 7, minute: 0, soundId: "ocean", now: now)
        _ = await m.save(a)
        #expect(s.store.alarm(a.id)?.state == .blocked(.absent))
        #expect(s.scheduler.alarms[a.id] == nil)
    }

    @Test("Deleting cancels before removing")
    func delete() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        let a = MellowAlarm.new(hour: 7, minute: 0, soundId: "birds", now: now)
        _ = await m.save(a)
        #expect(await m.deleteAlarm(a.id) == .done)
        #expect(s.store.alarm(a.id) == nil)
        #expect(s.scheduler.alarms[a.id] == nil)
    }

    @Test("The limit is 50 alarms")
    func limit() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        var f = AlarmStoreFile.empty
        f.alarms = (0..<50).map { T.alarm($0 % 24, $0 / 24, state: .userOff) }
        try s.store.replace(f)
        #expect(await m.save(MellowAlarm.new(hour: 5, minute: 5, soundId: "birds", now: now)) == .limitReached)
    }

    @Test("The test alarm is scheduled but never stored")
    func testAlarm() async throws {
        let s = Sandbox()
        let m = model(s)
        await m.reconcile()
        let at = try #require(await m.scheduleTestAlarm())
        #expect(at > now)
        #expect(s.store.alarms.isEmpty)
        #expect(s.scheduler.alarms.count == 1)
        await m.reconcile()
        #expect(s.scheduler.alarms.count == 1)
    }
}
