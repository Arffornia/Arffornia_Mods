#!/usr/bin/env python3
"""Fast look without the game: python3 tools/build/plan.py <zone> writes plan.png (top view, shaded by height, 4 px
per block) and front.png (south elevation) next to the zone's .nbt in build/zones/<zone>/."""
import argparse
import os
import struct
import sys
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

from analysis import classify  # noqa: E402
from check import load  # noqa: E402

COLORS = [
    ("grass", (86, 125, 60)), ("moss", (80, 110, 50)), ("leaves", (50, 80, 40)), ("azalea", (70, 110, 50)), ("fern", (70, 120, 55)),
    ("podzol", (90, 70, 40)), ("coarse_dirt", (100, 75, 55)), ("dirt", (110, 80, 55)), ("gravel", (120, 115, 110)),
    ("oxidized", (70, 160, 140)), ("copper", (200, 110, 60)), ("shroomlight", (255, 160, 70)), ("froglight", (240, 220, 140)),
    ("sea_lantern", (180, 230, 230)), ("lantern", (255, 200, 90)), ("yellow", (220, 180, 50)), ("red_nether", (120, 30, 30)),
    ("purpur", (170, 120, 170)), ("glass", (40, 45, 60)), ("tuff", (110, 110, 100)), ("blackstone", (45, 40, 45)),
    ("basalt", (70, 70, 75)), ("deepslate", (70, 70, 75)), ("dark_oak", (70, 50, 30)), ("spruce", (90, 65, 40)),
    ("log", (80, 60, 40)), ("iron", (200, 200, 200)), ("chain", (60, 60, 70)), ("stone", (110, 110, 110)),
]


def color(state):
    name = state.split("[")[0].split(":")[1]
    for key, rgb in COLORS:
        if key in name:
            return rgb
    return (150, 60, 150)


def write_png(path, width, height, pixels):
    raw = b"".join(b"\x00" + bytes(pixels[y * width * 3:(y + 1) * width * 3]) for y in range(height))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b""))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("zone")
    parser.add_argument("--build-dir", default="build/zones")
    parser.add_argument("--max-y", type=int, default=60)
    args = parser.parse_args()
    out = os.path.join(args.build_dir, args.zone)
    blocks, (sx, sy, sz) = load(os.path.join(out, f"{args.zone}.nbt"))
    columns = {}
    for (x, y, z), s in blocks.items():
        if y > args.max_y or classify(s)[1]:
            continue
        if (x, z) not in columns or y > columns[(x, z)][0]:
            columns[(x, z)] = (y, s)
    scale = 4
    w, h = sx * scale, sz * scale
    px = bytearray(w * h * 3)
    for (x, z), (y, s) in columns.items():
        r, g, b = color(s)
        shade = 0.55 + min(1.0, (y - 2) / 24) * 0.6
        rgb = bytes(max(0, min(255, int(c * shade))) for c in (r, g, b))
        for dz in range(scale):
            row = (z * scale + dz) * w * 3
            for dx in range(scale):
                i = row + (x * scale + dx) * 3
                px[i:i + 3] = rgb
    write_png(os.path.join(out, "plan.png"), w, h, px)
    front = {}
    for (x, y, z), s in blocks.items():
        if y <= args.max_y and ((x, y) not in front or z > front[(x, y)][0]):
            front[(x, y)] = (z, s)
    fh = args.max_y + 1
    px = bytearray(w * fh * scale * 3)
    for (x, y), (z, s) in front.items():
        r, g, b = color(s)
        shade = 0.5 + z / sz * 0.6
        rgb = bytes(max(0, min(255, int(c * shade))) for c in (r, g, b))
        for dy in range(scale):
            row = ((fh - 1 - y) * scale + dy) * w * 3
            for dx in range(scale):
                i = row + (x * scale + dx) * 3
                px[i:i + 3] = rgb
    write_png(os.path.join(out, "front.png"), w, fh * scale, px)
    print(f"wrote {out}/plan.png and front.png")


if __name__ == "__main__":
    main()
