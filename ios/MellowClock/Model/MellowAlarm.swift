import Foundation

/// A day of the week, stored as `"mon"`…`"sun"` (design: Data model).
enum Weekday: String, CaseIterable, Codable, Sendable, Comparable {
    case mon, tue, wed, thu, fri, sat, sun

    /// `Calendar` numbering: Sunday = 1 … Saturday = 7.
    init(calendarWeekday n: Int) {
        self = [.sun, .mon, .tue, .wed, .thu, .fri, .sat][(n - 1) % 7]
    }

    var calendarWeekday: Int { [Weekday.sun, .mon, .tue, .wed, .thu, .fri, .sat].firstIndex(of: self)! + 1 }
    var index: Int { Weekday.allCases.firstIndex(of: self)! }
    static func < (a: Weekday, b: Weekday) -> Bool { a.index < b.index }

    var shortName: String { ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"][index] }
    var fullName: String { ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"][index] }
    var letter: String { ["M", "T", "W", "T", "F", "S", "S"][index] }
}

enum BlockedReason: String, Codable, Sendable {
    case absent, invalid, deleted
}

/// `armed`, `userOff` or `blocked(reason)`, stored as the flat `state` + `blockedReason` fields.
enum AlarmState: Equatable, Sendable {
    case armed
    case userOff
    case blocked(BlockedReason)

    var name: String {
        switch self {
        case .armed: "armed"
        case .userOff: "userOff"
        case .blocked: "blocked"
        }
    }

    var blockedReason: BlockedReason? {
        if case .blocked(let r) = self { return r }
        return nil
    }
}

/// One alarm. Named `MellowAlarm` to avoid `AlarmKit.Alarm`.
struct MellowAlarm: Identifiable, Equatable, Sendable {
    static let maxLabelLength = 40

    var id: UUID
    var hour: Int
    var minute: Int
    /// Sorted Monday first. Empty means one-time.
    var repeatDays: [Weekday]
    var label: String?
    var soundId: String
    var state: AlarmState
    var blockedSoundName: String?
    var nextFireAt: Date?
    var createdAt: Date
    var updatedAt: Date

    var isRepeating: Bool { !repeatDays.isEmpty }

    /// The label to show, or "Alarm" when there is none (PARITY.md).
    var displayLabel: String {
        if let label, !label.trimmingCharacters(in: .whitespaces).isEmpty { return label }
        return "Alarm"
    }

    var isValid: Bool {
        (0...23).contains(hour) && (0...59).contains(minute) && (label?.count ?? 0) <= Self.maxLabelLength
    }

    static func new(hour: Int, minute: Int, soundId: String, now: Date) -> MellowAlarm {
        let t = Timestamp.truncated(now)
        return MellowAlarm(id: UUID(), hour: hour, minute: minute, repeatDays: [], label: nil, soundId: soundId,
                           state: .userOff, blockedSoundName: nil, nextFireAt: nil, createdAt: t, updatedAt: t)
    }
}

/// An imported sound (v1.1). The store keeps the list so v1.0 reads and writes files that
/// v1.1 makes without losing anything.
struct ImportedSound: Identifiable, Equatable, Sendable {
    var id: UUID
    var displayName: String
    var fileName: String
    var durationMs: Int
    var createdAt: Date
}

/// The whole `alarms.json` file.
struct AlarmStoreFile: Equatable, Sendable {
    static let currentSchemaVersion = 1

    var schemaVersion: Int = AlarmStoreFile.currentSchemaVersion
    var alarms: [MellowAlarm] = []
    var sounds: [ImportedSound] = []

    static let empty = AlarmStoreFile()
}

/// Timestamps are `YYYY-MM-DDTHH:MM:SSZ` in UTC with no fractional seconds (PARITY.md).
enum Timestamp {
    static func format(_ d: Date) -> String {
        d.formatted(Date.ISO8601FormatStyle(timeZone: .gmt))
    }

    static func parse(_ s: String) -> Date? {
        try? Date.ISO8601FormatStyle(timeZone: .gmt).parse(s)
    }

    /// Drops fractional seconds so a date survives a save and load unchanged.
    static func truncated(_ d: Date) -> Date {
        Date(timeIntervalSince1970: floor(d.timeIntervalSince1970))
    }
}
