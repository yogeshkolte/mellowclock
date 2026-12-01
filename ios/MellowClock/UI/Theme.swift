import SwiftUI
import UIKit

/// Colour tokens from the MellowClock design system (cool dusk palette), dark and light.
enum Palette {
    static let primary = dynamic(0xb9c3ff, 0x4d5a92)
    static let onPrimary = dynamic(0x1f2a60, 0xffffff)
    static let primaryContainer = dynamic(0x364178, 0xdde1ff)
    static let onPrimaryContainer = dynamic(0xdde1ff, 0x071453)
    static let secondary = dynamic(0xc3c5dd, 0x5b5d72)
    static let secondaryContainer = dynamic(0x434659, 0xe0e1f9)
    static let onSecondaryContainer = dynamic(0xdfe1f9, 0x181a2c)
    static let tertiary = dynamic(0xf2b8a0, 0x8a4f38)
    static let tertiaryContainer = dynamic(0x653d2b, 0xffdbcc)
    static let onTertiaryContainer = dynamic(0xffdbcc, 0x351000)
    static let error = dynamic(0xffb4ab, 0xba1a1a)
    static let errorContainer = dynamic(0x93000a, 0xffdad6)
    static let onErrorContainer = dynamic(0xffdad6, 0x410002)
    static let surface = dynamic(0x111318, 0xfaf8ff)
    static let surfaceLow = dynamic(0x1a1b21, 0xf4f3fa)
    static let surfaceHigh = dynamic(0x282a2f, 0xe8e7ef)
    static let surfaceHighest = dynamic(0x33353a, 0xe2e2e9)
    static let onSurface = dynamic(0xe2e2e9, 0x1a1b21)
    static let onSurfaceVariant = dynamic(0xc5c6d0, 0x45464f)
    static let outline = dynamic(0x8f909a, 0x767680)
    static let outlineVariant = dynamic(0x45464f, 0xc6c6d0)

    private static func dynamic(_ dark: UInt32, _ light: UInt32) -> Color {
        Color(uiColor: UIColor { $0.userInterfaceStyle == .light ? ui(light) : ui(dark) })
    }

    private static func ui(_ hex: UInt32) -> UIColor {
        UIColor(red: CGFloat((hex >> 16) & 0xff) / 255, green: CGFloat((hex >> 8) & 0xff) / 255,
                blue: CGFloat(hex & 0xff) / 255, alpha: 1)
    }
}

/// Type scale from the design system. iOS uses the system font at the same sizes and weights.
extension Font {
    static let clockCard = Font.system(size: 45, weight: .light).monospacedDigit()
    static let clockHero = Font.system(size: 96, weight: .ultraLight).monospacedDigit()
    static let titleLarge = Font.system(size: 22)
    static let titleMedium = Font.system(size: 16, weight: .medium)
    static let bodyMedium = Font.system(size: 14)
    static let labelLarge = Font.system(size: 14, weight: .medium)
}

/// Shared text for the alarm list and editor.
enum AlarmText {
    static func time(hour: Int, minute: Int) -> (time: String, period: String?) {
        var c = DateComponents()
        c.hour = hour
        c.minute = minute
        let date = Calendar.current.date(from: c) ?? .now
        let uses12h = DateFormatter.dateFormat(fromTemplate: "j", options: 0, locale: .current)?.contains("a") ?? true
        if uses12h {
            let t = date.formatted(.dateTime.hour(.defaultDigits(amPM: .omitted)).minute())
            let p = date.formatted(.dateTime.hour(.defaultDigits(amPM: .abbreviated))).components(separatedBy: " ").last
            return (t, p)
        }
        return (String(format: "%02d:%02d", hour, minute), nil)
    }

    static func repeatSummary(_ days: [Weekday]) -> String {
        let set = Set(days)
        if set.isEmpty { return "Once" }
        if set.count == 7 { return "Every day" }
        if set == [.mon, .tue, .wed, .thu, .fri] { return "Weekdays" }
        if set == [.sat, .sun] { return "Weekends" }
        return days.sorted().map(\.shortName).joined(separator: ", ")
    }

    /// "8 h 15 min" from now until `date`.
    static func until(_ date: Date, from now: Date) -> String {
        let minutes = max(0, Int((date.timeIntervalSince(now) / 60).rounded(.up)))
        let d = minutes / 1440, h = (minutes % 1440) / 60, m = minutes % 60
        if d > 0 { return "\(d) d \(h) h" }
        if h > 0 { return "\(h) h \(m) min" }
        return "\(m) min"
    }
}
