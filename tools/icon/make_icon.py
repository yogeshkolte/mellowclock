#!/usr/bin/env python3
"""Draws the MellowClock app icon as a 1024x1024 PNG with no transparency, standard library only.

The "Aurora" icon from the 2026-12 design pack, redrawn full-bleed without the pack's inner tile:
on a midnight background with a soft green glow below, a mint ring holds a rising half-sun, with
a dot beneath it, and a blue arc above like a sound starting to spread. The Android adaptive icon
(res/drawable/ic_launcher_*.xml) draws the same shapes; keep the numbers below in step with it.

Usage: make_icon.py <out.png>
"""
import math, struct, sys, zlib

N = 1024
BG = (0x0B, 0x10, 0x1D)                                 # midnight
GLOW = (0x14, 0x3E, 0x39)                               # green glow under the glyph
MINT, ARC = (0x4B, 0xE6, 0xD2), (0x62, 0x8C, 0xD2)
# Shapes in units of the icon width, matching the 108dp Android viewport (54 + 72 * (u - 0.5)).
C = 0.5
RING_R, RING_W = 12.03 / 72, 1.225 / 72                 # ring radius and half-width
SUN_Y, SUN_R = 0.5 + 2.85 / 72, 10.4 / 72               # half-sun: flat side at SUN_Y
DOT_Y, DOT_R = 0.5 + 16.82 / 72, 3.06 / 72
ARC_R, ARC_W = 20.59 / 72, 0.9175 / 72
ARC_HALF = math.radians(55)                             # arc spans 55 degrees either side of 12


def mix(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def cover(sd):
    """Anti-aliased coverage from a signed distance in icon units (negative is inside)."""
    return max(0.0, min(1.0, 0.5 - sd * N))


def pixel(x, y):
    px, py = (x + 0.5) / N, (y + 0.5) / N
    g = math.hypot(px - 0.5, (py - 0.82) * 1.6)
    c = mix(BG, GLOW, max(0.0, 1 - g / 0.42) ** 1.6)
    dx, dy = px - C, py - C
    d = math.hypot(dx, dy)
    # arc above the ring, with square ends
    ang = abs(math.atan2(dx, -dy))
    arc = max(abs(d - ARC_R) - ARC_W, (ang - ARC_HALF) * d)
    c = mix(c, ARC, cover(arc))
    # ring
    c = mix(c, MINT, cover(abs(d - RING_R) - RING_W))
    # half-sun: a disc cut flat at SUN_Y, kept inside the ring
    sun = max(math.hypot(dx, py - SUN_Y) - SUN_R, py - SUN_Y, d - (RING_R - RING_W))
    c = mix(c, MINT, cover(sun))
    # dot
    c = mix(c, MINT, cover(math.hypot(dx, py - DOT_Y) - DOT_R))
    return tuple(round(v) for v in c)


def main():
    rows = b"".join(b"\x00" + bytes(v for x in range(N) for v in pixel(x, y)) for y in range(N))

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N, N, 8, 2, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))
    open(sys.argv[1], "wb").write(png)


if __name__ == "__main__":
    main()
