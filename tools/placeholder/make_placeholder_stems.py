#!/usr/bin/env python3
"""Writes synthetic placeholder stems to spec/stems/ until the real recordings exist.

The bundled sounds are recordings the author chooses (spec/release_sounds.json); the real
audio is private and swapped in only by tools/release/release_build.py. Until then the apps need something to build and test with, so
this script makes loopable synthetic stand-ins in the stem format from fade_spec_v1.json:
mono, sampleRateHz, 16-bit, exactly clipSeconds long, roughly -18 dBFS RMS and peaks
below -1 dBFS. Event sounds (chimes, birds, bubbles) are written into a circular buffer,
so they wrap round the loop point; noise beds are crossfaded over loopCrossfadeMs.

It also marks each catalog entry as a placeholder and writes stemSha256. Replacing a
placeholder: put the real stem at the same path, fill in licence, source and stemSha256,
then re-run mellow-render and make_golden.py. Releases must not ship placeholders.

Usage: python3 -I tools/placeholder/make_placeholder_stems.py
"""
import hashlib
import json
import math
import os
import random
import struct
import wave

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SPEC = json.load(open(os.path.join(ROOT, "spec", "fade_spec_v1.json")))
CATALOG = os.path.join(ROOT, "spec", "sound_catalog.json")
RATE = SPEC["sampleRateHz"]
N = round(SPEC["clipSeconds"] * RATE)
XF = round(SPEC["loopCrossfadeMs"] * RATE / 1000)
PLACEHOLDER_LICENCE = ("PLACEHOLDER: synthetic sound made by tools/placeholder/make_placeholder_stems.py. "
                       "Replace with a licensed recording before release (spec/SOUND_SOURCES.md).")
TAU = 2 * math.pi


def add_event(buf, start, samples):
    """Adds samples into the circular buffer starting at `start`, wrapping round the loop."""
    n = len(buf)
    for i, v in enumerate(samples):
        buf[(start + i) % n] += v


def loop_noise(make):
    """Calls make(count) for count = N + XF samples, then folds the tail into the head
    with an equal-power crossfade so sample N-1 runs on into sample 0 without a seam."""
    s = make(N + XF)
    out = s[:N]
    for i in range(XF):
        a = (i + 0.5) / XF * math.pi / 2
        out[i] = s[i] * math.sin(a) + s[N + i] * math.cos(a)
    return out


def one_pole(x, a):
    y, out = 0.0, []
    for v in x:
        y = a * y + (1 - a) * v
        out.append(y)
    return out


def white(rng, count):
    return [rng.uniform(-1, 1) for _ in range(count)]


def chimes(rng):
    buf = [0.0] * N
    notes = [523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66]  # C major pentatonic-ish
    t = 0.2
    while t < SPEC["clipSeconds"]:
        f = rng.choice(notes)
        length = int(2.4 * RATE)
        amp = rng.uniform(0.5, 1.0)
        partials = [(1.0, 1.0, 2.2), (2.76, 0.35, 1.0), (5.40, 0.15, 0.5)]  # ratio, level, decay s
        ev = []
        for i in range(length):
            x = i / RATE
            attack = min(1.0, i / (0.004 * RATE))
            ev.append(amp * attack * sum(l * math.exp(-x / d) * math.sin(TAU * f * r * x) for r, l, d in partials))
        add_event(buf, int(t * RATE), ev)
        t += rng.uniform(1.1, 2.6)
    return buf


def birds(rng):
    buf = loop_noise(lambda c: [v * 0.015 for v in one_pole(white(rng, c), 0.6)])  # faint air
    t = 0.1
    while t < SPEC["clipSeconds"]:
        start_f = rng.uniform(2800, 4600)
        for k in range(rng.randint(2, 5)):
            dur = rng.uniform(0.06, 0.14)
            sweep = rng.uniform(-1600, 1200)
            amp = rng.uniform(0.35, 0.8)
            n = int(dur * RATE)
            phase, ev = 0.0, []
            for i in range(n):
                x = i / n
                f = start_f + sweep * x + 300 * math.sin(TAU * 18 * x * dur)
                phase += TAU * f / RATE
                ev.append(amp * math.sin(math.pi * x) ** 2 * math.sin(phase))
            add_event(buf, int((t + k * rng.uniform(0.12, 0.22)) * RATE), ev)
        t += rng.uniform(0.9, 2.4)
    return buf


def ocean(rng):
    period = N // 4  # four swells per loop, so the swell itself loops
    def make(c):
        rumble = one_pole(one_pole(white(rng, c), 0.985), 0.985)
        hiss = one_pole(white(rng, c), 0.55)
        out = []
        for i in range(c):
            swell = (0.5 - 0.5 * math.cos(TAU * (i % N) / period)) ** 2
            out.append(rumble[i] * 3.0 * (0.4 + 0.6 * swell) + hiss[i] * 0.35 * (0.1 + 0.9 * swell))
        return out
    return loop_noise(make)


def water(rng):
    def make(c):
        lo = one_pole(white(rng, c), 0.9)
        lo2 = one_pole(lo, 0.97)
        flutter = one_pole(white(rng, c), 0.9995)
        return [(a - b) * (0.6 + 4.0 * abs(f)) for a, b, f in zip(lo, lo2, flutter)]
    buf = loop_noise(make)
    for _ in range(140):  # bubbles
        f0 = rng.uniform(350, 900)
        n = int(rng.uniform(0.02, 0.05) * RATE)
        amp = rng.uniform(0.1, 0.35)
        phase, ev = 0.0, []
        for i in range(n):
            x = i / n
            phase += TAU * f0 * (1 + 1.5 * x) / RATE
            ev.append(amp * math.exp(-4 * x) * math.sin(phase))
        add_event(buf, rng.randrange(N), ev)
    return buf


def level(x):
    """Scales to -18 dBFS RMS, then lowers further if the peak would pass -1 dBFS."""
    rms = math.sqrt(sum(v * v for v in x) / len(x))
    g = 10 ** (-18 / 20) / rms
    peak = max(abs(v) for v in x) * g
    if peak > 10 ** (-1 / 20):
        g *= 10 ** (-1 / 20) / peak
    return [v * g for v in x]


def write_wav(path, x):
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", max(-32768, min(32767, round(v * 32767)))) for v in x))


def main():
    makers = {"birds": birds, "ocean": ocean, "water": water, "chimes": chimes,
              # The other bundled sounds reuse the four synths; the seed (from the ID) makes each one different.
              "songbirds": birds, "woodland": birds, "beach": ocean, "brook": water,
              "bamboo": chimes, "daybreak": birds, "melody": chimes}
    catalog = json.load(open(CATALOG))
    for e in catalog:
        rng = random.Random("mellowclock-placeholder-" + e["id"])
        path = os.path.join(ROOT, "spec", e["stemFile"])
        os.makedirs(os.path.dirname(path), exist_ok=True)
        write_wav(path, level(makers[e["id"]](rng)))
        e["stemSha256"] = hashlib.sha256(open(path, "rb").read()).hexdigest()
        e["licence"], e["source"] = PLACEHOLDER_LICENCE, "PLACEHOLDER"
        print(f"wrote {e['stemFile']}  {e['stemSha256'][:12]}")
    with open(CATALOG, "w") as f:
        f.write(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
