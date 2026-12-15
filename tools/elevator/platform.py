"""Write the GameTest template platform_elevator.nbt: a stone floor under air, wide and tall enough for a whole
Space Elevator with two free columns on every side.

    python3 tools/elevator/platform.py
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/build"))
import nbt  # noqa: E402

WIDTH, HEIGHT, DEPTH = 19, 55, 19
MARGIN = 2
OUT = ROOT / "src/main/resources/data/arffornia/structure/platform_elevator.nbt"
DATA_VERSION = 3955


def main():
    sx, sy, sz = WIDTH + 2 * MARGIN, HEIGHT + 2, DEPTH + 2 * MARGIN
    blocks = [{"pos": [x, y, z], "state": 0 if y == 0 else 1} for y in range(sy) for z in range(sz) for x in range(sx)]
    nbt.write(OUT, {
        "size": [sx, sy, sz],
        "palette": [{"Name": "minecraft:stone"}, {"Name": "minecraft:air"}],
        "blocks": blocks,
        "entities": [],
        "DataVersion": DATA_VERSION,
    })
    print(f"{sx}x{sy}x{sz} -> {OUT}")


if __name__ == "__main__":
    main()
