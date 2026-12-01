import AVFoundation
import SwiftUI

/// The Sound sheet (design file 36). v1.0 lists the bundled sounds only; importing is v1.1 (D3).
/// Each row previews the rendered alarm file, fade included, at media volume.
struct SoundPickerView: View {
    let library: SoundLibrary
    let selected: String
    let onPick: (String) -> Void
    @State private var player = PreviewPlayer()
    @Environment(\.dismiss) private var dismiss

    private static let subtitles = [
        "birds": "Morning songbirds", "songbirds": "Birdsong at first light", "woodland": "Birds in a distant wood",
        "ocean": "Slow waves on a beach", "beach": "A calm tropical shore",
        "water": "Stream over stones", "brook": "A brook through the forest",
        "chimes": "Soft wind chimes", "bamboo": "Hollow bamboo chimes",
        "daybreak": "A quiet morning that slowly builds", "melody": "A gentle tune",
    ]
    private static let icons = [
        "birds": "bird", "songbirds": "bird", "woodland": "tree", "ocean": "water.waves", "beach": "beach.umbrella",
        "water": "drop", "brook": "leaf", "chimes": "bell", "bamboo": "wind", "daybreak": "sunrise", "melody": "music.note",
    ]

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(library.bundled) { sound in
                        row(sound)
                    }
                } header: {
                    Text("Included")
                } footer: {
                    Text("Previews play with the fade, at media volume.")
                }
            }
            .scrollContentBackground(.hidden)
            .background(Palette.surfaceHigh)
            .navigationTitle("Choose a sound")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close", systemImage: "xmark") { dismiss() } }
            }
        }
        .presentationDetents([.large])
        .onDisappear { player.stop() }
    }

    private func row(_ sound: BundledSound) -> some View {
        let isSelected = sound.id == selected
        let isPlaying = player.playingId == sound.id
        return HStack(spacing: 16) {
            Button {
                player.stop()
                onPick(sound.id)
                dismiss()
            } label: {
                HStack(spacing: 16) {
                    Image(systemName: isSelected ? "checkmark" : (isPlaying ? "waveform" : Self.icons[sound.id] ?? "music.note"))
                        .frame(width: 40, height: 40)
                        .background(isSelected ? Palette.primary : (isPlaying ? Palette.tertiaryContainer : Palette.surfaceHighest), in: .circle)
                        .foregroundStyle(isSelected ? Palette.onPrimary : (isPlaying ? Palette.onTertiaryContainer : Palette.onSurfaceVariant))
                    VStack(alignment: .leading) {
                        Text(sound.displayName).font(.titleMedium).foregroundStyle(Palette.onSurface)
                        TimelineView(.periodic(from: .now, by: 1)) { _ in
                            Text(isPlaying ? "Playing preview · \(player.progressText)" : (Self.subtitles[sound.id] ?? "") + (isSelected ? " · selected" : ""))
                                .font(.bodyMedium)
                                .foregroundStyle(isPlaying ? Palette.onTertiaryContainer : Palette.onSurfaceVariant)
                        }
                    }
                    Spacer(minLength: 0)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            Button(isPlaying ? "Stop preview" : "Preview \(sound.displayName)", systemImage: isPlaying ? "stop.fill" : "play.fill") {
                if isPlaying { player.stop() } else if let url = library.fileURL(sound.id, imported: []) { player.play(sound.id, url: url) }
            }
            .labelStyle(.iconOnly)
            .buttonStyle(.borderless)
            .frame(width: 48, height: 48)
        }
        .listRowBackground(isSelected ? Palette.primaryContainer : Color.clear)
    }
}

@MainActor
@Observable
final class PreviewPlayer {
    private(set) var playingId: String?
    private var player: AVAudioPlayer?

    func play(_ id: String, url: URL) {
        stop()
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        guard let p = try? AVAudioPlayer(contentsOf: url) else { return }
        p.play()
        player = p
        playingId = id
    }

    func stop() {
        player?.stop()
        player = nil
        playingId = nil
    }

    var progressText: String {
        guard let p = player else { return "" }
        if !p.isPlaying { return "done" }
        return "\(Self.mmss(p.currentTime)) of \(Self.mmss(p.duration))"
    }

    private static func mmss(_ t: TimeInterval) -> String {
        String(format: "%d:%02d", Int(t) / 60, Int(t) % 60)
    }
}
