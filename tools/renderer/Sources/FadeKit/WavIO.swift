import AVFoundation
import CryptoKit
import Foundation

public enum WavIO {
    public struct Decoded: Sendable {
        public var channels: [[Float]]
        public var sampleRate: Int
    }

    /// Decodes any file AVFoundation reads (MP3, AAC/M4A, WAV, AIFF, FLAC), keeping at most
    /// `maxSeconds`. Throws `.drm` for copy-protected files and `.unreadable` otherwise.
    public static func decode(url: URL, maxSeconds: Double) async throws(ImportRejection) -> Decoded {
        let asset = AVURLAsset(url: url)
        if (try? await asset.load(.hasProtectedContent)) == true { throw .drm }
        let file: AVAudioFile
        do { file = try AVAudioFile(forReading: url, commonFormat: .pcmFormatFloat32, interleaved: false) } catch { throw .unreadable }
        let format = file.processingFormat
        let rate = Int(format.sampleRate.rounded())
        let channelCount = Int(format.channelCount)
        guard rate > 0, channelCount > 0 else { throw .unreadable }
        let limit = AVAudioFrameCount(min(Double(file.length), maxSeconds * format.sampleRate))
        var channels = [[Float]](repeating: [], count: channelCount)
        let chunk: AVAudioFrameCount = 65_536
        var read: AVAudioFrameCount = 0
        while read < limit {
            guard let buf = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: min(chunk, limit - read)) else { throw .unreadable }
            do { try file.read(into: buf, frameCount: min(chunk, limit - read)) } catch { throw .unreadable }
            if buf.frameLength == 0 { break }
            for c in 0..<channelCount {
                channels[c].append(contentsOf: UnsafeBufferPointer(start: buf.floatChannelData![c], count: Int(buf.frameLength)))
            }
            read += buf.frameLength
        }
        guard read > 0 else { throw .unreadable }
        return Decoded(channels: channels, sampleRate: rate)
    }

    /// Writes mono 16-bit LPCM with a plain 44-byte header. Byte-for-byte deterministic.
    public static func encodeWav(_ x: [Float], sampleRate: Int, to url: URL) throws {
        try wavData(x, sampleRate: sampleRate).write(to: url, options: .atomic)
    }

    public static func wavData(_ x: [Float], sampleRate: Int) -> Data {
        var d = Data()
        func u32(_ v: UInt32) { withUnsafeBytes(of: v.littleEndian) { d.append(contentsOf: $0) } }
        func u16(_ v: UInt16) { withUnsafeBytes(of: v.littleEndian) { d.append(contentsOf: $0) } }
        let dataBytes = UInt32(x.count * 2)
        d.append(contentsOf: Array("RIFF".utf8)); u32(36 + dataBytes)
        d.append(contentsOf: Array("WAVE".utf8))
        d.append(contentsOf: Array("fmt ".utf8)); u32(16); u16(1); u16(1)
        u32(UInt32(sampleRate)); u32(UInt32(sampleRate * 2)); u16(2); u16(16)
        d.append(contentsOf: Array("data".utf8)); u32(dataBytes)
        d.reserveCapacity(d.count + x.count * 2)
        for s in x {
            let v = Int16(max(-32768, min(32767, (Double(s) * 32767).rounded())))
            u16(UInt16(bitPattern: v))
        }
        return d
    }

    /// Reads a mono 16-bit WAV written by `encodeWav`. Returns nil if the header is not that.
    public static func readPcm16Mono(url: URL) -> (samples: [Float], sampleRate: Int)? {
        guard let d = try? Data(contentsOf: url), d.count >= 44 else { return nil }
        func u32(_ o: Int) -> UInt32 { d[o..<o + 4].withUnsafeBytes { $0.loadUnaligned(as: UInt32.self) }.littleEndian }
        func u16(_ o: Int) -> UInt16 { d[o..<o + 2].withUnsafeBytes { $0.loadUnaligned(as: UInt16.self) }.littleEndian }
        guard d.prefix(4) == Data("RIFF".utf8), d[8..<12] == Data("WAVE".utf8),
              u16(20) == 1, u16(22) == 1, u16(34) == 16, d[36..<40] == Data("data".utf8) else { return nil }
        let n = min(Int(u32(40)), d.count - 44) / 2
        var out = [Float](repeating: 0, count: n)
        d.withUnsafeBytes { raw in
            for i in 0..<n {
                out[i] = Float(Int16(bitPattern: raw.loadUnaligned(fromByteOffset: 44 + 2 * i, as: UInt16.self).littleEndian)) / 32767
            }
        }
        return (out, Int(u32(24)))
    }

    /// Step 12: decode again and check length (±10 ms), peak below 0 dBFS, and not silent.
    public static func verify(url: URL, spec: FadeSpec) -> Bool {
        guard let (x, rate) = readPcm16Mono(url: url), rate == spec.sampleRateHz else { return false }
        let lengthOK = abs(Double(x.count) / Double(rate) - spec.clipSeconds) <= 0.010
        let peak = x.map { abs($0) }.max() ?? 0
        return lengthOK && peak < 1 && !AudioProcessing.isSilent(x, thresholdDbfs: spec.silenceThresholdDbfs)
    }

    public static func sha256Hex(_ data: Data) -> String {
        SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }
}
