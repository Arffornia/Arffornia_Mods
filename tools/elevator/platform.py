"""Write the GameTest templates platform_elevator.nbt and platform_elevator_grown.nbt: a stone floor under air, wide
and tall enough for a whole site at its first level, and at its last, with room beside it for what the tests add.

    python3 tools/elevator/platform.py
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/build"))
import nbt  # noqa: E402

# Width and depth: the tests give their places on this ground.
GROUND = {"platform_elevator": (38, 42), "platform_elevator_grown": (84, 45)}
OUT = ROOT / "src/main/resources/data/arffornia/structure"
DATA_VERSION = 3955


def box(level):
    """The site of one level as it stands with its controller facing north: x, y and z extents."""
    cells = [tuple(map(int, line.split()[3:7])) for line in (ROOT / "src/main/resources/arffornia/rocket/site.txt").read_text().splitlines()
             if line.startswith(f"cell {level} ")]
    xs = [-x for _, _, a, b in cells for x in (a, b)]
    ys, zs = [y for y, *_ in cells], [-z for _, z, *_ in cells]
    return max(xs) - min(xs) + 1, max(ys) + 1, max(zs) - min(zs) + 1


def main():
    for name, level in (("platform_elevator", 0), ("platform_elevator_grown", 3)):
        width, height, depth = box(level)
        if width + 4 > GROUND[name][0] or depth + 4 > GROUND[name][1]:
            raise SystemExit(f"{name}: the site is {width} x {depth}, its ground {GROUND[name]}")
        size = [GROUND[name][0], height + 2, GROUND[name][1]]
        # Only the floor is listed: the test space is cleared before the template goes in.
        nbt.write(OUT / f"{name}.nbt", {
            "size": size,
            "palette": [{"Name": "minecraft:stone"}],
            "blocks": [{"pos": [x, 0, z], "state": 0} for z in range(size[2]) for x in range(size[0])],
            "entities": [],
            "DataVersion": DATA_VERSION,
        })
        print("x".join(map(str, size)), "->", name)


if __name__ == "__main__":
    main()
