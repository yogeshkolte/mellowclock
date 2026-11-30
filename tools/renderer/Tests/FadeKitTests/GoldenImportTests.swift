import Foundation
import Testing
@testable import FadeKit

/// Runs every case in spec/golden/import_cases through the whole import (steps 1–12)
/// and compares with expected.json, which make_golden.py computed from the formula.
@Suite struct GoldenImportTests {
    struct Expected: Decodable {
        var input: String?
        var outcome: String
        var trimOffsetMs: Double?
        var loudnessLufs: Double?
        var envelopeDb: [Double]?
        var envelopeDbAndroid: [Double]?
        var generateBytes: Int?
    }

    static var caseNames: [String] {
        let dir = Repo.spec.appending(path: "golden/import_cases")
        let names = (try? FileManager.default.contentsOfDirectory(atPath: dir.path)) ?? []
        return names.filter { FileManager.default.fileExists(atPath: dir.appending(path: "\($0)/expected.json").path) }.sorted()
    }

    @Test(arguments: caseNames, [Platform.ios, Platform.android])
    func importCase(_ name: String, _ platform: Platform) async throws {
        let spec = try Repo.loadSpec()
        let dir = Repo.spec.appending(path: "golden/import_cases/\(name)")
        let exp = try JSONDecoder().decode(Expected.self, from: Data(contentsOf: dir.appending(path: "expected.json")))
        let tmp = FileManager.default.temporaryDirectory.appending(path: "golden_\(UUID())")
        try FileManager.default.createDirectory(at: tmp, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tmp) }

        var input = dir.appending(path: exp.input ?? "input")
        if let n = exp.generateBytes {
            input = tmp.appending(path: "big.wav")
            FileManager.default.createFile(atPath: input.path, contents: nil)
            let h = try FileHandle(forWritingTo: input)
            try h.truncate(atOffset: UInt64(n))
            try h.close()
        }
        let output = tmp.appending(path: "out.wav")

        do {
            let trim = try await Importer.importFile(at: input, to: output, spec: spec, platform: platform)
            #expect(exp.outcome == "accepted", "\(name): accepted but expected \(exp.outcome)")
            guard exp.outcome == "accepted" else { return }
            let (y, rate) = try #require(WavIO.readPcm16Mono(url: output))
            #expect(abs(trim - (exp.trimOffsetMs ?? 0)) <= 10, "trim \(trim)")
            // Loudness is set before the fade, so measure the hold (iOS) or the whole clip (Android).
            let hold = platform == .ios ? Array(y[(25 * rate)..<(28 * rate)]) : y
            let l = AudioProcessing.measureLoudnessLUFS(hold, sampleRate: rate)
            #expect(abs(l - (exp.loudnessLufs ?? spec.loudnessLufs)) <= 0.5, "loudness \(l)")
            let envelope = try #require(platform == .ios ? exp.envelopeDb : exp.envelopeDbAndroid)
            let holdDb = AudioProcessing.rmsDb(y, sampleRate: rate, from: spec.rampSeconds + 1,
                                               to: spec.clipSeconds - spec.iosEndReleaseMs / 1000)
            for k in 0..<envelope.count {
                let got = AudioProcessing.rmsDb(y, sampleRate: rate, from: Double(k), to: Double(k + 1)) - holdDb
                #expect(abs(got - envelope[k]) <= 1, "\(name) second \(k): \(got) vs \(envelope[k])")
            }
        } catch let error as ImportRejection {
            #expect(error.rawValue == exp.outcome, "\(name): got \(error.rawValue), expected \(exp.outcome)")
        }
    }
}
