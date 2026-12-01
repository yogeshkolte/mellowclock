import SwiftUI

/// Settings > Theme: the nature colour themes. Picking one recolours the app straight away.
struct ThemePickerView: View {
    let library: SoundLibrary
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let store = ThemeStore.shared
        List(ThemeID.allCases) { theme in
            Button {
                store.theme = theme
            } label: {
                HStack(spacing: 16) {
                    Swatch(colors: scheme == .dark ? theme.dark : theme.light)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(theme.name).font(.titleMedium).foregroundStyle(Palette.onSurface)
                        if let note = note(theme) {
                            Text(note).font(.bodyMedium).foregroundStyle(Palette.onSurfaceVariant)
                        }
                    }
                    Spacer()
                    if store.theme == theme {
                        Image(systemName: "checkmark").foregroundStyle(Palette.primary).accessibilityHidden(true)
                    }
                }
                .frame(minHeight: 44)
                .contentShape(Rectangle())
            }
            .accessibilityAddTraits(store.theme == theme ? .isSelected : [])
        }
        .navigationTitle("Theme")
    }

    private func note(_ theme: ThemeID) -> String? {
        guard let id = theme.soundID, let name = library.bundledSound(id)?.displayName else { return nil }
        return "Made for the \(name) sound"
    }
}

/// The theme's background with its main and accent colours on top.
private struct Swatch: View {
    let colors: ThemeColors

    var body: some View {
        ZStack {
            Circle().fill(color(colors.surface))
            Circle().strokeBorder(color(colors.outlineVariant), lineWidth: 1)
            HStack(spacing: -6) {
                Circle().fill(color(colors.primary)).frame(width: 18, height: 18)
                Circle().fill(color(colors.tertiary)).frame(width: 18, height: 18)
            }
        }
        .frame(width: 44, height: 44)
        .accessibilityHidden(true)
    }

    private func color(_ hex: UInt32) -> Color {
        Color(red: Double((hex >> 16) & 0xff) / 255, green: Double((hex >> 8) & 0xff) / 255, blue: Double(hex & 0xff) / 255)
    }
}
