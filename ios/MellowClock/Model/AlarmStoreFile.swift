import Foundation

/// Reads and writes `alarms.json` in the exact encoding from PARITY.md (PAR-10). The
/// encoder is hand-written so both apps produce identical bytes.
enum AlarmStoreCodec {
    enum DecodeError: Error, Equatable {
        case notJSON
        case missing(String)
        case badValue(String)
        case newerSchema(Int)
    }

    // MARK: Encoding

    static func encode(_ file: AlarmStoreFile) -> Data {
        var out = "{\n"
        out += "  \"schemaVersion\": \(file.schemaVersion),\n"
        out += "  \"alarms\": " + array(file.alarms.map(alarmObject)) + ",\n"
        out += "  \"sounds\": " + array(file.sounds.map(soundObject)) + "\n"
        out += "}\n"
        return Data(out.utf8)
    }

    private static func array(_ objects: [[(String, String)]]) -> String {
        if objects.isEmpty { return "[]" }
        let items = objects.map { fields in
            "    {\n" + fields.map { "      \"\($0.0)\": \($0.1)" }.joined(separator: ",\n") + "\n    }"
        }
        return "[\n" + items.joined(separator: ",\n") + "\n  ]"
    }

    private static func alarmObject(_ a: MellowAlarm) -> [(String, String)] {
        [
            ("id", string(a.id.uuidString.lowercased())),
            ("hour", "\(a.hour)"),
            ("minute", "\(a.minute)"),
            ("repeatDays", "[" + a.repeatDays.sorted().map { string($0.rawValue) }.joined(separator: ", ") + "]"),
            ("label", a.label.map(string) ?? "null"),
            ("soundId", string(a.soundId)),
            ("state", string(a.state.name)),
            ("blockedReason", a.state.blockedReason.map { string($0.rawValue) } ?? "null"),
            ("blockedSoundName", a.blockedSoundName.map(string) ?? "null"),
            ("nextFireAt", a.nextFireAt.map { string(Timestamp.format($0)) } ?? "null"),
            ("createdAt", string(Timestamp.format(a.createdAt))),
            ("updatedAt", string(Timestamp.format(a.updatedAt))),
        ]
    }

    private static func soundObject(_ s: ImportedSound) -> [(String, String)] {
        [
            ("id", string(s.id.uuidString.lowercased())),
            ("displayName", string(s.displayName)),
            ("fileName", string(s.fileName)),
            ("durationMs", "\(s.durationMs)"),
            ("createdAt", string(Timestamp.format(s.createdAt))),
        ]
    }

    /// Escapes only `"`, `\` and control characters; non-ASCII stays as UTF-8 and `/` is not escaped.
    static func string(_ s: String) -> String {
        var out = "\""
        for u in s.unicodeScalars {
            switch u {
            case "\"": out += "\\\""
            case "\\": out += "\\\\"
            case "\n": out += "\\n"
            case "\t": out += "\\t"
            case _ where u.value < 0x20: out += String(format: "\\u%04x", u.value)
            default: out.unicodeScalars.append(u)
            }
        }
        return out + "\""
    }

    // MARK: Decoding

    static func decode(_ data: Data) throws(DecodeError) -> AlarmStoreFile {
        guard let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { throw .notJSON }
        guard let version = root["schemaVersion"] as? Int else { throw .missing("schemaVersion") }
        if version > AlarmStoreFile.currentSchemaVersion { throw .newerSchema(version) }
        guard let alarms = root["alarms"] as? [[String: Any]] else { throw .missing("alarms") }
        guard let sounds = root["sounds"] as? [[String: Any]] else { throw .missing("sounds") }
        var file = AlarmStoreFile(schemaVersion: version)
        for a in alarms { file.alarms.append(try alarm(a)) }
        for s in sounds { file.sounds.append(try sound(s)) }
        return file
    }

    private static func alarm(_ o: [String: Any]) throws(DecodeError) -> MellowAlarm {
        let id = try uuid(o, "id")
        let hour = try int(o, "hour"), minute = try int(o, "minute")
        guard let days = o["repeatDays"] as? [String] else { throw .missing("repeatDays") }
        var repeatDays: [Weekday] = []
        for d in days {
            guard let w = Weekday(rawValue: d) else { throw .badValue("repeatDays") }
            repeatDays.append(w)
        }
        let stateName = try str(o, "state")
        let reason = try optStr(o, "blockedReason").map { (r: String) throws(DecodeError) -> BlockedReason in
            guard let b = BlockedReason(rawValue: r) else { throw .badValue("blockedReason") }
            return b
        }
        let state: AlarmState
        switch (stateName, reason) {
        case ("armed", nil): state = .armed
        case ("userOff", nil): state = .userOff
        case ("blocked", let r?): state = .blocked(r)
        default: throw .badValue("state")
        }
        let alarm = MellowAlarm(
            id: id, hour: hour, minute: minute, repeatDays: Array(Set(repeatDays)).sorted(),
            label: try optStr(o, "label"), soundId: try str(o, "soundId"), state: state,
            blockedSoundName: try optStr(o, "blockedSoundName"),
            nextFireAt: try optStr(o, "nextFireAt").map { (s: String) throws(DecodeError) -> Date in try date(s, "nextFireAt") },
            createdAt: try date(try str(o, "createdAt"), "createdAt"),
            updatedAt: try date(try str(o, "updatedAt"), "updatedAt"))
        guard alarm.isValid else { throw .badValue("alarm \(id)") }
        return alarm
    }

    private static func sound(_ o: [String: Any]) throws(DecodeError) -> ImportedSound {
        ImportedSound(id: try uuid(o, "id"), displayName: try str(o, "displayName"), fileName: try str(o, "fileName"),
                      durationMs: try int(o, "durationMs"), createdAt: try date(try str(o, "createdAt"), "createdAt"))
    }

    private static func str(_ o: [String: Any], _ k: String) throws(DecodeError) -> String {
        guard let v = o[k] as? String else { throw .missing(k) }
        return v
    }

    private static func optStr(_ o: [String: Any], _ k: String) throws(DecodeError) -> String? {
        guard let v = o[k] else { throw .missing(k) }
        if v is NSNull { return nil }
        guard let s = v as? String else { throw .badValue(k) }
        return s
    }

    private static func int(_ o: [String: Any], _ k: String) throws(DecodeError) -> Int {
        guard let n = o[k] as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID() else { throw .missing(k) }
        return n.intValue
    }

    private static func uuid(_ o: [String: Any], _ k: String) throws(DecodeError) -> UUID {
        guard let u = UUID(uuidString: try str(o, k)) else { throw .badValue(k) }
        return u
    }

    private static func date(_ s: String, _ k: String) throws(DecodeError) -> Date {
        guard let d = Timestamp.parse(s) else { throw .badValue(k) }
        return d
    }
}
