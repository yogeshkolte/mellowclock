import Foundation

/// One bundled sound, from the bundled copy of `spec/sound_catalog.json`.
struct BundledSound: Decodable, Identifiable, Equatable, Sendable {
    var id: String
    var displayName: String
    /// The line under the name in the sound picker.
    var subtitle: String
    /// The SF Symbol shown beside the name in the sound picker.
    var iosIcon: String
    var iosFile: String
    var licence: String
    var source: String
}

/// The four sound states, checked in this order (design: Sound check).
enum SoundAvailability: Equatable, Sendable {
    case absent
    case invalid
    case unreadable(String)
    case available

    /// The reason an alarm using this sound is blocked, or nil if it isn't.
    var blockedReason: BlockedReason? {
        switch self {
        case .absent: .absent
        case .invalid: .invalid
        case .unreadable, .available: nil
        }
    }
}

/// Bundled sounds come from the catalogue and play from the app bundle root. Imported sounds
/// (v1.1) are listed in the store and live in `Library/Sounds` (design file 28).
struct SoundLibrary: Sendable {
    let bundled: [BundledSound]
    /// Where bundled files are: the app bundle root.
    let bundleDir: URL
    /// Where imported files are: `Library/Sounds`.
    let importedDir: URL

    static let defaultSoundId = "guitar"

    static func main() -> SoundLibrary {
        let catalogURL = Bundle.main.url(forResource: "sound_catalog", withExtension: "json")
        let bundled = catalogURL.flatMap { try? JSONDecoder().decode([BundledSound].self, from: Data(contentsOf: $0)) } ?? []
        return SoundLibrary(bundled: bundled, bundleDir: Bundle.main.bundleURL,
                            importedDir: URL.libraryDirectory.appending(path: "Sounds"))
    }

    func bundledSound(_ id: String) -> BundledSound? { bundled.first { $0.id == id } }

    /// The display name of a bundled or imported sound, or nil if the ID is unknown.
    func displayName(_ id: String, imported: [ImportedSound]) -> String? {
        bundledSound(id)?.displayName ?? importedSound(id, in: imported)?.displayName
    }

    /// The file name AlarmKit plays (it looks sounds up by name).
    func alarmKitSoundName(_ id: String, imported: [ImportedSound]) -> String? {
        bundledSound(id)?.iosFile ?? importedSound(id, in: imported)?.fileName
    }

    func fileURL(_ id: String, imported: [ImportedSound]) -> URL? {
        if let b = bundledSound(id) { return bundleDir.appending(path: b.iosFile) }
        if let s = importedSound(id, in: imported) { return importedDir.appending(path: s.fileName) }
        return nil
    }

    /// Existence first, then zero bytes or a bad WAV header, then any other error.
    /// Reads only the header, so it is fast.
    func check(_ id: String, imported: [ImportedSound]) -> SoundAvailability {
        guard let url = fileURL(id, imported: imported) else { return .absent }
        guard FileManager.default.fileExists(atPath: url.path) else { return .absent }
        do {
            // fileSize only: reading full attributes would touch file timestamps, a
            // required-reason API.
            let size = try url.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
            if size == 0 { return .invalid }
            let handle = try FileHandle(forReadingFrom: url)
            defer { try? handle.close() }
            let header = try handle.read(upToCount: 64) ?? Data()
            return Self.isWavHeader(header) ? .available : .invalid
        } catch {
            return .unreadable(String(describing: error))
        }
    }

    /// RIFF/WAVE with a `fmt ` chunk first, 16-bit PCM.
    static func isWavHeader(_ d: Data) -> Bool {
        let b = [UInt8](d)
        guard b.count >= 36 else { return false }
        func ascii(_ r: Range<Int>) -> String { String(decoding: b[r], as: UTF8.self) }
        func u16(_ i: Int) -> Int { Int(b[i]) | Int(b[i + 1]) << 8 }
        return ascii(0..<4) == "RIFF" && ascii(8..<12) == "WAVE" && ascii(12..<16) == "fmt "
            && u16(20) == 1 && u16(22) >= 1 && u16(34) == 16
    }

    private func importedSound(_ id: String, in list: [ImportedSound]) -> ImportedSound? {
        list.first { $0.id.uuidString.lowercased() == id.lowercased() }
    }
}
