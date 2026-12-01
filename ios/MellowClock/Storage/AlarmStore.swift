import Foundation
import Observation

/// `Application Support/alarms.json`: atomic writes, file protection
/// `completeUntilFirstUserAuthentication` (design file 27).
@MainActor
@Observable
final class AlarmStore {
    enum LoadError: Error, Equatable {
        case unreadable(String)
        case undecodable(AlarmStoreCodec.DecodeError)
        case newerSchema(Int)
    }

    enum SaveError: Error {
        /// The last load failed, so saving would overwrite a file the app could not read.
        case notLoaded
        case writeFailed(String)
    }

    let url: URL
    private(set) var file = AlarmStoreFile.empty
    /// True once a load succeeded. Saving is refused until then.
    private(set) var isLoaded = false

    init(url: URL) { self.url = url }

    static func defaultURL() -> URL {
        URL.applicationSupportDirectory.appending(path: "alarms.json")
    }

    var alarms: [MellowAlarm] { file.alarms }

    func alarm(_ id: UUID) -> MellowAlarm? { file.alarms.first { $0.id == id } }

    /// Reads the file. A missing file is an empty store (first launch). A read error, a decode
    /// error or a newer schema throws and leaves the file untouched.
    @discardableResult
    func load() throws(LoadError) -> AlarmStoreFile {
        guard FileManager.default.fileExists(atPath: url.path) else {
            file = .empty
            isLoaded = true
            return file
        }
        let data: Data
        do { data = try Data(contentsOf: url) } catch {
            isLoaded = false
            throw .unreadable(String(describing: error))
        }
        do {
            file = try AlarmStoreCodec.decode(data)
        } catch {
            isLoaded = false
            if case .newerSchema(let v) = error { throw .newerSchema(v) }
            throw .undecodable(error)
        }
        isLoaded = true
        return file
    }

    /// Replaces the whole file content and writes it.
    func replace(_ newFile: AlarmStoreFile) throws(SaveError) {
        guard isLoaded else { throw .notLoaded }
        let data = AlarmStoreCodec.encode(newFile)
        do {
            try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            try data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        } catch {
            throw .writeFailed(String(describing: error))
        }
        file = newFile
    }

    /// Applies `change` to a copy of the file and saves it.
    func update(_ change: (inout AlarmStoreFile) -> Void) throws(SaveError) {
        var copy = file
        change(&copy)
        if copy == file { return }
        try replace(copy)
    }
}
