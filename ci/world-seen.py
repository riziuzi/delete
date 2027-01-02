"""Is the World on the screen? Reads a raw picture of the phone (adb exec-out screencap, without -p) and looks for the sea below and green land above it.
    python3 ci/world-seen.py <picture.raw>        ends with 0 when the World is seen
"""
import struct, sys

b = open(sys.argv[1], "rb").read()
if len(b) < 16: print("no picture"); sys.exit(1)
w, h = struct.unpack("<II", b[:8]); head = len(b) - w * h * 4
if head not in (12, 16): print(f"not readable: {w} x {h}, {len(b)} bytes"); sys.exit(1)
at = lambda x, y: b[head + (int(y * h) * w + int(x * w)) * 4:][:3]
part = lambda ys, ok: sum(ok(*at(x / 40, y / 100)) for x in range(2, 39) for y in ys) / (37 * len(ys))
sea = part(range(78, 94, 2), lambda r, g, b: b > 40 and b > r * 1.5 and b >= g)
land = part(range(20, 50, 2), lambda r, g, b: g > 30 and g > b * 1.25 and g >= r)
print(f"sea {sea:.2f}, land {land:.2f}"); sys.exit(0 if sea > .6 and land > .08 else 1)
