import Foundation
import Testing
@testable import MellowClock

/// The theme setting; Android's AppThemeTest checks the same keys.
@MainActor
struct ThemeStoreTests {
    private func freshDefaults() -> UserDefaults {
        let name = "ThemeStoreTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defaults.removePersistentDomain(forName: name)
        return defaults
    }

    @Test("A new install uses Still water")
    func defaultTheme() {
        #expect(ThemeStore(defaults: freshDefaults()).theme == .stillWater)
    }

    @Test("The picked theme is saved and read back")
    func persists() {
        let defaults = freshDefaults()
        ThemeStore(defaults: defaults).theme = .moonlitNight
        #expect(defaults.string(forKey: ThemeStore.key) == "moonlitNight")
        #expect(ThemeStore(defaults: defaults).theme == .moonlitNight)
    }

    @Test("An unknown saved theme falls back to Still water")
    func unknownKey() {
        let defaults = freshDefaults()
        defaults.set("desertDunes", forKey: ThemeStore.key)
        #expect(ThemeStore(defaults: defaults).theme == .stillWater)
    }

    @Test("A new install uses the aurora style; the picked style is saved and read back")
    func style() {
        let defaults = freshDefaults()
        #expect(ThemeStore(defaults: defaults).style == .aurora)
        ThemeStore(defaults: defaults).style = .clay
        #expect(defaults.string(forKey: ThemeStore.styleKey) == "clay")
        #expect(ThemeStore(defaults: defaults).style == .clay)
        defaults.set("neon", forKey: ThemeStore.styleKey)
        #expect(ThemeStore(defaults: defaults).style == .aurora)
    }

    @Test("Aurora is always dark, clay always light, glass follows the phone")
    func styleSchemes() {
        #expect(StyleID.allCases.map(\.rawValue) == ["glass", "aurora", "clay"])
        #expect(StyleID.aurora.forcedScheme == .dark)
        #expect(StyleID.clay.forcedScheme == .light)
        #expect(StyleID.glass.forcedScheme == nil)
    }

    @Test("Eight themes, one made for each bundled sound")
    func catalogue() {
        #expect(ThemeID.allCases.count == 8)
        // The bundled sound IDs from spec/sound_catalog.json.
        #expect(ThemeID.allCases.compactMap(\.soundID).sorted() == ["ambient", "guitar", "kalimba", "strings"])
    }
}
