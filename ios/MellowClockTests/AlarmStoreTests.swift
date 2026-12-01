import Foundation
import Testing
@testable import MellowClock

/// PAR-10: the same fixture runs in Android's AlarmStoreTest.
@MainActor
struct AlarmStoreTests {
    private func golden() throws -> Data {
        let url = try #require(Bundle(for: FakeScheduler.self).url(forResource: "alarm_store_v1", withExtension: "json"))
        return try Data(contentsOf: url)
    }

    @Test("Decoding then encoding the golden store gives identical bytes")
    func roundTrip() throws {
        let data = try golden()
        let file = try AlarmStoreCodec.decode(data)
        #expect(file.alarms.count == 6)
        #expect(file.sounds.count == 2)
        #expect(file.alarms[3].state == .blocked(.absent))
        #expect(file.alarms[1].label == nil)
        #expect(AlarmStoreCodec.encode(file) == data)
    }

    @Test("Empty lists and escaping")
    func encodingRules() {
        #expect(String(decoding: AlarmStoreCodec.encode(.empty), as: UTF8.self)
                == "{\n  \"schemaVersion\": 1,\n  \"alarms\": [],\n  \"sounds\": []\n}\n")
        #expect(AlarmStoreCodec.string("a\"b\\c/d\ne\tf\u{1}é") == "\"a\\\"b\\\\c/d\\ne\\tf\\u0001é\"")
    }

    @Test("A missing file is an empty store; saving writes it atomically")
    func missingFile() throws {
        let s = Sandbox()
        #expect(try s.store.load() == .empty)
        var file = AlarmStoreFile.empty
        file.alarms = [T.alarm(7, 0)]
        try s.store.replace(file)
        let reread = AlarmStore(url: s.store.url)
        #expect(try reread.load() == file)
    }

    @Test("A file that can't be decoded is never overwritten")
    func corrupt() throws {
        let s = Sandbox()
        try Data("{not json".utf8).write(to: s.store.url)
        #expect(throws: AlarmStore.LoadError.self) { try s.store.load() }
        #expect(throws: AlarmStore.SaveError.self) { try s.store.replace(.empty) }
        #expect(try Data(contentsOf: s.store.url) == Data("{not json".utf8))
    }

    @Test("A newer schema version is refused")
    func newer() throws {
        let s = Sandbox()
        try Data("{\"schemaVersion\": 2, \"alarms\": [], \"sounds\": []}".utf8).write(to: s.store.url)
        #expect(throws: AlarmStore.LoadError.newerSchema(2)) { try s.store.load() }
    }
}
