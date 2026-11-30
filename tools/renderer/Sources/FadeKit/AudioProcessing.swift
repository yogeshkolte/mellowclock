import Foundation

/// Pure functions on mono Float buffers, one per import step 4–10. No file I/O.
public enum AudioProcessing {

    // MARK: Step 4: downmix and resample

    /// Averages the channels.
    public static func downmixToMono(_ channels: [[Float]]) -> [Float] {
        guard let first = channels.first else { return [] }
        if channels.count == 1 { return first }
        let n = channels.map(\.count).min() ?? 0
        let scale = 1 / Float(channels.count)
        var out = [Float](repeating: 0, count: n)
        for ch in channels {
            for i in 0..<n { out[i] += ch[i] * scale }
        }
        return out
    }

    /// Band-limited resampling with a Blackman-windowed sinc (32 zero crossings each side).
    /// Deterministic: same input, same output on every machine.
    public static func resample(_ x: [Float], from: Int, to: Int) -> [Float] {
        if from == to || x.isEmpty { return x }
        let ratio = Double(to) / Double(from)
        let outCount = Int((Double(x.count) * ratio).rounded(.down))
        let cutoff = min(1.0, ratio) * 0.97          // a little below Nyquist
        let zeros = 32.0
        let halfWidth = zeros / cutoff                // in input samples
        var out = [Float](repeating: 0, count: outCount)
        let n = x.count
        for j in 0..<outCount {
            let center = Double(j) / ratio
            let lo = max(0, Int((center - halfWidth).rounded(.up)))
            let hi = min(n - 1, Int((center + halfWidth).rounded(.down)))
            if lo > hi { continue }
            var acc = 0.0
            for i in lo...hi {
                let d = Double(i) - center
                let arg = d * cutoff
                let sinc = arg == 0 ? 1.0 : sin(.pi * arg) / (.pi * arg)
                let w = 0.42 + 0.5 * cos(.pi * d / halfWidth) + 0.08 * cos(2 * .pi * d / halfWidth)
                acc += Double(x[i]) * sinc * w
            }
            out[j] = Float(acc * cutoff)
        }
        return out
    }

    // MARK: Steps 5–6: trim and check

    /// Drops leading samples below the threshold. Returns the trimmed buffer and the offset.
    public static func trimLeadingSilence(_ x: [Float], thresholdDbfs: Double) -> (buffer: [Float], offsetSamples: Int) {
        let th = Float(dbToAmp(thresholdDbfs))
        guard let i = x.firstIndex(where: { abs($0) >= th }) else { return ([], x.count) }
        return (Array(x[i...]), i)
    }

    /// True if no sample reaches the threshold.
    public static func isSilent(_ x: [Float], thresholdDbfs: Double) -> Bool {
        let th = Float(dbToAmp(thresholdDbfs))
        return !x.contains { abs($0) >= th }
    }

    // MARK: Step 7: excerpt

    /// The first `samples` samples. A shorter buffer is extended by looping it, with an
    /// equal-power crossfade of `crossfadeSamples` at each join.
    public static func excerpt(_ x: [Float], samples: Int, crossfadeSamples: Int) -> [Float] {
        if x.count >= samples { return Array(x.prefix(samples)) }
        guard !x.isEmpty else { return [] }
        let c = min(crossfadeSamples, x.count / 2)
        var out = x
        while out.count < samples {
            // Overlap the next copy's first c samples with out's last c samples.
            let start = out.count - c
            for i in 0..<c {
                let p = Double(i + 1) / Double(c + 1)
                let fadeOut = Float(cos(p * .pi / 2)), fadeIn = Float(sin(p * .pi / 2))
                out[start + i] = out[start + i] * fadeOut + x[i] * fadeIn
            }
            out.append(contentsOf: x[c...])
        }
        return Array(out.prefix(samples))
    }

    // MARK: Step 8: loudness and normalisation

    /// Integrated loudness (ITU-R BS.1770-4, mono): K-weighting, 400 ms blocks with 75%
    /// overlap, absolute gate -70 LUFS, relative gate -10 LU. Returns -inf for silence or
    /// a buffer shorter than one block.
    public static func measureLoudnessLUFS(_ x: [Float], sampleRate: Int) -> Double {
        let k = kWeight(x, sampleRate: Double(sampleRate))
        let block = Int(0.4 * Double(sampleRate)), step = Int(0.1 * Double(sampleRate))
        guard k.count >= block else { return -.infinity }
        var sq = [Double](repeating: 0, count: k.count + 1)        // prefix sums of squares
        for i in 0..<k.count { sq[i + 1] = sq[i] + k[i] * k[i] }
        var z: [Double] = []
        var s = 0
        while s + block <= k.count {
            z.append((sq[s + block] - sq[s]) / Double(block))
            s += step
        }
        func lufs(_ ms: Double) -> Double { -0.691 + 10 * log10(ms) }
        let abs = z.filter { $0 > 0 && lufs($0) > -70 }
        guard !abs.isEmpty else { return -.infinity }
        let rel = lufs(abs.reduce(0, +) / Double(abs.count)) - 10
        let gated = abs.filter { lufs($0) > rel }
        guard !gated.isEmpty else { return -.infinity }
        return lufs(gated.reduce(0, +) / Double(gated.count))
    }

    /// K-weighting: the BS.1770 high shelf (+4 dB at 1.5 kHz) then high pass (38 Hz),
    /// with coefficients designed for any sample rate (RBJ cookbook form).
    static func kWeight(_ x: [Float], sampleRate fs: Double) -> [Double] {
        func shelf() -> [Double] {
            let G = 4.0, Q = 1 / 2.0.squareRoot(), fc = 1500.0
            let A = pow(10, G / 40), w0 = 2 * .pi * fc / fs, alpha = sin(w0) / (2 * Q), c = cos(w0)
            let sA = 2 * A.squareRoot() * alpha
            return [A * ((A + 1) + (A - 1) * c + sA), -2 * A * ((A - 1) + (A + 1) * c), A * ((A + 1) + (A - 1) * c - sA),
                    (A + 1) - (A - 1) * c + sA, 2 * ((A - 1) - (A + 1) * c), (A + 1) - (A - 1) * c - sA]
        }
        func highPass() -> [Double] {
            let Q = 0.5, fc = 38.0
            let w0 = 2 * .pi * fc / fs, alpha = sin(w0) / (2 * Q), c = cos(w0)
            return [(1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha]
        }
        func biquad(_ x: [Double], _ k: [Double]) -> [Double] {
            let b0 = k[0] / k[3], b1 = k[1] / k[3], b2 = k[2] / k[3], a1 = k[4] / k[3], a2 = k[5] / k[3]
            var y = [Double](repeating: 0, count: x.count)
            var x1 = 0.0, x2 = 0.0, y1 = 0.0, y2 = 0.0
            for i in 0..<x.count {
                let v = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1; x1 = x[i]; y2 = y1; y1 = v
                y[i] = v
            }
            return y
        }
        return biquad(biquad(x.map(Double.init), shelf()), highPass())
    }

    /// True peak in dBTP, estimated with 4x oversampling.
    public static func truePeakDbtp(_ x: [Float]) -> Double {
        let up = resample(x, from: 1, to: 4)
        let peak = max(up.map { abs($0) }.max() ?? 0, x.map { abs($0) }.max() ?? 0)
        return ampToDb(Double(peak))
    }

    /// Gain to the loudness target, then a true-peak limiter at the ceiling.
    public static func normalise(_ x: [Float], spec: FadeSpec) -> [Float] {
        let l = measureLoudnessLUFS(x, sampleRate: spec.sampleRateHz)
        guard l.isFinite else { return x }
        let g = Float(dbToAmp(spec.loudnessLufs - l))
        return limitTruePeak(x.map { $0 * g }, ceilingDbtp: spec.truePeakDbtp, sampleRate: spec.sampleRateHz)
    }

    /// Look-ahead peak limiter on the 4x-oversampled peak: instant attack over a 5 ms
    /// look-ahead, 50 ms release. Repeats a few times if inter-sample peaks remain.
    static func limitTruePeak(_ x: [Float], ceilingDbtp: Double, sampleRate: Int) -> [Float] {
        let ceiling = Float(dbToAmp(ceilingDbtp))
        var y = x
        for _ in 0..<4 {
            let up = resample(y, from: 1, to: 4)
            var peak = [Float](repeating: 0, count: y.count)
            for i in 0..<y.count {
                var m = abs(y[i])
                for k in 0..<4 where 4 * i + k < up.count { m = max(m, abs(up[4 * i + k])) }
                peak[i] = m
            }
            if (peak.max() ?? 0) <= ceiling { return y }
            let need = peak.map { $0 > ceiling ? ceiling / $0 : 1 }
            let look = max(1, sampleRate / 200)
            let release = Float(exp(-1.0 / (0.05 * Double(sampleRate))))
            var gain = [Float](repeating: 1, count: y.count)
            var g: Float = 1
            for i in 0..<y.count {
                var target: Float = 1
                for k in i..<min(y.count, i + look) { target = min(target, need[k]) }
                g = target < g ? target : target + (g - target) * release
                gain[i] = g
            }
            for i in 0..<y.count { y[i] *= gain[i] * 0.999 }
        }
        return y
    }

    // MARK: Step 9: loop

    /// Crossfades the last `crossfadeSamples` into the start and drops them, so playback
    /// can jump from the last sample back to the first without a click. The result is
    /// `crossfadeSamples` shorter than the input.
    public static func makeLoopable(_ x: [Float], crossfadeSamples c: Int) -> [Float] {
        guard c > 0, x.count > 2 * c else { return x }
        let n = x.count
        var out = Array(x[0..<(n - c)])
        for i in 0..<c {
            let p = Double(i) / Double(c)
            let fadeIn = Float(sin(p * .pi / 2)), fadeOut = Float(cos(p * .pi / 2))
            out[i] = x[i] * fadeIn + x[n - c + i] * fadeOut
        }
        return out
    }

    // MARK: Step 10 (iOS): fade

    /// Multiplies the buffer by the iOS gain curve (start fade, ramp, end release).
    public static func applyFade(_ x: [Float], spec: FadeSpec) -> [Float] {
        let rate = Double(spec.sampleRateHz)
        return x.enumerated().map { i, s in s * Float(spec.iosGain(at: Double(i) / rate)) }
    }

    // MARK: Helpers for checks and tests

    /// RMS level in dB of samples [start, end) seconds.
    public static func rmsDb(_ x: [Float], sampleRate: Int, from start: Double, to end: Double) -> Double {
        let a = max(0, Int(start * Double(sampleRate))), b = min(x.count, Int(end * Double(sampleRate)))
        guard b > a else { return -.infinity }
        var ms = 0.0
        for i in a..<b { ms += Double(x[i]) * Double(x[i]) }
        return 10 * log10(ms / Double(b - a))
    }
}
