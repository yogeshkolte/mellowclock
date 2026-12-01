#!/usr/bin/env python3
"""Draws the MellowClock app icon as a 1024x1024 PNG with no transparency, standard library only.

The icon is a "fade ring": a clock face whose rim brightens as it goes round, from almost
invisible at 12 o'clock to full cream when it comes back to 12, like an alarm that starts
quietly and reaches full volume. The hands show 7:00, a morning alarm. Still-water teal
background. The Android adaptive icon (res/drawable/ic_launcher_*.xml) draws the same shapes.

Usage: make_icon.py <out.png>
"""
import math, struct, sys, zlib

N = 1024
TOP, BOTTOM = (0x24, 0x5A, 0x5E), (0x0F, 0x2E, 0x31)    # background gradient
FAINT, CREAM = (0x2F, 0x6F, 0x72), (0xF4, 0xF1, 0xE8)   # ring start and end colours
C = (0.5, 0.5)                                          # centre, in units of the icon width
R, RING_W = 0.30, 0.036                                 # ring radius and half-width
HAND_W = 0.017                                          # hand half-width
MINUTE = (0.5, 0.5 - 0.20)                              # minute hand tip, at 12
HOUR_ANGLE = math.radians(210)                          # hour hand at 7, clockwise from 12
HOUR = (0.5 + 0.13 * math.sin(HOUR_ANGLE), 0.5 - 0.13 * math.cos(HOUR_ANGLE))


def mix(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def cover(sd):
    """Anti-aliased coverage from a signed distance in icon units (negative is inside)."""
    return max(0.0, min(1.0, 0.5 - sd * N))


def capsule(px, py, a, b, w):
    ax, ay = a; bx, by = b
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - ax - t * dx, py - ay - t * dy) - w


def pixel(x, y):
    px, py = (x + 0.5) / N, (y + 0.5) / N
    c = mix(TOP, BOTTOM, py)
    dx, dy = px - C[0], py - C[1]
    d = math.hypot(dx, dy)
    # soft glow round the bright end of the ring (12 o'clock)
    g = math.hypot(px - C[0], py - (C[1] - R))
    c = mix(c, CREAM, 0.30 * math.exp(-(g / 0.075) ** 2))
    # the ring: t runs 0 -> 1 clockwise from 12
    t = (math.atan2(dx, -dy) / (2 * math.pi)) % 1.0
    ring = cover(abs(d - R) - RING_W)
    if ring:
        c = mix(c, mix(FAINT, CREAM, t ** 1.3), ring * (0.18 + 0.82 * t ** 1.2))
    # round cap where the ring is brightest, drawn over the faint start
    c = mix(c, CREAM, cover(math.hypot(px - C[0], py - (C[1] - R)) - RING_W))
    # hands at 7:00 and the centre dot
    hands = min(capsule(px, py, C, MINUTE, HAND_W), capsule(px, py, C, HOUR, HAND_W), d - 0.032)
    c = mix(c, CREAM, cover(hands))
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
