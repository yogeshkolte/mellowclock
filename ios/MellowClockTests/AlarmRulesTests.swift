import Foundation
import Testing
@testable import MellowClock

/// PAR-09: the same cases run in Android's AlarmRulesTest.
struct AlarmRulesTests {
    @Test("Next occurrence: later today, else tomorrow")
    func oneTime() {
        // 2026-11-30 10:00 in New York is 15:00Z.
        let now = T.utc("2026-11-30T15:00:00Z")
        #expect(AlarmRules.nextOccurrence(hour: 11, minute: 0, repeatDays: [], after: now, in: T.newYork) == T.utc("2026-11-30T16:00:00Z"))
        #expect(AlarmRules.nextOccurrence(hour: 9, minute: 0, repeatDays: [], after: now, in: T.newYork) == T.utc("2026-12-01T14:00:00Z"))
        // The same minute that is ringing now is tomorrow's.
        #expect(AlarmRules.nextOccurrence(hour: 10, minute: 0, repeatDays: [], after: now, in: T.newYork) == T.utc("2026-12-01T15:00:00Z"))
    }

    @Test("Next occurrence: repeating alarms skip to the next listed day")
    func repeating() {
        // Monday 2026-11-30, 10:00 New York.
        let now = T.utc("2026-11-30T15:00:00Z")
        #expect(AlarmRules.nextOccurrence(hour: 7, minute: 0, repeatDays: [.sat, .sun], after: now, in: T.newYork)
                == T.utc("2026-12-05T12:00:00Z"))
        #expect(AlarmRules.nextOccurrence(hour: 7, minute: 0, repeatDays: [.mon], after: now, in: T.newYork)
                == T.utc("2026-12-07T12:00:00Z"))
    }

    @Test("DST gap rings at the transition instant", arguments: [
        // New York, 2027-03-14: 02:00 EST jumps to 03:00 EDT at 07:00Z.
        (T.newYork, "2027-03-13T12:00:00Z", 2, 30, "2027-03-14T07:00:00Z"),
        // London, 2027-03-28: 01:00 GMT jumps to 02:00 BST at 01:00Z.
        (T.london, "2027-03-27T12:00:00Z", 1, 30, "2027-03-28T01:00:00Z"),
        // Sydney, 2027-10-03: 02:00 AEST jumps to 03:00 AEDT at 16:00Z the day before.
        (T.sydney, "2027-10-02T00:00:00Z", 2, 30, "2027-10-02T16:00:00Z"),
    ])
    func gap(zone: TimeZone, after: String, hour: Int, minute: Int, expected: String) {
        #expect(AlarmRules.nextOccurrence(hour: hour, minute: minute, repeatDays: [], after: T.utc(after), in: zone) == T.utc(expected))
    }

    @Test("DST overlap rings at the earlier instant", arguments: [
        // New York, 2027-11-07: 01:30 happens at 05:30Z (EDT) and 06:30Z (EST).
        (T.newYork, "2027-11-06T12:00:00Z", 1, 30, "2027-11-07T05:30:00Z"),
        // London, 2027-10-31: 01:30 happens at 00:30Z (BST) and 01:30Z (GMT).
        (T.london, "2027-10-30T12:00:00Z", 1, 30, "2027-10-31T00:30:00Z"),
        // Sydney, 2027-04-04: 02:30 happens at 15:30Z (AEDT) and 16:30Z (AEST) the day before.
        (T.sydney, "2027-04-03T00:00:00Z", 2, 30, "2027-04-03T15:30:00Z"),
    ])
    func overlap(zone: TimeZone, after: String, hour: Int, minute: Int, expected: String) {
        #expect(AlarmRules.nextOccurrence(hour: hour, minute: minute, repeatDays: [], after: T.utc(after), in: zone) == T.utc(expected))
    }

    @Test("Same-minute rule")
    func sameMinute() {
        let now = T.utc("2026-11-30T15:00:00Z") // Monday 10:00 New York
        let weekdays = T.alarm(7, 0, days: [.mon, .tue, .wed, .thu, .fri])
        let weekend = T.alarm(7, 0, days: [.sat, .sun])
        #expect(AlarmRules.conflict(for: weekend, among: [weekdays], now: now, in: T.newYork) == nil)
        #expect(AlarmRules.conflict(for: T.alarm(7, 0, days: [.fri]), among: [weekdays], now: now, in: T.newYork) == weekdays)
        #expect(AlarmRules.conflict(for: T.alarm(7, 1, days: [.fri]), among: [weekdays], now: now, in: T.newYork) == nil)
        // A one-time 7:00 alarm set on Monday 10:00 rings Tuesday: conflicts with weekdays, not weekends.
        let once = T.alarm(7, 0)
        #expect(AlarmRules.conflict(for: once, among: [weekdays], now: now, in: T.newYork) == weekdays)
        #expect(AlarmRules.conflict(for: once, among: [weekend], now: now, in: T.newYork) == nil)
        // Two one-time alarms at the same minute always conflict.
        let other = T.alarm(7, 0)
        #expect(AlarmRules.conflict(for: once, among: [other], now: now, in: T.newYork) == other)
        // Only armed alarms count, and an alarm never conflicts with itself.
        #expect(AlarmRules.conflict(for: once, among: [T.alarm(7, 0, state: .userOff)], now: now, in: T.newYork) == nil)
        #expect(AlarmRules.conflict(for: once, among: [once], now: now, in: T.newYork) == nil)
    }

    @Test("50-alarm limit")
    func limit() {
        #expect(AlarmRules.canAdd(count: 49))
        #expect(!AlarmRules.canAdd(count: 50))
    }

    @Test("A one-time alarm is past once its ring time has passed")
    func past() {
        let now = T.utc("2026-11-30T15:00:00Z")
        #expect(AlarmRules.isPast(T.alarm(7, 0, next: T.utc("2026-11-30T12:00:00Z")), now: now))
        #expect(!AlarmRules.isPast(T.alarm(7, 0, next: T.utc("2026-12-01T12:00:00Z")), now: now))
        #expect(!AlarmRules.isPast(T.alarm(7, 0, days: [.mon], next: T.utc("2026-11-30T12:00:00Z")), now: now))
        #expect(!AlarmRules.isPast(T.alarm(7, 0), now: now))
    }
}
