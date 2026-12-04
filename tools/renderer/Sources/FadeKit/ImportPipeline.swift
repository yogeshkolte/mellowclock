import Foundation

/// One code per rejection, shared with Android through spec/PARITY.md.
public enum ImportRejection: String, Error, Sendable, CaseIterable {
    case tooLarge, capReached, unreadable, drm, silent, tooShort, verifyFailed
}

public enum Platform: Sendable { case ios, android }

/// Import steps 4–10 on decoded audio. Steps 1–3 (size, copy, decode) and 11–12
/// (encode, verify) involve files; see `WavIO` and `Importer`.
public enum ImportPipeline {
    public struct Output: Sendable {
        public var samples: [Float]      // mono, spec.sampleRateHz, clipSeconds long
        public var trimOffsetMs: Double  // leading silence removed, in milliseconds
    }

    public static func process(channels: [[Float]], sampleRate: Int, spec: FadeSpec, platform: Platform) throws(ImportRejection) -> Output {
        let rate = spec.sampleRateHz
        // 4. Downmix and resample.
        let mono = AudioProcessing.resample(AudioProcessing.downmixToMono(channels), from: sampleRate, to: rate)
        // 5–6. Trim and check.
        if AudioProcessing.isSilent(mono, thresholdDbfs: spec.silenceThresholdDbfs) { throw .silent }
        let (trimmed, offset) = AudioProcessing.trimLeadingSilence(mono, thresholdDbfs: spec.silenceThresholdDbfs)
        if Double(trimmed.count) / Double(rate) < spec.minSecondsAfterTrim { throw .tooShort }
        // 7. Excerpt, with extra room for the loop crossfade that step 9 removes.
        let fade = Int((spec.loopCrossfadeMs / 1000 * Double(rate)).rounded())
        let clip = AudioProcessing.excerpt(trimmed, samples: spec.clipSamples + fade, crossfadeSamples: fade)
        // 8. Normalise.
        let normalised = AudioProcessing.normalise(clip, spec: spec)
        // 9. Make loopable (clipSeconds long afterwards).
        var out = AudioProcessing.makeLoopable(normalised, crossfadeSamples: fade)
        // 10. iOS only: bake in the fade.
        if platform == .ios { out = AudioProcessing.applyFade(out, spec: spec) }
        return Output(samples: out, trimOffsetMs: Double(offset) / Double(rate) * 1000)
    }
}

/// The whole import, file to file (steps 1–12), as both apps run it.
public enum Importer {
    /// - Parameters:
    ///   - usedBytes: bytes already used by imported sounds (for the cap check).
    /// - Returns: the trim offset in milliseconds.
    @discardableResult
    public static func importFile(at input: URL, to output: URL, spec: FadeSpec, platform: Platform, usedBytes: Int = 0) async throws(ImportRejection) -> Double {
        // 1. Size and cap.
        let size = (try? FileManager.default.attributesOfItem(atPath: input.path)[.size] as? Int) ?? 0
        if size > spec.maxImportBytes { throw .tooLarge }
        let outBytes = 44 + spec.clipSamples * 2
        if usedBytes + outBytes > spec.importCapBytes { throw .capReached }
        // 2–3. Copy-in is the app's job; decode here.
        let decoded = try await WavIO.decode(url: input, maxSeconds: spec.maxDecodeSeconds)
        // 4–10.
        let result = try ImportPipeline.process(channels: decoded.channels, sampleRate: decoded.sampleRate, spec: spec, platform: platform)
        // 11. Encode.
        do { try WavIO.encodeWav(result.samples, sampleRate: spec.sampleRateHz, to: output) } catch { throw .verifyFailed }
        // 12. Verify.
        guard WavIO.verify(url: output, spec: spec) else {
            try? FileManager.default.removeItem(at: output)
            throw .verifyFailed
        }
        return result.trimOffsetMs
    }
}

/// Makes a stem from a source whose fade is built in (the bundled ElevenLabs sounds). Unlike an
/// import, it keeps the quiet start (no trim, the clip starts at 0 s) and does not crossfade the
/// end into the start, which would put a burst of the loud end at the start of the alarm. Instead
/// the last `iosEndReleaseMs` fade to silence, so the loop restarts cleanly from the quiet start.
/// A source with no fade of its own can be given one with `addFadeFromDb` over `addFadeSeconds`
/// (gain rises in a straight line in dB to 0 dB).
public enum BuiltInFadeStem {
    public static func process(channels: [[Float]], sampleRate: Int, spec: FadeSpec,
                               addFadeFromDb: Double? = nil, addFadeSeconds: Double = 24) -> [Float] {
        let rate = spec.sampleRateHz
        let mono = AudioProcessing.resample(AudioProcessing.downmixToMono(channels), from: sampleRate, to: rate)
        var clip = Array(mono.prefix(spec.clipSamples))
        clip += [Float](repeating: 0, count: spec.clipSamples - clip.count)
        if let from = addFadeFromDb {
            for i in clip.indices {
                let t = Double(i) / Double(rate)
                if t >= addFadeSeconds { break }
                clip[i] *= Float(dbToAmp(from * (1 - t / addFadeSeconds)))
            }
        }
        var out = AudioProcessing.normalise(clip, spec: spec)
        let release = Int(spec.iosEndReleaseMs / 1000 * Double(rate))
        for k in 0..<min(release, out.count) {
            out[out.count - 1 - k] *= Float(k) / Float(release)
        }
        return out
    }

    public static func makeStem(from input: URL, to output: URL, spec: FadeSpec, addFadeFromDb: Double? = nil,
                                addFadeSeconds: Double = 24) async throws {
        let decoded = try await WavIO.decode(url: input, maxSeconds: spec.maxDecodeSeconds)
        let x = process(channels: decoded.channels, sampleRate: decoded.sampleRate, spec: spec,
                        addFadeFromDb: addFadeFromDb, addFadeSeconds: addFadeSeconds)
        try WavIO.encodeWav(x, sampleRate: spec.sampleRateHz, to: output)
        guard WavIO.verify(url: output, spec: spec) else { throw ImportRejection.verifyFailed }
    }
}
