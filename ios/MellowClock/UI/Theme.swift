import SwiftUI
import UIKit

/// The theme the person picked in Settings, saved on this iPhone.
@MainActor @Observable
final class ThemeStore {
    static let shared = ThemeStore()
    static let key = "theme"

    private let defaults: UserDefaults

    var theme: ThemeID {
        didSet { defaults.set(theme.rawValue, forKey: Self.key) }
    }

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        theme = defaults.string(forKey: Self.key).flatMap(ThemeID.init(rawValue:)) ?? .stillWater
    }
}

/// Colour tokens from the MellowClock design system for the current theme, dark and light.
/// Reading one inside a view's body makes that view redraw when the theme changes.
@MainActor
enum Palette {
    static var primary: Color { color(\.primary) }
    static var onPrimary: Color { color(\.onPrimary) }
    static var primaryContainer: Color { color(\.primaryContainer) }
    static var onPrimaryContainer: Color { color(\.onPrimaryContainer) }
    static var secondary: Color { color(\.secondary) }
    static var secondaryContainer: Color { color(\.secondaryContainer) }
    static var onSecondaryContainer: Color { color(\.onSecondaryContainer) }
    static var tertiary: Color { color(\.tertiary) }
    static var tertiaryContainer: Color { color(\.tertiaryContainer) }
    static var onTertiaryContainer: Color { color(\.onTertiaryContainer) }
    static var error: Color { color(\.error) }
    static var errorContainer: Color { color(\.errorContainer) }
    static var onErrorContainer: Color { color(\.onErrorContainer) }
    static var surface: Color { color(\.surface) }
    static var surfaceLow: Color { color(\.surfaceLow) }
    static var surfaceHigh: Color { color(\.surfaceHigh) }
    static var surfaceHighest: Color { color(\.surfaceHighest) }
    static var onSurface: Color { color(\.onSurface) }
    static var onSurfaceVariant: Color { color(\.onSurfaceVariant) }
    static var outline: Color { color(\.outline) }
    static var outlineVariant: Color { color(\.outlineVariant) }

    private static func color(_ token: KeyPath<ThemeColors, UInt32> & Sendable) -> Color {
        let theme = ThemeStore.shared.theme
        return Color(uiColor: UIColor { traits in
            ui((traits.userInterfaceStyle == .light ? theme.light : theme.dark)[keyPath: token])
        })
    }

    nonisolated private static func ui(_ hex: UInt32) -> UIColor {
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
