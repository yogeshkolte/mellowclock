import SwiftUI

/// Settings > Theme: the surface style (glass, aurora or clay) and the nature colour themes that
/// tint it. Picking either changes the app straight away.
struct ThemePickerView: View {
    let library: SoundLibrary
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let store = ThemeStore.shared
        List {
            Section("Style") {
                ForEach(StyleID.allCases) { style in
                    row(selected: store.style == style) {
                        store.style = style
                    } leading: {
                        StylePreview(style: style)
                    } title: {
                        Text(style.name)
                    } note: {
                        Text(style.blurb)
                    }
                }
            }
            Section("Colour") {
                ForEach(ThemeID.allCases) { theme in
                    row(selected: store.theme == theme) {
                        store.theme = theme
                    } leading: {
                        Swatch(colors: scheme == .dark ? theme.dark : theme.light)
                    } title: {
                        Text(theme.name)
                    } note: {
                        if let note = note(theme) { Text(note) }
                    }
                }
            }
        }
        .listRowBackground(Palette.surfaceLow)
        .scrollContentBackground(.hidden)
        .mellowScreen()
        .navigationTitle("Theme")
    }

    private func row<L: View, T: View, N: View>(selected: Bool, action: @escaping () -> Void,
                                                @ViewBuilder leading: () -> L, @ViewBuilder title: () -> T,
                                                @ViewBuilder note: () -> N) -> some View {
        Button(action: action) {
            HStack(spacing: 16) {
                leading()
                VStack(alignment: .leading, spacing: 2) {
                    title().font(.titleMedium).foregroundStyle(Palette.onSurface)
                    note().font(.bodyMedium).foregroundStyle(Palette.onSurfaceVariant)
                }
                Spacer()
                if selected {
                    Image(systemName: "checkmark").foregroundStyle(Palette.primary).accessibilityHidden(true)
                }
            }
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .accessibilityAddTraits(selected ? .isSelected : [])
        .listRowBackground(Palette.surfaceLow)
    }

    private func note(_ theme: ThemeID) -> String? {
        guard let id = theme.soundID, let name = library.bundledSound(id)?.displayName else { return nil }
        return "Made for the \(name) sound"
    }
}

/// A small picture of a style: its background with one card on it.
private struct StylePreview: View {
    let style: StyleID
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = style.forcedScheme.map { $0 == .dark } ?? (scheme == .dark)
        let s = style.surfaces(dark: dark)
        let theme = ThemeStore.shared.theme
        let colors = dark ? theme.dark : theme.light
        ZStack {
            if let image = style.backdropImage(dark: dark) {
                Image(image).resizable().scaledToFill()
            } else {
                Color(rgb: colors.surface)
                RadialGradient(colors: [Color(rgb: colors.primary).opacity(0.4), .clear], center: .topLeading, startRadius: 0, endRadius: 40)
            }
            RoundedRectangle(cornerRadius: 5)
                .fill(s.card.map { Color(argb: $0) } ?? Color(rgb: colors.surfaceLow))
                .overlay { RoundedRectangle(cornerRadius: 5).strokeBorder(s.stroke.map { Color(argb: $0) } ?? Color(rgb: colors.primary).opacity(0.6)) }
                .overlay(alignment: .trailing) {
                    Capsule().fill(Color(rgb: colors.primary)).frame(width: 9, height: 5).padding(.trailing, 4)
                }
                .frame(width: 30, height: 14)
        }
        .frame(width: 44, height: 44)
        .clipShape(.rect(cornerRadius: 10))
        .overlay { RoundedRectangle(cornerRadius: 10).strokeBorder(Palette.outlineVariant) }
        .accessibilityHidden(true)
    }
}

/// The theme's background with its main and accent colours on top.
private struct Swatch: View {
    let colors: ThemeColors

    var body: some View {
        ZStack {
            Circle().fill(Color(rgb: colors.surface))
            Circle().strokeBorder(Color(rgb: colors.outlineVariant), lineWidth: 1)
            HStack(spacing: -6) {
                Circle().fill(Color(rgb: colors.primary)).frame(width: 18, height: 18)
                Circle().fill(Color(rgb: colors.tertiary)).frame(width: 18, height: 18)
            }
        }
        .frame(width: 44, height: 44)
        .accessibilityHidden(true)
    }
}
