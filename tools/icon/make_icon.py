#!/usr/bin/env python3
"""Draws the MellowClock app icon (a peach sun rising behind a periwinkle horizon on dusk ink)
as a 1024x1024 PNG, standard library only. Usage: make_icon.py <out.png>"""
import math, struct, sys, zlib

N = 1024
INK, HALO, SUN, HORIZON = (0x11, 0x13, 0x18), (0x1b, 0x1f, 0x33), (0xf2, 0xb8, 0xa0), (0xb9, 0xc3, 0xff)

def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))

def pixel(x, y):
    cx, horizon = N / 2, N * 0.62
    d = math.hypot(x + 0.5 - cx, y + 0.5 - horizon)
    c = INK
    c = mix(c, HALO, max(0.0, min(1.0, (N * 0.46 - d) / 4)))          # halo disc
    if y + 0.5 < horizon:
        c = mix(c, SUN, max(0.0, min(1.0, (N * 0.22 - d) / 2)))       # sun, above the horizon only
    band = abs(y + 0.5 - horizon)
    if band < N * 0.018 and abs(x + 0.5 - cx) < N * 0.34:
        c = mix(c, HORIZON, max(0.0, min(1.0, (N * 0.018 - band) / 2)))
    return c

rows = b"".join(b"\x00" + bytes(v for x in range(N) for v in pixel(x, y)) for y in range(N))
def chunk(t, d):
    return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N, N, 8, 2, 0, 0, 0)) \
    + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
