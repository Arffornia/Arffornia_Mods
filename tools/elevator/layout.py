"""Derive the Space Elevator's cells from its Blockbench model.

    python3 tools/elevator/layout.py <Arffornia_Assets>/concepts/pix/space_elevator/space_elevator.bbmodel

writes src/main/resources/arffornia/elevator/layout.txt, which ElevatorLayout reads. A block cell is taken when the
model enters it by more than half a texel. The hoops and field rings turn about the mast, so they are swept through a
whole turn. Each cell goes to the earliest phase among the bones that enter it.
"""
import hashlib
import json
import math
import sys
from pathlib import Path

TEXELS = 16
INSET = 0.5
SWEPT = ("rotor_cw", "rotor_ccw", "halo_")
OUT = Path(__file__).resolve().parents[2] / "src/main/resources/arffornia/elevator/layout.txt"

FOUNDATION, TOWER, CROWN = 1, 2, 3
# top-level bone prefix -> (phase, look); the first matching bone in this order picks a shared cell's look
BONES = [
    ("burst", CROWN, "rod"),
    ("crown", CROWN, "smooth_stone"),
    ("rotor_", TOWER, "copper"),
    ("halo_", TOWER, "glass"),
    ("ring_", TOWER, "iron"),
    ("climber", TOWER, "copper"),
    ("rail_", TOWER, "iron"),
    ("mast", TOWER, "iron"),
    ("line_", FOUNDATION, "copper"),
    ("portal", FOUNDATION, "glass"),
    ("pod", FOUNDATION, "glass"),
    ("deck", FOUNDATION, "smooth_stone"),
    ("core", FOUNDATION, "iron"),
    ("bay", FOUNDATION, "stone_bricks"),
    ("leg_*_pad", FOUNDATION, "iron"),
    ("leg_", FOUNDATION, "smooth_stone"),
]
LEGEND = {"stone_bricks": "S", "iron": "I", "copper": "C", "smooth_stone": "M", "glass": "G", "redstone": "R",
          "rod": "T", "port": "P"}


def rotation(r):
    rx, ry, rz = (math.radians(a) for a in r)
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    # Blockbench's Euler order ZYX: Rz * Ry * Rx
    return [[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx],
            [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx],
            [-sy, cy * sx, cy * cx]]


def turn(p, origin, m):
    x, y, z = p[0] - origin[0], p[1] - origin[1], p[2] - origin[2]
    return (m[0][0] * x + m[0][1] * y + m[0][2] * z + origin[0],
            m[1][0] * x + m[1][1] * y + m[1][2] * z + origin[1],
            m[2][0] * x + m[2][1] * y + m[2][2] * z + origin[2])


def samples(lo, hi):
    if hi - lo <= 2 * INSET:
        return [(lo + hi) / 2]
    n = max(2, math.ceil(hi - lo - 2 * INSET) + 1)
    return [lo + INSET + (hi - lo - 2 * INSET) * k / (n - 1) for k in range(n)]


def elements(model):
    by_uuid = {e["uuid"]: e for e in model["elements"]}

    def walk(node, chain, top):
        if isinstance(node, str):
            yield by_uuid[node], chain, top
            return
        here = chain + [(node.get("origin", [0, 0, 0]), rotation(node.get("rotation", [0, 0, 0])))]
        for child in node["children"]:
            yield from walk(child, here, top or node["name"])

    for node in model["outliner"]:
        yield from walk(node, [], None)


def cells_of(model, half):
    cells = {}
    for element, chain, top in elements(model):
        lo = [min(a, b) for a, b in zip(element["from"], element["to"])]
        hi = [max(a, b) for a, b in zip(element["from"], element["to"])]
        own = (element.get("origin", [0, 0, 0]), rotation(element.get("rotation", [0, 0, 0])))
        spins = [rotation([0, a, 0]) for a in range(0, 360, 5)] if top.startswith(SWEPT) else [None]
        hit = set()
        for x in samples(lo[0], hi[0]):
            for y in samples(lo[1], hi[1]):
                for z in samples(lo[2], hi[2]):
                    p = turn((x, y, z), *own)
                    for origin, m in reversed(chain):
                        p = turn(p, origin, m)
                    for spin in spins:
                        q = p if spin is None else turn(p, (0, 0, 0), spin)
                        hit.add((math.floor((q[0] + half) / TEXELS), math.floor(q[1] / TEXELS), math.floor((q[2] + half) / TEXELS)))
        for cell in hit:
            cells.setdefault(cell, set()).add(top)
    return cells


def matches(prefix, bone):
    if prefix == "leg_*_pad":
        return bone.startswith("leg_") and bone.endswith("_pad")
    return bone.startswith(prefix) and not (prefix == "leg_" and bone.endswith("_pad"))


def classify(bones):
    found = [(phase, look) for prefix, phase, look in BONES if any(matches(prefix, b) for b in bones)]
    if not found:
        raise SystemExit(f"no phase for bones {sorted(bones)}")
    phase = min(p for p, _ in found)
    return phase, next(look for p, look in found if p == phase)


def main(path):
    raw = Path(path).read_bytes()
    model = json.loads(raw)
    meta = model["arffornia"]
    width, depth = meta["footprint"]
    height = meta["height"]
    if width != depth or width % 2 == 0:
        raise SystemExit(f"the layout needs an odd square footprint, the model has {width}x{depth}")
    half = width * TEXELS / 2
    cells = cells_of(model, half)
    outside = [c for c in cells if not (0 <= c[0] < width and 0 <= c[1] < height and 0 <= c[2] < depth)]
    if outside:
        raise SystemExit(f"{len(outside)} cells outside {width}x{depth}x{height}, e.g. {sorted(outside)[:5]}")

    # model x grows east and z south (the front); local x grows to the controller's right (west when it faces
    # south) and local z away from the front
    centre = width // 2
    local = {}
    for (bx, by, bz), bones in cells.items():
        local[(centre - bx, by, depth - 1 - bz)] = classify(bones)
    ports = {}
    for port in meta["ports"]:
        column, y = port["cell"]
        bx = {"west": 0, "east": width - 1}[port["face"]]
        key = (centre - bx, y, depth - 1 - column)
        if key not in local:
            raise SystemExit(f"port {port['id']} at {key} is not inside the model")
        local[key] = (local[key][0], "port")
        ports[port["id"]] = key

    lines = [
        "# Space Elevator cells, generated by tools/elevator/layout.py from Arffornia_Assets",
        f"# concepts/pix/space_elevator/space_elevator.bbmodel (sha256 {hashlib.sha256(raw).hexdigest()[:16]}). Do not edit.",
        "# 'phase <n> y <y>' then one row per local z from the front (0), one character per local x from -half to half;",
        "# '.' is empty, a letter is a look of the legend.",
        f"size {width} {height} {depth}",
        "legend " + " ".join(f"{letter}={look}" for look, letter in LEGEND.items()),
    ]
    lines += [f"port {name} {x} {y} {z}" for name, (x, y, z) in ports.items()]
    for phase in (FOUNDATION, TOWER, CROWN):
        for y in range(height):
            rows = [''.join(LEGEND[local[(x, y, z)][1]] if local.get((x, y, z), (0,))[0] == phase else '.'
                            for x in range(-centre, centre + 1)) for z in range(depth)]
            if any(set(row) != {'.'} for row in rows):
                lines.append(f"phase {phase} y {y}")
                lines += rows
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines) + "\n")
    counts = {p: sum(1 for v in local.values() if v[0] == p) for p in (FOUNDATION, TOWER, CROWN)}
    print(f"{len(local)} cells {counts}, ports {ports} -> {OUT}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    main(sys.argv[1])
