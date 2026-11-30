import Foundation

/// `spec/fade_spec_v1.json`: the single definition of the fade and of every import threshold.
public struct FadeSpec: Codable, Sendable, Equatable {
    public struct Point: Codable, Sendable, Equatable {
        public var t: Double
        public var gainDb: Double
    }

    public var version: Int
    public var rampSeconds: Double
    public var floorDb: Double
    public var curve: String
    public var table: [Point]
    public var androidShaperPoints: Int
    public var clipSeconds: Double
    public var iosStartFadeMs: Double
    public var iosEndReleaseMs: Double
    public var sampleRateHz: Int
    public var channels: Int
    public var bitDepth: Int
    public var loudnessLufs: Double
    public var truePeakDbtp: Double
    public var normaliseRule: String
    public var silenceThresholdDbfs: Double
    public var minSecondsAfterTrim: Double
    public var maxDecodeSeconds: Double
    public var loopCrossfadeMs: Double
    public var maxImportBytes: Int
    public var importCapBytes: Int

    public static func load(from url: URL) throws -> FadeSpec {
        try JSONDecoder().decode(FadeSpec.self, from: Data(contentsOf: url))
    }

    /// Ramp gain in dB at `t` seconds after the alarm time: linear interpolation of the table.
    public func gainDb(at t: Double) -> Double {
        guard let first = table.first, let last = table.last else { return 0 }
        if t <= first.t { return first.gainDb }
        if t >= last.t { return last.gainDb }
        var lo = 0, hi = table.count - 1
        while hi - lo > 1 {
            let mid = (lo + hi) / 2
            if table[mid].t <= t { lo = mid } else { hi = mid }
        }
        let a = table[lo], b = table[hi]
        return a.gainDb + (b.gainDb - a.gainDb) * (t - a.t) / (b.t - a.t)
    }

    /// Ramp gain as an amplitude factor.
    public func amplitude(at t: Double) -> Double { dbToAmp(gainDb(at: t)) }

    /// Full gain of the iOS file at `t`: ramp, short start fade (no click at each loop start)
    /// and end release toward the floor (the loop sounds like a dip, not a cut).
    public func iosGain(at t: Double) -> Double {
        var g = amplitude(at: t)
        let s = iosStartFadeMs / 1000
        if t < s { g *= t / s }
        let r = iosEndReleaseMs / 1000
        if t > clipSeconds - r {
            let frac = (t - (clipSeconds - r)) / r
            g *= 1 + (dbToAmp(floorDb) - 1) * frac
        }
        return g
    }

    public var clipSamples: Int { Int((clipSeconds * Double(sampleRateHz)).rounded()) }
}

@inlinable public func dbToAmp(_ db: Double) -> Double { pow(10, db / 20) }
@inlinable public func ampToDb(_ a: Double) -> Double { a > 0 ? 20 * log10(a) : -.infinity }
