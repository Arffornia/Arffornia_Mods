#!/usr/bin/env python3
"""Recolours the vanilla trial key into one key per crate, so a key tells its crate: the station's hall uses the same colours.

Usage: python3 tools/items/crate_keys.py <minecraft_1.21.1_client.jar>   (needs ImageMagick, the vanilla file is 4 bits deep)
"""
import json
import subprocess
import sys
import zipfile
from pathlib import Path

from station_compass import read_rgba, write_rgba

SHAFT = [0x54281A, 0x6D3421, 0x84432D, 0x9A5038, 0xC15A36, 0xD67B5B, 0xFC9982]
EYES = 0xFF9951
RAMPS = {
    "streak": [0x5C2408, 0x7E330B, 0xA04510, 0xC05A14, 0xE06500, 0xFF8A1F, 0xFFC27A],
    "stage": [0x0B3F3D, 0x10585A, 0x147574, 0x1A918C, 0x24B5AC, 0x3FD0C9, 0xA5F2EC],
    "vote": [0x33205A, 0x472E7C, 0x5C3F9C, 0x7352B8, 0x8F6AD2, 0xB08AEA, 0xDCC6FF],
    "legendary": [0x5E4000, 0x825A02, 0xA87706, 0xC9930F, 0xE8B01C, 0xFFC83D, 0xFFEFA8],
}


def main() -> None:
    raw = zipfile.ZipFile(sys.argv[1]).read("assets/minecraft/textures/item/trial_key.png")
    png = subprocess.run(["magick", "-", "-depth", "8", "PNG32:-"], input=raw, capture_output=True, check=True).stdout
    width, height, rows = read_rgba(png)
    assets = Path("src/main/resources/assets/arffornia")
    for name, ramp in RAMPS.items():
        colours = dict(zip(SHAFT, ramp)) | {EYES: ramp[5]}
        out = []
        for row in rows:
            line = []
            for r, g, b, a in row:
                mapped = colours.get((r << 16) | (g << 8) | b, (r << 16) | (g << 8) | b)
                line.append((mapped >> 16, (mapped >> 8) & 0xFF, mapped & 0xFF, 255) if a else (0, 0, 0, 0))
            out.append(line)
        (assets / f"textures/item/key_{name}.png").write_bytes(write_rgba(width, height, out))
        model = {"parent": "item/generated", "textures": {"layer0": f"arffornia:item/key_{name}"}}
        (assets / f"models/item/key_{name}.json").write_text(json.dumps(model, indent=2) + "\n")
    print(f"{len(RAMPS)} keys written under {assets}")


if __name__ == "__main__":
    main()
