import Foundation

/// The last 500 events in `events.jsonl`, one JSON object per line (design: Event log). Nothing
/// is sent anywhere; the user can export the file from Settings.
@MainActor
final class EventLog {
    enum Kind: String {
        case scheduled, cancelled, scheduleFailed, soundCheck, blocked, imported, importRejected, reconcileAborted
    }

    static let capacity = 500
    let url: URL
    private var lines: [String]?
    private let now: () -> Date

    init(url: URL, now: @escaping () -> Date = Date.init) {
        self.url = url
        self.now = now
    }

    static func defaultURL() -> URL { URL.applicationSupportDirectory.appending(path: "events.jsonl") }

    func record(_ kind: Kind, alarmId: UUID? = nil, soundId: String? = nil, _ detail: String = "") {
        var all = loadLines()
        let line = "{\"ts\": \(AlarmStoreCodec.string(Timestamp.format(now()))), \"type\": \(AlarmStoreCodec.string(kind.rawValue)), "
            + "\"alarmId\": \(alarmId.map { AlarmStoreCodec.string($0.uuidString.lowercased()) } ?? "null"), "
            + "\"soundId\": \(soundId.map(AlarmStoreCodec.string) ?? "null"), "
            + "\"detail\": \(AlarmStoreCodec.string(detail))}"
        all.append(line)
        if all.count > Self.capacity { all.removeFirst(all.count - Self.capacity) }
        lines = all
        let data = Data((all.joined(separator: "\n") + "\n").utf8)
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    var entries: [String] { loadLines() }

    private func loadLines() -> [String] {
        if let lines { return lines }
        let text = (try? String(contentsOf: url, encoding: .utf8)) ?? ""
        let loaded = text.split(separator: "\n").map(String.init)
        lines = loaded
        return loaded
    }
}
