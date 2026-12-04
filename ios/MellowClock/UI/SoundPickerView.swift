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
            .mellowScreen()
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
                    Image(systemName: isSelected ? "checkmark" : (isPlaying ? "waveform" : sound.iosIcon))
                        .frame(width: 40, height: 40)
                        .background(isSelected ? Palette.primary : (isPlaying ? Palette.tertiaryContainer : Palette.surfaceHighest), in: .circle)
                        .foregroundStyle(isSelected ? Palette.onPrimary : (isPlaying ? Palette.onTertiaryContainer : Palette.onSurfaceVariant))
                    VStack(alignment: .leading) {
                        Text(sound.displayName).font(.titleMedium).foregroundStyle(Palette.onSurface)
                        TimelineView(.periodic(from: .now, by: 1)) { _ in
                            Text(isPlaying ? "Playing preview · \(player.progressText)" : sound.subtitle + (isSelected ? " · selected" : ""))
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
        .listRowBackground(isSelected ? Palette.primaryContainer : Palette.surfaceLow)
    }
}

@MainActor
@Observable
final class PreviewPlayer {
    private(set) var playingId: String?
    private var player: AVAudioPlayer?
    private var finished: Finished?

    func play(_ id: String, url: URL) {
        stop()
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback)
        try? session.setActive(true)
        guard let p = try? AVAudioPlayer(contentsOf: url) else { return }
        // When the preview ends on its own, the row goes back to its subtitle.
        let token = ObjectIdentifier(p)
        let f = Finished { [weak self] in
            guard let self, let current = self.player, ObjectIdentifier(current) == token else { return }
            self.stop()
        }
        p.delegate = f
        guard p.play() else { return }
        player = p
        finished = f
        playingId = id
    }

    func stop() {
        let wasPlaying = player != nil
        player?.stop()
        player = nil
        finished = nil
        playingId = nil
        // Lets music or a podcast that the preview interrupted carry on.
        if wasPlaying { try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation) }
    }

    /// AVAudioPlayer's delegate calls arrive off the main actor; this hands them back to it.
    private final class Finished: NSObject, AVAudioPlayerDelegate, Sendable {
        let onEnd: @MainActor @Sendable () -> Void
        init(onEnd: @escaping @MainActor @Sendable () -> Void) { self.onEnd = onEnd }
        nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
            Task { @MainActor in onEnd() }
        }
        nonisolated func audioPlayerDecodeErrorDidOccur(_ player: AVAudioPlayer, error: Error?) {
            Task { @MainActor in onEnd() }
        }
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
