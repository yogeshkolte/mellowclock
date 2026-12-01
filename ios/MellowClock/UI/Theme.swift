import SwiftUI
import UIKit

/// Colour tokens from the MellowClock design system ("Still water": calm teal with a soft sky-blue accent), dark and light.
enum Palette {
    static let primary = dynamic(0x8fd0cf, 0x2f6f72)
    static let onPrimary = dynamic(0x003738, 0xffffff)
    static let primaryContainer = dynamic(0x1f5558, 0xbfe4e3)
    static let onPrimaryContainer = dynamic(0xbfe4e3, 0x002022)
    static let secondary = dynamic(0xb0cccd, 0x4a6365)
    static let secondaryContainer = dynamic(0x345053, 0xcce8e9)
    static let onSecondaryContainer = dynamic(0xcce8e9, 0x051f21)
    static let tertiary = dynamic(0xaec6f5, 0x4a6592)
    static let tertiaryContainer = dynamic(0x2f4775, 0xd6e3ff)
    static let onTertiaryContainer = dynamic(0xd6e3ff, 0x0a1d3f)
    static let error = dynamic(0xffb4ab, 0xba1a1a)
    static let errorContainer = dynamic(0x93000a, 0xffdad6)
    static let onErrorContainer = dynamic(0xffdad6, 0x410002)
    static let surface = dynamic(0x14272a, 0xf5f9f9)
    static let surfaceLow = dynamic(0x1c3235, 0xeef4f4)
    static let surfaceHigh = dynamic(0x243a3d, 0xe3eaea)
    static let surfaceHighest = dynamic(0x2e4447, 0xdde4e4)
    static let onSurface = dynamic(0xdde8e8, 0x172324)
    static let onSurfaceVariant = dynamic(0xbec8c8, 0x3f4949)
    static let outline = dynamic(0x8a9a9b, 0x6f7979)
    static let outlineVariant = dynamic(0x3e5355, 0xbec8c8)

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
    /// "7:00" and "AM". The app always shows 12-hour time with AM/PM, matching the alarm editor,
    /// even when the phone uses 24-hour time.
    static func time(hour: Int, minute: Int) -> (time: String, period: String?) {
        let h12 = hour % 12 == 0 ? 12 : hour % 12
        // The calendar's own AM/PM symbols. Splitting a formatted "7 AM" on a space fails:
        // iOS separates them with a narrow no-break space.
        let period = hour < 12 ? Calendar.current.amSymbol : Calendar.current.pmSymbol
        return (String(format: "%d:%02d", h12, minute), period)
    }

    /// "7:00 AM" for a moment in time.
    static func clock(_ date: Date) -> String {
        let c = Calendar.current.dateComponents([.hour, .minute], from: date)
        let (t, p) = time(hour: c.hour ?? 0, minute: c.minute ?? 0)
        return p.map { "\(t) \($0)" } ?? t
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
