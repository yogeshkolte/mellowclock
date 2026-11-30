import Foundation

/// One `spec/sound_catalog.json` entry.
public struct CatalogEntry: Codable, Sendable {
    public var id: String
    public var displayName: String
    public var stemFile: String
    public var stemSha256: String
    public var iosFile: String
    public var iosSha256: String
    public var androidRaw: String
    public var licence: String
    public var source: String
}

public enum RenderError: Error, CustomStringConvertible {
    case stemUnreadable(String)
    case stemFormat(String)
    case verifyFailed(String)

    public var description: String {
        switch self {
        case .stemUnreadable(let s): "stem can't be read: \(s)"
        case .stemFormat(let s): "stem is not mono 16-bit at the spec sample rate and clip length: \(s)"
        case .verifyFailed(let s): "rendered file failed verification: \(s)"
        }
    }
}

/// Renders a prepared stem into the iOS alarm file: normalise, bake in the fade, encode
/// (import steps 8, 10, 11), then verify (step 12). Stems are already loopable at
/// clipSeconds (spec/stems is prepared by hand), so step 9 is not applied again.
public enum Renderer {
    public static func render(stem: URL, spec: FadeSpec) throws -> Data {
        guard let (x, rate) = WavIO.readPcm16Mono(url: stem) else { throw RenderError.stemUnreadable(stem.lastPathComponent) }
        guard rate == spec.sampleRateHz, abs(x.count - spec.clipSamples) <= spec.sampleRateHz / 100 else {
            throw RenderError.stemFormat("\(stem.lastPathComponent): \(rate) Hz, \(Double(x.count) / Double(rate)) s")
        }
        let clip = Array(x.prefix(spec.clipSamples)) + [Float](repeating: 0, count: max(0, spec.clipSamples - x.count))
        let faded = AudioProcessing.applyFade(AudioProcessing.normalise(clip, spec: spec), spec: spec)
        return WavIO.wavData(faded, sampleRate: spec.sampleRateHz)
    }
}
