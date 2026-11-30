import AlarmKit
import Foundation
import SwiftUI

struct SpikeMetadata: AlarmMetadata {}

/// Where AlarmKit is told to find the sound.
enum SoundLocation: String, CaseIterable, Identifiable {
    case bundleRoot = "Bundle root"
    case librarySounds = "Library/Sounds"
    var id: String { rawValue }
}

/// What the spike does to the Library/Sounds copy before the alarm fires (Q2).
enum FileDamage: String, CaseIterable, Identifiable {
    case delete = "Delete"
    case empty = "Make empty (0 bytes)"
    case corrupt = "Corrupt (garbage bytes)"
    case replace = "Replace with fade_29s"
    var id: String { rawValue }
}

enum Protection: String, CaseIterable, Identifiable {
    case none = "none"
    case untilFirstAuth = "completeUntilFirstUserAuthentication"
    var id: String { rawValue }
    var value: FileProtectionType { self == .none ? .none : .completeUntilFirstUserAuthentication }
}

@MainActor
@Observable
final class SpikeModel {
    var authorization = "unknown"
    var alarms: [Alarm] = []
    var log: [String] = []
    var lastAction = ""
    let soundNames: [String]

    private let manager = AlarmManager.shared
    private let fm = FileManager.default

    var librarySounds: URL {
        fm.urls(for: .libraryDirectory, in: .userDomainMask)[0].appending(path: "Sounds", directoryHint: .isDirectory)
    }
    private var logURL: URL {
        fm.urls(for: .documentDirectory, in: .userDomainMask)[0].appending(path: "spike_log.txt")
    }

    init() {
        let urls = (Bundle.main.urls(forResourcesWithExtension: "wav", subdirectory: nil) ?? [])
            + (Bundle.main.urls(forResourcesWithExtension: "caf", subdirectory: nil) ?? [])
        soundNames = urls.map(\.lastPathComponent).filter { $0.hasPrefix("fade_") }.sorted()
        if let old = try? String(contentsOf: logURL, encoding: .utf8) {
            log = old.split(separator: "\n").map(String.init).suffix(300)
        }
        record("launch: iOS \(UIDevice.current.systemVersion), \(UIDevice.current.model), tz \(TimeZone.current.identifier)")
        logAPIFacts()
        copySoundsIfMissing()
        refresh()
        Task { await watchAlarms() }
    }

    // MARK: Log

    func record(_ line: String) {
        let stamp = Date().formatted(.iso8601.time(includingFractionalSeconds: true).timeZone(separator: .omitted))
        let entry = "\(Date().formatted(date: .numeric, time: .omitted)) \(stamp) \(line)"
        log.append(entry)
        if let h = try? FileHandle(forWritingTo: logURL) {
            h.seekToEndOfFile()
            h.write(Data((entry + "\n").utf8))
            try? h.close()
        } else {
            try? Data((entry + "\n").utf8).write(to: logURL)
        }
    }

    func clearLog() {
        log = []
        try? fm.removeItem(at: logURL)
        record("log cleared")
    }

    var logFile: URL { logURL }

    /// Q3: records what the SDK offers. Checked against the iOS 27.2 SDK interface:
    /// AlarmConfiguration has no auto-stop duration and no vibration option; on 26.1+
    /// the Stop button is drawn by the system (stopButton is deprecated).
    private func logAPIFacts() {
        record("Q3 API: AlarmConfiguration(countdownDuration:schedule:attributes:stopIntent:secondaryIntent:sound:) - no auto-stop, no vibration parameter")
        record("Q3 API: Alert(title:secondaryButton:secondaryButtonBehavior:) on 26.1+, system Stop button")
    }

    // MARK: Authorization and listing

    func requestAuthorization() async {
        do {
            let state = try await manager.requestAuthorization()
            authorization = "\(state)"
            record("authorization: \(state)")
        } catch {
            record("authorization error: \(error)")
        }
    }

    func refresh() {
        authorization = "\(manager.authorizationState)"
        do {
            alarms = try manager.alarms
        } catch {
            record("alarms error: \(error)")
        }
    }

    private func watchAlarms() async {
        var last: [UUID: Alarm.State] = [:]
        for await list in manager.alarmUpdates {
            alarms = list
            let now = Dictionary(uniqueKeysWithValues: list.map { ($0.id, $0.state) })
            for (id, state) in now where last[id] != state {
                record("alarm \(id.uuidString.prefix(8)) -> \(state)")
            }
            for id in last.keys where now[id] == nil {
                record("alarm \(id.uuidString.prefix(8)) -> gone (stopped or cancelled)")
            }
            last = now
        }
    }

    // MARK: Files

    func copySoundsIfMissing() {
        try? fm.createDirectory(at: librarySounds, withIntermediateDirectories: true)
        for name in soundNames {
            let dst = librarySounds.appending(path: "lib_" + name)
            if !fm.fileExists(atPath: dst.path), let src = Bundle.main.url(forResource: name, withExtension: nil) {
                try? fm.copyItem(at: src, to: dst)
            }
        }
    }

    func resetLibrarySounds() {
        try? fm.removeItem(at: librarySounds)
        copySoundsIfMissing()
        record("Library/Sounds copies reset")
    }

    func damage(_ name: String, _ how: FileDamage) {
        let url = librarySounds.appending(path: "lib_" + name)
        do {
            switch how {
            case .delete:
                try fm.removeItem(at: url)
            case .empty:
                try Data().write(to: url)
            case .corrupt:
                var bytes = [UInt8](repeating: 0, count: 64_000)
                for i in bytes.indices { bytes[i] = UInt8.random(in: 0...255) }
                try Data(bytes).write(to: url)
            case .replace:
                try? fm.removeItem(at: url)
                let src = Bundle.main.url(forResource: "fade_29s.wav", withExtension: nil)!
                try fm.copyItem(at: src, to: url)
            }
            record("Q2: \(how.rawValue) -> Library/Sounds/lib_\(name)")
        } catch {
            record("Q2: \(how.rawValue) failed: \(error)")
        }
    }

    func setProtection(_ p: Protection) {
        var done = 0
        for name in soundNames {
            let url = librarySounds.appending(path: "lib_" + name)
            do {
                try fm.setAttributes([.protectionKey: p.value], ofItemAtPath: url.path)
                done += 1
            } catch {
                record("Q4: protection on \(name) failed: \(error)")
            }
        }
        record("Q4: set protection \(p.rawValue) on \(done) Library/Sounds files")
    }

    // MARK: Scheduling

    /// The first whole minute at least `lead` seconds away (so it rings lead to lead + 60 s
    /// after the tap), as hour and minute in the current time zone.
    func nextMinute(lead: TimeInterval = 30) -> (Date, Int, Int) {
        let cal = Calendar.current
        let soon = Date().addingTimeInterval(lead)
        let floored = cal.dateInterval(of: .minute, for: soon)?.start ?? soon
        let d = floored < soon ? floored.addingTimeInterval(60) : floored
        let c = cal.dateComponents([.hour, .minute], from: d)
        return (d, c.hour ?? 0, c.minute ?? 0)
    }

    func schedule(sound: String, location: SoundLocation, hour: Int, minute: Int, weekly: Bool, expected: Date?) async {
        // AlarmKit looks a sound up by file name only. Library/Sounds copies carry a
        // "lib_" prefix so they exist nowhere else: a lib_ name can only come from there.
        let soundName = location == .bundleRoot ? sound : "lib_" + sound
        let title: LocalizedStringResource = "Spike \(sound)"
        let attributes = AlarmAttributes<SpikeMetadata>(
            presentation: AlarmPresentation(alert: .init(title: title)),
            tintColor: .indigo)
        let repeats: Alarm.Schedule.Relative.Recurrence = weekly ? .weekly(Locale.Weekday.allCases) : .never
        let schedule = Alarm.Schedule.relative(.init(time: .init(hour: hour, minute: minute), repeats: repeats))
        let config = AlarmManager.AlarmConfiguration<SpikeMetadata>.alarm(
            schedule: schedule, attributes: attributes, sound: .named(soundName))
        let id = UUID()
        do {
            _ = try await manager.schedule(id: id, configuration: config)
            let exp = expected.map { " expected \($0.formatted(date: .abbreviated, time: .standard))" } ?? ""
            lastAction = "Set for \(String(format: "%02d:%02d", hour, minute))" + (expected.map { " (in \(Int($0.timeIntervalSinceNow)) s)" } ?? "") + ". Lock the phone and wait."
            record("scheduled \(id.uuidString.prefix(8)) \(String(format: "%02d:%02d", hour, minute)) \(weekly ? "weekly" : "once") sound=\(soundName) from \(location.rawValue)\(exp) tz \(TimeZone.current.identifier)")
        } catch {
            record("schedule failed: \(error)")
            lastAction = "Could not schedule: \(error)"
        }
        refresh()
    }

    func cancelAll() {
        for a in alarms {
            do { try manager.cancel(id: a.id) } catch { record("cancel \(a.id.uuidString.prefix(8)) failed: \(error)") }
        }
        record("cancel all (\(alarms.count))")
        refresh()
    }

    func describe(_ a: Alarm) -> String {
        var s = "\(a.id.uuidString.prefix(8)) \(a.state)"
        if case .relative(let r)? = a.schedule {
            s += String(format: " %02d:%02d", r.time.hour, r.time.minute) + " \(r.repeats == .never ? "once" : "weekly")"
        }
        return s
    }
}

extension Locale.Weekday {
    static var allCases: [Locale.Weekday] { [.sunday, .monday, .tuesday, .wednesday, .thursday, .friday, .saturday] }
}
