import ActivityKit
import AlarmKit
import Foundation
import SwiftUI

enum AlarmAuthorization: Equatable, Sendable {
    case notDetermined, denied, authorized
}

/// What AlarmKit has scheduled for one alarm: enough to see whether it still matches the store.
struct ScheduledAlarm: Equatable, Sendable {
    var id: UUID
    var hour: Int?
    var minute: Int?
    var repeatDays: [Weekday]
}

/// What the app needs from AlarmKit, behind a protocol so tests can use a fake (design file 30).
protocol AlarmScheduling: Sendable {
    func authorization() async -> AlarmAuthorization
    func requestAuthorization() async -> AlarmAuthorization
    /// Schedules one alarm at its hour and minute with a relative schedule: no recurrence for a
    /// one-time alarm, weekly on its days for a repeating one.
    func schedule(id: UUID, hour: Int, minute: Int, repeatDays: [Weekday], title: String, soundName: String) async throws
    func cancel(id: UUID) throws
    func scheduled() throws -> [ScheduledAlarm]
}

/// No fields: MellowClock keeps everything it needs in its own store.
struct MellowAlarmMetadata: AlarmMetadata {}

/// The AlarmKit adapter. `AlarmManager` is not `Sendable`, so each call reads
/// `AlarmManager.shared` itself instead of storing it.
struct AlarmKitScheduler: AlarmScheduling {
    func authorization() async -> AlarmAuthorization { Self.map(AlarmManager.shared.authorizationState) }

    func requestAuthorization() async -> AlarmAuthorization {
        do { return Self.map(try await AlarmManager.shared.requestAuthorization()) } catch { return .denied }
    }

    func schedule(id: UUID, hour: Int, minute: Int, repeatDays: [Weekday], title: String, soundName: String) async throws {
        let recurrence: Alarm.Schedule.Relative.Recurrence =
            repeatDays.isEmpty ? .never : .weekly(repeatDays.map(Self.localeWeekday))
        let schedule = Alarm.Schedule.relative(.init(time: .init(hour: hour, minute: minute), repeats: recurrence))
        // iOS 26.1 alert: title only. The system draws the Stop button; no secondary button,
        // so there is no snooze. AlarmKit has no auto-stop or vibration option (Spike 0, Q3).
        let alert = AlarmPresentation.Alert(title: LocalizedStringResource(stringLiteral: title))
        let attributes = AlarmAttributes<MellowAlarmMetadata>(
            presentation: AlarmPresentation(alert: alert), tintColor: Color(red: 0xb9 / 255, green: 0xc3 / 255, blue: 1))
        let config = AlarmManager.AlarmConfiguration<MellowAlarmMetadata>.alarm(
            schedule: schedule, attributes: attributes, sound: .named(soundName))
        _ = try await AlarmManager.shared.schedule(id: id, configuration: config)
    }

    func cancel(id: UUID) throws { try AlarmManager.shared.cancel(id: id) }

    func scheduled() throws -> [ScheduledAlarm] {
        try AlarmManager.shared.alarms.map { a in
            var s = ScheduledAlarm(id: a.id, hour: nil, minute: nil, repeatDays: [])
            if case .relative(let r)? = a.schedule {
                s.hour = r.time.hour
                s.minute = r.time.minute
                if case .weekly(let days) = r.repeats { s.repeatDays = days.map(Self.weekday).sorted() }
            }
            return s
        }
    }

    private static func map(_ s: AlarmManager.AuthorizationState) -> AlarmAuthorization {
        switch s {
        case .authorized: .authorized
        case .denied: .denied
        case .notDetermined: .notDetermined
        @unknown default: .denied
        }
    }

    private static func localeWeekday(_ d: Weekday) -> Locale.Weekday {
        [.monday, .tuesday, .wednesday, .thursday, .friday, .saturday, .sunday][d.index]
    }

    private static func weekday(_ d: Locale.Weekday) -> Weekday {
        let all: [Locale.Weekday] = [.monday, .tuesday, .wednesday, .thursday, .friday, .saturday, .sunday]
        return Weekday.allCases[all.firstIndex(of: d) ?? 0]
    }
}

#if DEBUG
/// Debug builds only: a stand-in for AlarmKit that says alarms are allowed and keeps scheduled
/// alarms in memory. The simulator can't grant AlarmKit permission, so App Store screenshots are
/// taken with this. Turn it on with the launch argument `-MellowScreenshots YES`.
final class ScreenshotScheduler: AlarmScheduling, @unchecked Sendable {
    private let lock = NSLock()
    private var alarms: [UUID: ScheduledAlarm] = [:]

    func authorization() async -> AlarmAuthorization { .authorized }
    func requestAuthorization() async -> AlarmAuthorization { .authorized }

    func schedule(id: UUID, hour: Int, minute: Int, repeatDays: [Weekday], title: String, soundName: String) async throws {
        lock.withLock { alarms[id] = ScheduledAlarm(id: id, hour: hour, minute: minute, repeatDays: repeatDays.sorted()) }
    }

    func cancel(id: UUID) throws { _ = lock.withLock { alarms.removeValue(forKey: id) } }

    func scheduled() throws -> [ScheduledAlarm] { lock.withLock { Array(alarms.values) } }
}
#endif
