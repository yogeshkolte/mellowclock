#!/usr/bin/env python3
"""Writes spec/golden/ from spec/fade_spec_v1.json, using the formula only.

This script is the independent reference: it never calls FadeKit or any app
code, so tests compare the apps against the formula, not against themselves.
Python 3 standard library only (wave, math, json, struct), so it runs on any CI.

Outputs:
  spec/golden/fade_gain_v1.csv            gain (dB, amplitude) every 0.5 s, 0-24 s
  spec/golden/android_shaper_v1.csv       the 16 VolumeShaper points for an on-time start
  spec/golden/envelope_<id>_v1.csv        expected 1 s RMS envelope of each rendered iOS
                                          file (only for stems that exist in spec/stems/)
  spec/golden/import_cases/<case>/        input file + expected.json

Usage:
  python3 tools/golden/make_golden.py          write the files
  python3 tools/golden/make_golden.py --check  recompute and fail if anything differs
"""
import json
import math
import os
import struct
import sys
import tempfile
import wave

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SPEC = os.path.join(ROOT, "spec", "fade_spec_v1.json")
CATALOG = os.path.join(ROOT, "spec", "sound_catalog.json")
STEMS = os.path.join(ROOT, "spec")  # stemFile paths in the catalog are relative to spec/


def load_spec():
    with open(SPEC) as f:
        return json.load(f)


def gain_db(spec, t):
    T, F = spec["rampSeconds"], spec["floorDb"]
    if t <= 0:
        return float(F)
    if t >= T:
        return 0.0
    return F * (1 - t / T)


def amp(db):
    return 10 ** (db / 20)


def fmt(x):
    """Fixed formatting so --check compares text exactly. Avoids '-0.0000'."""
    s = f"{x:.4f}"
    return "0.0000" if s == "-0.0000" else s


def ios_gain(spec, t, clip):
    """Full iOS gain at time t: ramp, 10 ms start fade, end release toward the floor."""
    g = amp(gain_db(spec, t))
    s = spec["iosStartFadeMs"] / 1000
    if t < s:
        g *= t / s
    r = spec["iosEndReleaseMs"] / 1000
    if t > clip - r:
        frac = (t - (clip - r)) / r
        g *= 1 + (amp(spec["floorDb"]) - 1) * frac
    return g


# ---------------------------------------------------------------- gain tables

def gain_csv(spec):
    lines = ["t_seconds,gain_db,amplitude"]
    for i in range(int(spec["rampSeconds"] * 2) + 1):
        t = i / 2
        lines.append(f"{t:.1f},{fmt(gain_db(spec, t))},{amp(gain_db(spec, t)):.6f}")
    return "\n".join(lines) + "\n"


def shaper_csv(spec):
    n = spec["androidShaperPoints"]
    T = spec["rampSeconds"]
    lines = ["index,time_fraction,t_seconds,gain_db,volume"]
    for i in range(n):
        x = i / (n - 1)
        t = x * T
        lines.append(f"{i},{x:.6f},{t:.4f},{fmt(gain_db(spec, t))},{amp(gain_db(spec, t)):.6f}")
    return "\n".join(lines) + "\n"


def check_table(spec):
    """The table in the spec must match the formula to 4 decimals."""
    bad = []
    for row in spec["table"]:
        want = round(gain_db(spec, row["t"]), 4) + 0.0
        if abs(row["gainDb"] - want) > 1e-9:
            bad.append((row["t"], row["gainDb"], want))
    return bad


# ---------------------------------------------------------------- wav helpers

def read_wav_mono(path):
    with wave.open(path, "rb") as w:
        ch, sw, rate, n = w.getnchannels(), w.getsampwidth(), w.getframerate(), w.getnframes()
        if sw != 2:
            raise ValueError(f"{path}: expected 16-bit")
        raw = w.readframes(n)
    vals = struct.unpack(f"<{n * ch}h", raw)
    mono = [sum(vals[i * ch:(i + 1) * ch]) / ch / 32768 for i in range(n)]
    return mono, rate


def write_wav(path, frames, rate, channels=1):
    """frames: list of samples (mono) or list of tuples (multi-channel), floats in [-1, 1]."""
    data = bytearray()
    for fr in frames:
        for s in (fr if channels > 1 else (fr,)):
            data += struct.pack("<h", max(-32768, min(32767, int(round(s * 32767)))))
    with wave.open(path, "wb") as w:
        w.setnchannels(channels)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(bytes(data))


# ---------------------------------------------------------------- envelopes

def window_rms_db(samples, rate, start_s, end_s):
    a, b = int(start_s * rate), int(end_s * rate)
    seg = samples[a:b]
    if not seg:
        return float("-inf")
    ms = sum(x * x for x in seg) / len(seg)
    return 10 * math.log10(ms) if ms > 0 else -200.0


def stem_envelope_csv(spec, stem_path):
    """Expected 1 s RMS envelope (dB) of the rendered iOS file: the stem times the iOS gain."""
    x, rate = read_wav_mono(stem_path)
    clip = spec["clipSeconds"]
    y = [s * ios_gain(spec, i / rate, clip) for i, s in enumerate(x)]
    lines = ["second,rms_db"]
    for k in range(int(math.floor(clip))):
        lines.append(f"{k},{fmt(window_rms_db(y, rate, k, k + 1))}")
    return "\n".join(lines) + "\n"


def fade_envelope_rel(spec):
    """For a constant-level input: RMS dB of each 1 s window k = 0..24 of the faded
    output, relative to the RMS of the hold (25 s to clip - release)."""
    rate = 1000  # the gain is smooth; 1 ms steps are plenty
    clip = spec["clipSeconds"]

    def mean_sq(a, b):
        n = int((b - a) * rate)
        return sum(ios_gain(spec, a + (i + 0.5) / rate, clip) ** 2 for i in range(n)) / n

    hold = mean_sq(spec["rampSeconds"] + 1, clip - spec["iosEndReleaseMs"] / 1000)
    return [round(10 * math.log10(mean_sq(k, k + 1) / hold), 2) for k in range(25)]


# ---------------------------------------------------------------- import cases

def sine(freq, seconds, rate, level, lead_silence=0.0, channels=1, right_level=None):
    n_lead = int(lead_silence * rate)
    n = int(seconds * rate)
    out = []
    for i in range(n_lead + n):
        if i < n_lead:
            v = 0.0
            out.append((v, v) if channels == 2 else v)
            continue
        t = (i - n_lead) / rate
        v = level * math.sin(2 * math.pi * freq * t)
        if channels == 2:
            r = (right_level if right_level is not None else level) * math.sin(2 * math.pi * freq * t)
            out.append((v, r))
        else:
            out.append(v)
    return out


def import_cases(spec):
    """Returns {case: (writer(path) -> filename, expected dict)}."""
    env = fade_envelope_rel(spec)
    target = spec["loudnessLufs"]
    accepted = lambda trim_ms: {
        "outcome": "accepted",
        "trimOffsetMs": trim_ms,
        "loudnessLufs": target,
        "envelopeDb": env,
        "envelopeDbAndroid": [0.0] * 25,
        "note": "envelope values are relative to the hold level (25 s to the end release); "
                "tolerances: trim +-10 ms, loudness +-0.5 LU, envelope +-1 dB per second",
    }
    cases = {}

    def wav_case(name, frames, rate, channels, expected):
        def write(d):
            write_wav(os.path.join(d, "input.wav"), frames, rate, channels)
            return "input.wav"
        cases[name] = (write, expected)

    wav_case("mono_44k", sine(1000, 31, 44100, 0.5), 44100, 1, accepted(0))
    wav_case("stereo_32k", sine(1000, 31, 32000, 0.5, channels=2, right_level=0.25), 32000, 2, accepted(0))
    wav_case("leading_silence_1s_22k", sine(1000, 31, 22050, 0.5, lead_silence=1.0), 22050, 1, accepted(1000))
    wav_case("over_loud_48k", sine(1000, 31, 48000, 0.999), 48000, 1, accepted(0))
    wav_case("short_5s_loops_16k", sine(1000, 5, 16000, 0.5), 16000, 1, accepted(0))
    wav_case("too_short_2s", sine(1000, 2, 24000, 0.5), 24000, 1, {"outcome": "tooShort"})
    wav_case("silent", [0.0] * (8000 * 10), 8000, 1, {"outcome": "silent"})
    wav_case("below_threshold", sine(1000, 10, 24000, 0.002), 24000, 1, {"outcome": "silent"})

    def corrupt(d):
        with open(os.path.join(d, "input.wav"), "wb") as f:
            f.write(b"RIFF\x00\x00\x00\x00WAVEjunk" + bytes(range(256)) * 40)
        return "input.wav"
    cases["corrupt_header"] = (corrupt, {"outcome": "unreadable"})

    def too_large(d):
        with open(os.path.join(d, "README.txt"), "w") as f:
            f.write("Generated at test time: a file of maxImportBytes + 1 bytes.\n")
        return None
    cases["over_50mb"] = (too_large, {"outcome": "tooLarge", "generateBytes": spec["maxImportBytes"] + 1})
    return cases


# Cases that need a real file added by hand (stdlib cannot make them):
MANUAL_CASES = {
    "mp3_leading_silence_1s": "Add input.mp3: 40 s of a 1 kHz tone after 1 s of silence. Expected: accepted, trimOffsetMs 1000 (+- encoder delay, so +-50 ms).",
    "drm_protected": "Add a copy-protected .m4p sample (iOS only, skipOnAndroid). Expected: drm.",
}


# ---------------------------------------------------------------- main

def build(spec, out):
    files = {}
    files["fade_gain_v1.csv"] = gain_csv(spec)
    files["android_shaper_v1.csv"] = shaper_csv(spec)
    if os.path.exists(CATALOG):
        with open(CATALOG) as f:
            for entry in json.load(f):
                p = os.path.join(STEMS, entry["stemFile"])
                if os.path.exists(p):
                    files[f"envelope_{entry['id']}_v1.csv"] = stem_envelope_csv(spec, p)
                else:
                    print(f"note: stem missing, no envelope yet: {entry['stemFile']}", file=sys.stderr)
    for name, (writer, expected) in import_cases(spec).items():
        d = os.path.join(out, "import_cases", name)
        os.makedirs(d, exist_ok=True)
        inp = writer(d)
        exp = dict(expected)
        if inp:
            exp = {"input": inp, **exp}
        files[f"import_cases/{name}/expected.json"] = json.dumps(exp, indent=2) + "\n"
    for name, how in MANUAL_CASES.items():
        files[f"import_cases/{name}/TODO.txt"] = how + "\n"
    for rel, text in files.items():
        p = os.path.join(out, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w") as f:
            f.write(text)
    return files


def main():
    spec = load_spec()
    bad = check_table(spec)
    if bad:
        print("fade_spec_v1.json table differs from the formula:", bad, file=sys.stderr)
        sys.exit(1)
    golden = os.path.join(ROOT, "spec", "golden")
    if "--check" in sys.argv:
        with tempfile.TemporaryDirectory() as tmp:
            files = build(spec, tmp)
            diffs = []
            for rel in files:
                a, b = os.path.join(tmp, rel), os.path.join(golden, rel)
                if not os.path.exists(b) or open(a, "rb").read() != open(b, "rb").read():
                    diffs.append(rel)
            for d, _, names in os.walk(os.path.join(tmp, "import_cases")):
                for n in names:
                    if n.startswith("input"):
                        rel = os.path.relpath(os.path.join(d, n), tmp)
                        b = os.path.join(golden, rel)
                        if not os.path.exists(b) or open(os.path.join(d, n), "rb").read() != open(b, "rb").read():
                            diffs.append(rel)
        if diffs:
            print("golden files out of date:", *diffs, sep="\n  ", file=sys.stderr)
            sys.exit(1)
        print("golden files match the formula")
    else:
        files = build(spec, golden)
        print(f"wrote {len(files)} files to spec/golden/")


if __name__ == "__main__":
    main()
