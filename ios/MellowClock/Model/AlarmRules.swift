import Foundation

/// The alarm rules shared with Android (design: Alarm rules; PAR-09).
enum AlarmRules {
    static let maxAlarms = 50

    /// The next time the alarm rings strictly after `after`, in `zone`.
    ///
    /// A local time in a skipped hour (spring) rings at the transition instant, the first valid
    /// minute after the jump. A local time in a repeated hour (autumn) rings at the earlier instant.
    static func nextOccurrence(hour: Int, minute: Int, repeatDays: [Weekday], after: Date, in zone: TimeZone) -> Date {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = zone
        let today = cal.dateComponents([.year, .month, .day], from: after)
        for offset in 0...8 {
            guard let base = cal.date(from: today),
                  let dayStart = cal.date(byAdding: .day, value: offset, to: base, wrappingComponents: false) else { continue }
            let d = cal.dateComponents([.year, .month, .day, .weekday], from: dayStart)
            if !repeatDays.isEmpty, !repeatDays.contains(Weekday(calendarWeekday: d.weekday!)) { continue }
            let instant = instant(year: d.year!, month: d.month!, day: d.day!, hour: hour, minute: minute, in: zone)
            if instant > after { return instant }
        }
        // Unreachable for valid input: some day in the next 8 always matches.
        return after.addingTimeInterval(86_400)
    }

    static func nextOccurrence(of a: MellowAlarm, after: Date, in zone: TimeZone) -> Date {
        nextOccurrence(hour: a.hour, minute: a.minute, repeatDays: a.repeatDays, after: after, in: zone)
    }

    /// The instant a local wall-clock time happens, with the gap and overlap rules above.
    static func instant(year: Int, month: Int, day: Int, hour: Int, minute: Int, in zone: TimeZone) -> Date {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = .gmt
        let wall = utc.date(from: DateComponents(year: year, month: month, day: day, hour: hour, minute: minute))!
        // Every instant whose offset makes it read `wall` locally. Offsets around a day either side
        // cover the offsets in force before and after any transition that day.
        let offsets = Set([-86_400, -43_200, 0, 43_200, 86_400].map { zone.secondsFromGMT(for: wall.addingTimeInterval(Double($0))) })
        let matches = offsets.map { wall.addingTimeInterval(-Double($0)) }
            .filter { zone.secondsFromGMT(for: $0) == Int(wall.timeIntervalSince($0)) }
        if let earliest = matches.min() { return earliest }
        // In a gap: ring at the transition, the first instant after the wall time is skipped.
        let before = zone.secondsFromGMT(for: wall.addingTimeInterval(-86_400))
        let ifNoJump = wall.addingTimeInterval(-Double(before))
        return zone.nextDaylightSavingTimeTransition(after: ifNoJump.addingTimeInterval(-86_400)) ?? ifNoJump
    }

    /// The same-minute rule: an `armed` alarm (other than `candidate`) that rings at the same hour
    /// and minute on a shared day, or nil. One-time alarms use the day of their next occurrence.
    static func conflict(for candidate: MellowAlarm, among alarms: [MellowAlarm], now: Date, in zone: TimeZone) -> MellowAlarm? {
        alarms.first { other in
            other.id != candidate.id && other.state == .armed && other.hour == candidate.hour
                && other.minute == candidate.minute && shareADay(candidate, other, now: now, in: zone)
        }
    }

    private static func shareADay(_ a: MellowAlarm, _ b: MellowAlarm, now: Date, in zone: TimeZone) -> Bool {
        func days(_ x: MellowAlarm) -> Set<Weekday> {
            if x.isRepeating { return Set(x.repeatDays) }
            var cal = Calendar(identifier: .gregorian)
            cal.timeZone = zone
            let next = nextOccurrence(of: x, after: now, in: zone)
            return [Weekday(calendarWeekday: cal.component(.weekday, from: next))]
        }
        return !days(a).isDisjoint(with: days(b))
    }

    static func canAdd(count: Int) -> Bool { count < maxAlarms }

    /// A one-time alarm whose ring time has passed: the Reconciler turns it off.
    static func isPast(_ a: MellowAlarm, now: Date) -> Bool {
        guard !a.isRepeating, let next = a.nextFireAt else { return false }
        return next <= now
    }
}
