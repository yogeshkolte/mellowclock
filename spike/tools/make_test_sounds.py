#!/usr/bin/env python3
"""Spike 0 test sounds.

Writes synthetic test clips (no recordings needed) into spike/sounds/:

  iOS (baked fade, as the real app will ship):
    fade_29s, fade_29_5s, fade_30s, fade_31s, fade_180s  (.wav and .caf)

  Android (flat level; the app applies the fade live with VolumeShaper):
    flat_29_5s.wav

Every clip starts with a short click so each loop restart is easy to hear
and to find in a recording. The tone is a soft three-note chime pattern so
the rising level is easy to judge by ear.

Fade (from the design's Fade Spec v1): gain_dB(t) = -24 * (1 - t/24) for
0 <= t <= 24 s, then 0 dB; 10 ms start fade; 1000 ms release at the end.
Level: peak normalised to -1 dBFS. Real -16 LUFS normalisation is a Stage 1
job (tools/render_sounds), not needed to answer Q1-Q8.

Usage: python3 -I spike/tools/make_test_sounds.py
CAF files need macOS (afconvert).
"""
import math
import os
import shutil
import subprocess
import sys
import wave

import numpy as np

RATE = 24000
RAMP_S = 24.0
FLOOR_DB = -24.0
START_FADE_MS = 10
END_RELEASE_MS = 1000
PEAK_DBFS = -1.0

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sounds")


def chime_bed(seconds):
    """Soft repeating chime: one note every 1.5 s, cycling C5, E5, G5."""
    n = int(round(seconds * RATE))
    t = np.arange(n) / RATE
    out = np.zeros(n)
    notes = [523.25, 659.25, 783.99]
    period = 1.5
    k = 0
    start = 0.0
    while start < seconds:
        f = notes[k % 3]
        i0 = int(start * RATE)
        dur = min(1.4, seconds - start)
        i1 = min(n, i0 + int(dur * RATE))
        tt = t[i0:i1] - start
        env = np.exp(-tt * 2.2) * (1 - np.exp(-tt * 200))
        tone = np.sin(2 * math.pi * f * tt) + 0.3 * np.sin(2 * math.pi * 2 * f * tt)
        out[i0:i1] += env * tone
        k += 1
        start += period
    return out / np.max(np.abs(out))


def add_click(x):
    """3 ms broadband click at sample 0, at -12 dBFS, marks each loop start."""
    n = int(0.003 * RATE)
    rng = np.random.default_rng(7)
    x[:n] += 10 ** (-12 / 20) * rng.uniform(-1, 1, n)
    return x


def fade_gain(seconds):
    n = int(round(seconds * RATE))
    t = np.arange(n) / RATE
    gain_db = np.where(t <= RAMP_S, FLOOR_DB * (1 - t / RAMP_S), 0.0)
    g = 10 ** (gain_db / 20)
    s = int(START_FADE_MS / 1000 * RATE)
    g[:s] *= np.linspace(0, 1, s)
    r = int(END_RELEASE_MS / 1000 * RATE)
    if seconds > RAMP_S + END_RELEASE_MS / 1000:
        floor = 10 ** (FLOOR_DB / 20)
        g[-r:] *= np.linspace(1, floor, r)
    return g


def to_pcm16(x):
    x = x / np.max(np.abs(x)) * 10 ** (PEAK_DBFS / 20)
    return (np.clip(x, -1, 1) * 32767).astype("<i2")


def write_wav(path, pcm):
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm.tobytes())


def write_caf(wav_path, caf_path):
    if not shutil.which("afconvert"):
        print("afconvert not found; skipping", caf_path, file=sys.stderr)
        return
    subprocess.run(
        ["afconvert", "-f", "caff", "-d", "LEI16", wav_path, caf_path], check=True
    )


def main():
    os.makedirs(OUT, exist_ok=True)
    for label, secs in [("29s", 29.0), ("29_5s", 29.5), ("30s", 30.0), ("31s", 31.0), ("180s", 180.0)]:
        bed = chime_bed(secs)
        bed = bed * fade_gain(secs)
        pcm = to_pcm16(add_click(bed))
        wav = os.path.join(OUT, f"fade_{label}.wav")
        write_wav(wav, pcm)
        write_caf(wav, os.path.join(OUT, f"fade_{label}.caf"))
    flat = to_pcm16(add_click(chime_bed(29.5)))
    write_wav(os.path.join(OUT, "flat_29_5s.wav"), flat)
    for f in sorted(os.listdir(OUT)):
        p = os.path.join(OUT, f)
        print(f"{f:22s} {os.path.getsize(p) / 1e6:6.2f} MB")


if __name__ == "__main__":
    main()
