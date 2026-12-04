import Foundation
@testable import MellowClock

/// A scheduler that records calls instead of talking to AlarmKit.
final class FakeScheduler: AlarmScheduling, @unchecked Sendable {
    var auth: AlarmAuthorization = .authorized
    var alarms: [UUID: ScheduledAlarm] = [:]
    var failSchedule: Set<UUID> = []
    var failCancel: Set<UUID> = []
    var failListing = false
    private(set) var scheduleCalls: [UUID] = []
    private(set) var cancelCalls: [UUID] = []
    private(set) var soundNames: [UUID: String] = [:]

    struct Refused: Error {}

    func authorization() async -> AlarmAuthorization { auth }
    func requestAuthorization() async -> AlarmAuthorization { auth }

    func schedule(id: UUID, hour: Int, minute: Int, repeatDays: [Weekday], title: String, soundName: String) async throws {
        scheduleCalls.append(id)
        if failSchedule.contains(id) { throw Refused() }
        alarms[id] = ScheduledAlarm(id: id, hour: hour, minute: minute, repeatDays: repeatDays.sorted())
        soundNames[id] = soundName
    }

    func cancel(id: UUID) throws {
        cancelCalls.append(id)
        if failCancel.contains(id) { throw Refused() }
        alarms[id] = nil
    }

    func scheduled() throws -> [ScheduledAlarm] {
        if failListing { throw Refused() }
        return Array(alarms.values)
    }
}

/// A temporary folder with a store, an event log and a sound library whose bundled files are
/// real WAV files written by the test.
@MainActor
struct Sandbox {
    let dir: URL
    let store: AlarmStore
    let log: EventLog
    let library: SoundLibrary
    let scheduler = FakeScheduler()
    let defaults: UserDefaults

    init() {
        dir = FileManager.default.temporaryDirectory.appending(path: "mellow-\(UUID().uuidString)")
        let bundleDir = dir.appending(path: "bundle"), importedDir = dir.appending(path: "Sounds")
        try! FileManager.default.createDirectory(at: bundleDir, withIntermediateDirectories: true)
        try! FileManager.default.createDirectory(at: importedDir, withIntermediateDirectories: true)
        let ids = ["birds", "ocean", "water", "chimes", "guitar"]
        let bundled = ids.map { BundledSound(id: $0, displayName: $0.capitalized, subtitle: "", iosIcon: "music.note", iosFile: "mellow_\($0)_v1.wav", licence: "test", source: "test") }
        for b in bundled { try! Sandbox.wav().write(to: bundleDir.appending(path: b.iosFile)) }
        library = SoundLibrary(bundled: bundled, bundleDir: bundleDir, importedDir: importedDir)
        store = AlarmStore(url: dir.appending(path: "alarms.json"))
        log = EventLog(url: dir.appending(path: "events.jsonl"))
        defaults = UserDefaults(suiteName: "mellow-tests-\(UUID().uuidString)")!
    }

    func bundledFile(_ id: String) -> URL { library.bundleDir.appending(path: "mellow_\(id)_v1.wav") }

    /// A tiny valid 16-bit mono WAV.
    static func wav(samples: Int = 100) -> Data {
        var d = Data()
        func u32(_ v: Int) { withUnsafeBytes(of: UInt32(v).littleEndian) { d.append(contentsOf: $0) } }
        func u16(_ v: Int) { withUnsafeBytes(of: UInt16(v).littleEndian) { d.append(contentsOf: $0) } }
        d.append(contentsOf: Array("RIFF".utf8)); u32(36 + samples * 2); d.append(contentsOf: Array("WAVE".utf8))
        d.append(contentsOf: Array("fmt ".utf8)); u32(16); u16(1); u16(1); u32(24000); u32(48000); u16(2); u16(16)
        d.append(contentsOf: Array("data".utf8)); u32(samples * 2); d.append(Data(count: samples * 2))
        return d
    }
}

/// Fixed instants for tests.
enum T {
    static func utc(_ s: String) -> Date { Timestamp.parse(s)! }
    static let newYork = TimeZone(identifier: "America/New_York")!
    static let london = TimeZone(identifier: "Europe/London")!
    static let sydney = TimeZone(identifier: "Australia/Sydney")!

    static func alarm(_ hour: Int, _ minute: Int, days: [Weekday] = [], state: AlarmState = .armed,
                      sound: String = "birds", next: Date? = nil) -> MellowAlarm {
        let t = utc("2026-11-01T00:00:00Z")
        return MellowAlarm(id: UUID(), hour: hour, minute: minute, repeatDays: days, label: nil, soundId: sound,
                           state: state, blockedSoundName: state.blockedReason == nil ? nil : "Gone", nextFireAt: next,
                           createdAt: t, updatedAt: t)
    }
}
