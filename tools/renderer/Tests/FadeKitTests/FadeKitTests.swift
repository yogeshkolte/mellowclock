import Foundation
import Testing
@testable import FadeKit

/// Repository paths, found from this file's location.
enum Repo {
    static let root = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        .deletingLastPathComponent().deletingLastPathComponent()
    static let spec = root.appending(path: "spec")
    static func loadSpec() throws -> FadeSpec { try FadeSpec.load(from: spec.appending(path: "fade_spec_v1.json")) }
}

func sine(_ freq: Double, seconds: Double, rate: Int, level: Float) -> [Float] {
    (0..<Int(seconds * Double(rate))).map { level * Float(sin(2 * .pi * freq * Double($0) / Double(rate))) }
}

@Suite struct FadeSpecTests {
    @Test func gainMatchesFormula() throws {
        let spec = try Repo.loadSpec()
        for i in 0...96 {
            let t = Double(i) / 4
            let formula = t >= spec.rampSeconds ? 0 : spec.floorDb * (1 - t / spec.rampSeconds)
            #expect(abs(spec.gainDb(at: t) - formula) <= 0.1, "t = \(t)")
        }
        #expect(spec.gainDb(at: -1) == spec.floorDb)
        #expect(spec.gainDb(at: 100) == 0)
    }

    @Test func tableMatchesGoldenCsv() throws {
        let spec = try Repo.loadSpec()
        let csv = try String(contentsOf: Repo.spec.appending(path: "golden/fade_gain_v1.csv"), encoding: .utf8)
        let rows = csv.split(separator: "\n").dropFirst().map { $0.split(separator: ",") }
        #expect(rows.count == spec.table.count)
        for r in rows {
            let t = Double(r[0])!, db = Double(r[1])!
            #expect(abs(spec.gainDb(at: t) - db) < 1e-4)
        }
    }

    @Test func iosGainHasStartFadeAndEndRelease() throws {
        let spec = try Repo.loadSpec()
        #expect(spec.iosGain(at: 0) == 0)
        #expect(abs(ampToDb(spec.iosGain(at: 26)) - 0) < 1e-9)
        let end = ampToDb(spec.iosGain(at: spec.clipSeconds - 1e-6))
        #expect(abs(end - spec.floorDb) < 0.1, "the end release dips to the floor: \(end)")
    }
}

@Suite struct AudioProcessingTests {
    @Test func loudnessOfReferenceSine() {
        // BS.1770: a 1 kHz sine with peak 0.1 (-20 dBFS) measures about -23.0 LUFS.
        for rate in [24000, 48000] {
            let l = AudioProcessing.measureLoudnessLUFS(sine(1000, seconds: 10, rate: rate, level: 0.1), sampleRate: rate)
            #expect(abs(l - -23.01) < 0.2, "\(rate) Hz: \(l)")
        }
        #expect(AudioProcessing.measureLoudnessLUFS([Float](repeating: 0, count: 48000), sampleRate: 24000) == -.infinity)
    }

    @Test func resampleKeepsLevelAndLength() {
        let x = sine(1000, seconds: 2, rate: 44100, level: 0.5)
        let y = AudioProcessing.resample(x, from: 44100, to: 24000)
        #expect(y.count == 48000)
        let a = AudioProcessing.rmsDb(x, sampleRate: 44100, from: 0.5, to: 1.5)
        let b = AudioProcessing.rmsDb(y, sampleRate: 24000, from: 0.5, to: 1.5)
        #expect(abs(a - b) < 0.1)
    }

    @Test func resampleRemovesContentAboveNewNyquist() {
        let y = AudioProcessing.resample(sine(15000, seconds: 1, rate: 48000, level: 0.5), from: 48000, to: 24000)
        #expect(AudioProcessing.rmsDb(y, sampleRate: 24000, from: 0.2, to: 0.8) < -60)
    }

    @Test func trimAndSilence() {
        let x = [Float](repeating: 0, count: 100) + [0.5, 0.2]
        let (t, off) = AudioProcessing.trimLeadingSilence(x, thresholdDbfs: -50)
        #expect(off == 100 && t.count == 2)
        #expect(AudioProcessing.isSilent([0.001, -0.002], thresholdDbfs: -50))
        #expect(!AudioProcessing.isSilent([0.001, 0.01], thresholdDbfs: -50))
    }

    @Test func excerptLoopsShortInput() {
        let x = sine(440, seconds: 5, rate: 24000, level: 0.5)
        let y = AudioProcessing.excerpt(x, samples: 24000 * 30, crossfadeSamples: 3600)
        #expect(y.count == 24000 * 30)
        #expect(Array(y.prefix(1000)) == Array(x.prefix(1000)))
    }

    @Test func loopSeamIsSmooth() throws {
        let spec = try Repo.loadSpec()
        // Noise-like content: the seam must still be continuous.
        var seed: UInt64 = 1
        let x: [Float] = (0..<(spec.clipSamples + 3600)).map { _ in
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Float(Int64(bitPattern: seed >> 11) % 1000) / 4000
        }
        let smooth = AudioProcessing.resample(AudioProcessing.resample(x, from: 4, to: 1), from: 1, to: 4)
        let y = AudioProcessing.makeLoopable(Array(smooth.prefix(spec.clipSamples + 3600)), crossfadeSamples: 3600)
        let peak = y.map { abs($0) }.max()!
        var maxStep: Float = 0
        for i in 1..<y.count { maxStep = max(maxStep, abs(y[i] - y[i - 1])) }
        let seam = abs(y[0] - y[y.count - 1])
        #expect(seam <= max(maxStep, peak * Float(dbToAmp(-40))), "seam \(seam) vs largest in-clip step \(maxStep)")
    }

    @Test func normaliseHitsTargetAndCeiling() throws {
        let spec = try Repo.loadSpec()
        for level: Float in [0.01, 0.3, 0.999] {
            let y = AudioProcessing.normalise(sine(1000, seconds: 10, rate: 24000, level: level), spec: spec)
            #expect(abs(AudioProcessing.measureLoudnessLUFS(y, sampleRate: 24000) - spec.loudnessLufs) < 0.5)
            #expect(AudioProcessing.truePeakDbtp(y) <= spec.truePeakDbtp + 0.05)
        }
    }

    @Test func limiterCatchesHotTransients() throws {
        let spec = try Repo.loadSpec()
        // Mostly quiet with loud clicks: reaching -16 LUFS pushes the clicks over -1 dBTP.
        var x = sine(1000, seconds: 10, rate: 24000, level: 0.02)
        for k in stride(from: 1000, to: x.count, by: 12000) { x[k] = 0.9; x[k + 1] = -0.9 }
        let y = AudioProcessing.normalise(x, spec: spec)
        #expect(AudioProcessing.truePeakDbtp(y) <= spec.truePeakDbtp + 0.05)
    }
}

@Suite struct WavIOTests {
    @Test func encodeIsDeterministicAndReadable() throws {
        let x = sine(500, seconds: 1, rate: 24000, level: 0.5)
        let a = WavIO.wavData(x, sampleRate: 24000), b = WavIO.wavData(x, sampleRate: 24000)
        #expect(a == b && a.count == 44 + 48000)
        let url = FileManager.default.temporaryDirectory.appending(path: "fadekit_\(UUID()).wav")
        try a.write(to: url)
        defer { try? FileManager.default.removeItem(at: url) }
        let (y, rate) = try #require(WavIO.readPcm16Mono(url: url))
        #expect(rate == 24000 && y.count == x.count)
        #expect(zip(x, y).allSatisfy { abs($0 - $1) < 1.0 / 32767 + 1e-6 })
    }
}

/// Each stem in spec/stems renders to a file whose 1 s envelope matches the golden
/// envelope from make_golden.py (shape compared relative to the hold, ±1 dB per window).
@Suite struct RenderedStemTests {
    static var stemIds: [String] {
        let url = Repo.spec.appending(path: "sound_catalog.json")
        guard let d = try? Data(contentsOf: url), let c = try? JSONDecoder().decode([CatalogEntry].self, from: d) else { return [] }
        return c.filter { FileManager.default.fileExists(atPath: Repo.spec.appending(path: $0.stemFile).path) }.map(\.id)
    }

    @Test(arguments: stemIds)
    func renderedEnvelopeMatchesGolden(_ id: String) throws {
        let spec = try Repo.loadSpec()
        let catalog = try JSONDecoder().decode([CatalogEntry].self, from: Data(contentsOf: Repo.spec.appending(path: "sound_catalog.json")))
        let e = try #require(catalog.first { $0.id == id })
        let data = try Renderer.render(stem: Repo.spec.appending(path: e.stemFile), spec: spec)
        #expect(data == (try Renderer.render(stem: Repo.spec.appending(path: e.stemFile), spec: spec)), "render is deterministic")
        let url = FileManager.default.temporaryDirectory.appending(path: "render_\(UUID()).wav")
        try data.write(to: url)
        defer { try? FileManager.default.removeItem(at: url) }
        let (y, rate) = try #require(WavIO.readPcm16Mono(url: url))
        let csv = try String(contentsOf: Repo.spec.appending(path: "golden/envelope_\(id)_v1.csv"), encoding: .utf8)
        let golden = csv.split(separator: "\n").dropFirst().map { Double($0.split(separator: ",")[1])! }
        let ref = 26
        let offset = AudioProcessing.rmsDb(y, sampleRate: rate, from: Double(ref), to: Double(ref + 1)) - golden[ref]
        for (k, g) in golden.enumerated() {
            let got = AudioProcessing.rmsDb(y, sampleRate: rate, from: Double(k), to: Double(k + 1)) - offset
            #expect(abs(got - g) <= 1, "\(id) second \(k): \(got) vs \(g)")
        }
    }
}

/// Stems from sources with the fade built in keep their quiet start and fade out at the end.
@Suite struct BuiltInFadeStemTests {
    @Test func keepsTheStartAndFadesTheEnd() throws {
        let spec = try Repo.loadSpec()
        let rate = 48_000
        // 1 s of silence, then a steady tone for 31 s: the silence must not be trimmed.
        let src = [Float](repeating: 0, count: rate) + sine(440, seconds: 31, rate: rate, level: 0.3)
        let out = BuiltInFadeStem.process(channels: [src], sampleRate: rate, spec: spec)
        #expect(out.count == spec.clipSamples)
        let r = spec.sampleRateHz
        #expect(AudioProcessing.rmsDb(out, sampleRate: r, from: 0, to: 0.9) < -90, "the silent start is kept")
        let hold = AudioProcessing.rmsDb(out, sampleRate: r, from: 10, to: 20)
        #expect(AudioProcessing.rmsDb(out, sampleRate: r, from: spec.clipSeconds - 0.05, to: spec.clipSeconds) < hold - 25,
                "the end fades to silence, so the loop restarts quietly")
        #expect(out.prefix(r / 2).allSatisfy { $0 == 0 }, "no burst of the end at the start")
    }

    @Test func addsAFadeWhenAsked() throws {
        let spec = try Repo.loadSpec()
        let rate = 24_000
        let src = sine(440, seconds: 30, rate: rate, level: 0.3)
        let out = BuiltInFadeStem.process(channels: [src], sampleRate: rate, spec: spec, addFadeFromDb: -24, addFadeSeconds: 24)
        let hold = AudioProcessing.rmsDb(out, sampleRate: rate, from: 25, to: 28)
        #expect(abs(AudioProcessing.rmsDb(out, sampleRate: rate, from: 0, to: 0.5) - (hold - 23.75)) < 1)
        #expect(abs(AudioProcessing.rmsDb(out, sampleRate: rate, from: 11.75, to: 12.25) - (hold - 12)) < 1)
    }
}
