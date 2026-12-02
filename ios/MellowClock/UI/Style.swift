import SwiftUI

/// The surface style picked in Settings > Theme: how backgrounds and cards look. The colour theme
/// (ThemeID) still sets the accent colours on top. Android's AppStyle matches these values.
enum StyleID: String, CaseIterable, Identifiable, Sendable {
    /// Frosted translucent cards over a pastel dawn background. Follows the phone's light or dark mode.
    case glass
    /// Midnight blue with thin glowing borders. Always dark.
    case aurora
    /// Warm matte cards that sit up off the page. Always light.
    case clay

    static let `default` = StyleID.aurora

    var id: String { rawValue }

    var name: String {
        switch self {
        case .glass: "Frosted glass"
        case .aurora: "Aurora night"
        case .clay: "Soft clay"
        }
    }

    var shortName: String {
        switch self {
        case .glass: "Glass"
        case .aurora: "Aurora"
        case .clay: "Clay"
        }
    }

    var blurb: String {
        switch self {
        case .glass: "Light and airy. Follows your phone's light or dark mode."
        case .aurora: "Always dark, with a soft glow. Easy on the eyes at night."
        case .clay: "Warm and matte. Always light."
        }
    }

    /// The mode this style always uses, or nil to follow the phone.
    var forcedScheme: ColorScheme? {
        switch self {
        case .glass: nil
        case .aurora: .dark
        case .clay: .light
        }
    }

    var cornerRadius: CGFloat { self == .clay ? 28 : 24 }

    /// The background picture, if the style has one. Glass in dark mode is drawn from the theme instead.
    func backdropImage(dark: Bool) -> String? {
        switch self {
        case .glass: dark ? nil : "bg_glass"
        case .aurora: "bg_aurora"
        case .clay: "bg_clay"
        }
    }

    func surfaces(dark: Bool) -> StyleSurfaces {
        switch self {
        case .glass: dark ? .glassDark : .glassLight
        case .aurora: .aurora
        case .clay: .clay
        }
    }
}

/// The colours a style puts in place of the theme's surface and text tokens, as 0xAARRGGBB.
/// nil keeps the colour theme's own token.
struct StyleSurfaces: Sendable {
    /// Solid page colour, under the background picture (Palette.surface).
    var base: UInt32?
    /// Card fill (Palette.surfaceLow).
    var card: UInt32?
    /// Solid fill for dialogs and sheets (Palette.surfaceHigh).
    var sheet: UInt32?
    /// Fields and icon circles inside cards (Palette.surfaceHighest).
    var inset: UInt32?
    var onSurface: UInt32?
    var onSurfaceVariant: UInt32?
    /// Card border; nil uses the theme's primary colour (Aurora's glowing edge).
    var stroke: UInt32?

    static let glassLight = StyleSurfaces(base: 0xFFF4F8FA, card: 0x9EFFFFFF, sheet: 0xFFF4F8FA, inset: 0xBFFFFFFF,
                                          onSurface: 0xFF1F3038, onSurfaceVariant: 0xFF55686F, stroke: 0xD9FFFFFF)
    static let glassDark = StyleSurfaces(base: nil, card: 0x14FFFFFF, sheet: nil, inset: 0x1FFFFFFF,
                                         onSurface: nil, onSurfaceVariant: nil, stroke: 0x24FFFFFF)
    static let aurora = StyleSurfaces(base: 0xFF0B101D, card: 0xD9141B2D, sheet: 0xFF141B2D, inset: 0xFF1E2740,
                                      onSurface: 0xFFF1F5F9, onSurfaceVariant: 0xFF94A3B8, stroke: nil)
    static let clay = StyleSurfaces(base: 0xFFECE8E1, card: 0xFFF5F2EC, sheet: 0xFFF5F2EC, inset: 0xFFE6E1D8,
                                    onSurface: 0xFF292D2A, onSurfaceVariant: 0xFF5E6661, stroke: 0x99FFFFFF)

    /// The style's colour for one theme token, or nil to keep the theme's.
    func override(_ token: KeyPath<ThemeColors, UInt32>) -> UInt32? {
        switch token {
        case \ThemeColors.surface: base
        case \ThemeColors.surfaceLow: card
        case \ThemeColors.surfaceHigh: sheet
        case \ThemeColors.surfaceHighest: inset
        case \ThemeColors.onSurface: onSurface
        case \ThemeColors.onSurfaceVariant: onSurfaceVariant
        default: nil
        }
    }
}

extension Color {
    /// 0xAARRGGBB.
    init(argb: UInt32) {
        self.init(.sRGB, red: Double((argb >> 16) & 0xff) / 255, green: Double((argb >> 8) & 0xff) / 255,
                  blue: Double(argb & 0xff) / 255, opacity: Double(argb >> 24) / 255)
    }

    /// 0xRRGGBB, opaque.
    init(rgb: UInt32) { self.init(argb: 0xFF000000 | rgb) }
}

/// The full-screen background for the current style, tinted with the colour theme.
struct StyleBackdrop: View {
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let store = ThemeStore.shared
        let dark = scheme == .dark
        let colors = dark ? store.theme.dark : store.theme.light
        let style = store.style
        ZStack {
            Color(rgb: style.surfaces(dark: dark).base.map { $0 & 0xFFFFFF } ?? colors.surface)
            if let image = style.backdropImage(dark: dark) {
                Image(image).resizable().scaledToFill()
            } else {
                // Glass at night: soft blobs of the theme's colours on its dark surface.
                RadialGradient(colors: [Color(rgb: colors.primary).opacity(0.30), .clear],
                               center: .topLeading, startRadius: 0, endRadius: 520)
                RadialGradient(colors: [Color(rgb: colors.tertiary).opacity(0.22), .clear],
                               center: .bottomTrailing, startRadius: 0, endRadius: 560)
            }
            // A light wash of the colour theme, so each theme shows through the picture.
            RadialGradient(colors: [Color(rgb: colors.primary).opacity(style == .clay ? 0.08 : 0.16), .clear],
                           center: .top, startRadius: 0, endRadius: 480)
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}

/// A card in the current style: frosted, glowing-edged or raised clay.
struct MellowCardModifier: ViewModifier {
    var fill: Color?
    /// Aurora draws a stronger glowing edge on cards that are on.
    var highlighted: Bool
    var cornerRadius: CGFloat?
    @Environment(\.colorScheme) private var scheme

    func body(content: Content) -> some View {
        let style = ThemeStore.shared.style
        let surfaces = style.surfaces(dark: scheme == .dark)
        let shape = RoundedRectangle(cornerRadius: cornerRadius ?? style.cornerRadius, style: .continuous)
        let edge = surfaces.stroke.map { Color(argb: $0) } ?? Palette.primary.opacity(highlighted ? 0.7 : 0.3)
        content
            .background {
                switch style {
                case .glass:
                    shape.fill(fill ?? Palette.surfaceLow)
                        .shadow(color: .black.opacity(scheme == .dark ? 0.25 : 0.06), radius: 16, y: 6)
                case .aurora:
                    shape.fill(fill ?? Palette.surfaceLow)
                        .shadow(color: highlighted ? Palette.primary.opacity(0.35) : .clear, radius: 12)
                case .clay:
                    shape.fill(fill ?? Palette.surfaceLow)
                        .shadow(color: Color(argb: 0x99C2BCB0), radius: 10, x: 6, y: 6)
                        .shadow(color: Color(argb: 0xE6FFFFFF), radius: 10, x: -6, y: -6)
                }
            }
            .overlay { shape.strokeBorder(edge, lineWidth: 1) }
    }
}

extension View {
    func mellowCard(fill: Color? = nil, highlighted: Bool = false, cornerRadius: CGFloat? = nil) -> some View {
        modifier(MellowCardModifier(fill: fill, highlighted: highlighted, cornerRadius: cornerRadius))
    }

    /// The style's background behind a whole screen, and its light or dark mode.
    func mellowScreen() -> some View {
        background { StyleBackdrop() }
            .tint(Palette.primary)
            .preferredColorScheme(ThemeStore.shared.style.forcedScheme)
    }
}
