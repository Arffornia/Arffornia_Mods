#!/usr/bin/env python3
"""Recolours the 32 vanilla compass frames into the Station Compass in the site palette (orange rim, plum dial, teal needle).

Writes the 32 textures and item models (needle frames chosen by the vanilla `angle` predicate, as the compass does).
Usage: python3 tools/items/station_compass.py <minecraft_1.21.1_client.jar>
The client jar is in ~/.gradle/caches/neoformruntime/artifacts/ after any Gradle build.
"""
import json
import struct
import sys
import zipfile
import zlib
from pathlib import Path

PALETTE = {
    0x181717: 0x1A1422,
    0x2F2F2F: 0x261D31,
    0x353535: 0x3D2F4E,
    0x4F4D4D: 0x8A3410,
    0x646464: 0xB3A7C2,
    0x5E5E5E: 0xB74512,
    0x828282: 0xE06500,
    0xA8A8A8: 0xFF7300,
    0xD8D8D8: 0xFF9A40,
    0xFFFFFF: 0xFFC890,
    0xFF1414: 0x2FD1C1,
    0xCB1A1A: 0x1FA89B,
    0xBE1515: 0x0F7F77,
}


def read_rgba(data: bytes) -> tuple[int, int, list[list[tuple[int, int, int, int]]]]:
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    pos, idat, width, height, color_type, palette, trns = 8, b"", 0, 0, 0, [], b""
    while pos < len(data):
        length, kind = struct.unpack(">I4s", data[pos:pos + 8])
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            width, height, depth, color_type = struct.unpack(">IIBB", chunk[:10])
            assert depth == 8, f"bit depth {depth}"
        elif kind == b"PLTE":
            palette = [tuple(chunk[i:i + 3]) for i in range(0, len(chunk), 3)]
        elif kind == b"tRNS":
            trns = chunk
        elif kind == b"IDAT":
            idat += chunk
    channels = {6: 4, 2: 3, 3: 1}[color_type]
    raw = zlib.decompress(idat)
    stride = width * channels
    rows, prev, i = [], bytearray(stride), 0
    for _ in range(height):
        kind, line = raw[i], bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - channels] if x >= channels else 0
            b, c = prev[x], prev[x - channels] if x >= channels else 0
            if kind == 1:
                line[x] = (line[x] + a) & 0xFF
            elif kind == 2:
                line[x] = (line[x] + b) & 0xFF
            elif kind == 3:
                line[x] = (line[x] + (a + b) // 2) & 0xFF
            elif kind == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 0xFF
        prev = line
        row = []
        for x in range(width):
            px = line[x * channels:(x + 1) * channels]
            if color_type == 6:
                row.append(tuple(px))
            elif color_type == 2:
                row.append((*px, 255))
            else:
                index = px[0]
                row.append((*palette[index], trns[index] if index < len(trns) else 255))
        rows.append(row)
    return width, height, rows


def write_rgba(width: int, height: int, rows) -> bytes:
    raw = b"".join(b"\x00" + bytes(v for px in row for v in px) for row in rows)

    def chunk(kind: bytes, body: bytes) -> bytes:
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def recolour(rows):
    out = []
    for row in rows:
        line = []
        for r, g, b, a in row:
            if a == 0:
                line.append((0, 0, 0, 0))
                continue
            rgb = (r << 16) | (g << 8) | b
            if rgb not in PALETTE:
                raise SystemExit(f"unmapped colour #{rgb:06X}: the vanilla compass changed, extend PALETTE")
            mapped = PALETTE[rgb]
            line.append((mapped >> 16, (mapped >> 8) & 0xFF, mapped & 0xFF, a))
        out.append(line)
    return out


def main() -> None:
    jar = zipfile.ZipFile(sys.argv[1])
    assets = Path("src/main/resources/assets/arffornia")
    textures, models = assets / "textures/item", assets / "models/item"
    for frame in range(32):
        width, height, rows = read_rgba(jar.read(f"assets/minecraft/textures/item/compass_{frame:02d}.png"))
        (textures / f"station_compass_{frame:02d}.png").write_bytes(write_rgba(width, height, recolour(rows)))
    vanilla = json.loads(jar.read("assets/minecraft/models/item/compass.json"))
    for frame in range(32):
        if frame != 16:
            model = {"parent": "item/generated", "textures": {"layer0": f"arffornia:item/station_compass_{frame:02d}"}}
            (models / f"station_compass_{frame:02d}.json").write_text(json.dumps(model, indent=2) + "\n")
    overrides = []
    for override in vanilla["overrides"]:
        name = override["model"].removeprefix("item/").replace("compass", "station_compass")
        overrides.append({"predicate": override["predicate"],
                          "model": "arffornia:item/" + ("station_compass" if name == "station_compass" else name)})
    root = {"parent": "item/generated", "textures": {"layer0": "arffornia:item/station_compass_16"}, "overrides": overrides}
    (models / "station_compass.json").write_text(json.dumps(root, indent=2) + "\n")
    print(f"32 frames and their models written under {assets}")


if __name__ == "__main__":
    main()
