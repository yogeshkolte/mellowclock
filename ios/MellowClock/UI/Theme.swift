import SwiftUI
import UIKit

/// The colour theme and surface style the person picked in Settings, saved on this iPhone.
@MainActor @Observable
final class ThemeStore {
    static let shared = ThemeStore()
    static let key = "theme"
    static let styleKey = "style"

    private let defaults: UserDefaults

    var theme: ThemeID {
        didSet { defaults.set(theme.rawValue, forKey: Self.key) }
    }

    var style: StyleID {
        didSet { defaults.set(style.rawValue, forKey: Self.styleKey) }
    }

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        theme = defaults.string(forKey: Self.key).flatMap(ThemeID.init(rawValue:)) ?? .stillWater
        style = defaults.string(forKey: Self.styleKey).flatMap(StyleID.init(rawValue:)) ?? .default
    }
}

/// Colour tokens from the MellowClock design system for the current theme, dark and light. The
/// surface and text tokens come from the current style instead when it sets them (StyleSurfaces).
/// Reading one inside a view's body makes that view redraw when the theme or style changes.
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
        let style = ThemeStore.shared.style
        // Both values are worked out here, on the main actor. UIKit can call the provider below on
        // a background thread (for example while a system alert is shown), so it must only pick one
        // of two numbers: touching main-actor state there stops the app under Swift 6.
        let light = style.surfaces(dark: false).override(token) ?? (0xFF000000 | theme.light[keyPath: token])
        let dark = style.surfaces(dark: true).override(token) ?? (0xFF000000 | theme.dark[keyPath: token])
        return Color(uiColor: UIColor { @Sendable traits in
            ui(traits.userInterfaceStyle == .dark ? dark : light)
        })
    }

    /// 0xAARRGGBB.
    nonisolated private static func ui(_ argb: UInt32) -> UIColor {
        UIColor(red: CGFloat((argb >> 16) & 0xff) / 255, green: CGFloat((argb >> 8) & 0xff) / 255,
                blue: CGFloat(argb & 0xff) / 255, alpha: CGFloat(argb >> 24) / 255)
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
