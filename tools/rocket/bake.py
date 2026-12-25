#!/usr/bin/env python3
"""Bake the rocket .bbmodel into what the mod reads: `make rocket-model ASSETS=<Arffornia_Assets checkout>`.

python3 tools/rocket/bake.py <model.bbmodel, beside its c6_groups.json> <dir of c5_spec.mjs>   (needs node and numpy)
  assets/arffornia/rocket/level<n>.bin, textures/rocket/site.png   the meshes and their texture
  arffornia/rocket/site.txt                                        stands, ports, levels and collision cells, for the server too

A bone the game can move (the names of RocketBone.java) keeps its own matrix. Every other bone is melted into its
nearest moving parent, in the pose its level gives it at rest: a new or renamed still bone needs no code.
Quads are sorted by size, largest first, so a level of detail is a shorter prefix of the same buffer.
"""
import base64
import json
import math
import re
import struct
import subprocess
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/arffornia"
SITE = ROOT / "src/main/resources/arffornia/rocket/site.txt"
MOVING = {name.lower() for name in re.findall(r"\b[A-Z][A-Z0-9_]+\b", re.search(r"enum RocketBone \{(.*?);", (
    ROOT / "src/main/java/fr/thegostsniperfr/arffornia/rocket/RocketBone.java").read_text(), re.S).group(1))}
# Marks of later flights and of missing goods, which nothing shows yet; the launch post, for which the game's own console stands; everything
# around the pad, which stays 24 x 30 blocks at every level: side quays, tanks, wheel, power hall, paths, fences, signs and lamp posts.
DROPPED = re.compile(r"^(badge\d|mark\d|miss\d|post|lp_\w+|lm_[lr]|(stand|pal)[12]|ground_\d|kerb_\d_\d|studs_go|bar_[lr]|in_\w+|farm|pipes_\w+|plot_\w+)$")
# The same for loose cubes: the dock under the post, its rails, a drawn console that answered nobody, and the drains and their covers.
DROPPED_CUBES = re.compile(r"^(gr_\w+|dock(_\w+)?|pad_(foot|plate|slab)|column(_head)?|desk|lever_\w+|conduit(_port)?)([#-]?\d+)*$")
# The model's sample goods: the game draws the items the team really brought in their place (QuayGoods.java). A pallet keeps its skids.
GOODS = re.compile(r"^(unit\d_\d|load\d+)$")
# What the stands' boards and tags picture of those samples; QuayRenderer writes the real ones on the boards.
PICTURED = re.compile(r"^(st\d_dtag|lit_board_got\d)")
SKIDS = re.compile(r"^un\d\d_(skid|wedge)")
# Parts the model leaves a few pixels away from what carries them, moved until they touch it.
SEATED = {"fl_gl": (10, -3, 0), "fl_gr": (-10, -3, 0), "lit_bay_strip": (0, 4, 0)}
# The motion hangs the hook this far under the top of its ropes; the model's ropes are shorter, and left a gap once stretched.
ROPE_LENGTH = 100
# Which build step raises a bone; everything else belongs to the first one.
STEPS = [(3, re.compile(r"^(slew|ship|booster_\w+|bst|in_\w+|plot_\w+|pipes_\w+|hose_\w+|yard4|soot\w*|mv_qd_\w+)$")),
         (2, re.compile(r"^(bay\d?|mv_pump|tw_top|carriage|fl_g\w|mast_top|mv_lift|frost_t\w)$"))]
# Loose cubes hung on the tower's posts, which the second step raises; only its feet belong to the foundation.
TOWER_CUBES = re.compile(r"^(lit_)?(tw_(?!footing|boot|shoe)|red_tw|gal_|lf_|ln_)")
CONTROLLER = (0, 0, 9)
# The site's ground, x then z: players build right up to it, so no level may pass it. The tower's railings lean out by a hair.
GROUND = (-12, 12, -12, 18)
# What leaves the pad, and what lies on its skin or in its hold: no wall of its own. Nor have the hold's doors, which stand open at rest.
FLYING = ("ship", "booster_l", "booster_r")
SKIN = re.compile(r"^(load|soot|frost|door)")
# The pennant's cloth: a player flies through it.
CLOTH = re.compile(r"^(team|ink)_(pn|pennant)")
PAD_TOP = 23 * 16
# Lamp classes, in the order of RocketLights.Lamp; the longest match wins.
LAMPS = ["red", "fl", "arm", "ca", "lever", "house", "dock", "sign", "guide", "stand", "yard", "plot", "gauge", "cap", "bay", "go", "warn", "other"]
COUNTDOWN, TOWER = 20, 30
FACES = {
    "south": lambda a, b: [(a[0], b[1], b[2]), (b[0], b[1], b[2]), (a[0], a[1], b[2]), (b[0], a[1], b[2])],
    "north": lambda a, b: [(b[0], b[1], a[2]), (a[0], b[1], a[2]), (b[0], a[1], a[2]), (a[0], a[1], a[2])],
    "east": lambda a, b: [(b[0], b[1], b[2]), (b[0], b[1], a[2]), (b[0], a[1], b[2]), (b[0], a[1], a[2])],
    "west": lambda a, b: [(a[0], b[1], a[2]), (a[0], b[1], b[2]), (a[0], a[1], a[2]), (a[0], a[1], b[2])],
    "up": lambda a, b: [(a[0], b[1], a[2]), (b[0], b[1], a[2]), (a[0], b[1], b[2]), (b[0], b[1], b[2])],
    "down": lambda a, b: [(a[0], a[1], b[2]), (b[0], a[1], b[2]), (a[0], a[1], a[2]), (b[0], a[1], a[2])],
}
AHEAD = {"south": (0, 0, 1), "north": (0, 0, -1), "east": (1, 0, 0), "west": (-1, 0, 0)}
IDENTITY = ((1, 0, 0, 0), (0, 1, 0, 0), (0, 0, 1, 0))


def mul(m, n):
    n4 = (*n, (0, 0, 0, 1))
    return tuple(tuple(sum(m[r][k] * n4[k][c] for k in range(4)) for c in range(4)) for r in range(3))


def shift(v):
    return ((1, 0, 0, v[0]), (0, 1, 0, v[1]), (0, 0, 1, v[2]))


def turn(degrees):
    """Rz * Ry * Rx, the order Blockbench uses."""
    (sx, cx), (sy, cy), (sz, cz) = ((math.sin(math.radians(d)), math.cos(math.radians(d))) for d in degrees)
    x = ((1, 0, 0, 0), (0, cx, -sx, 0), (0, sx, cx, 0))
    y = ((cy, 0, sy, 0), (0, 1, 0, 0), (-sy, 0, cy, 0))
    z = ((cz, -sz, 0, 0), (sz, cz, 0, 0), (0, 0, 1, 0))
    return mul(z, mul(y, x))


def about(pivot, rotation):
    if not rotation or not any(rotation):
        return IDENTITY
    return mul(shift(pivot), mul(turn(rotation), shift([-v for v in pivot])))


def at(m, p):
    return tuple(m[r][0] * p[0] + m[r][1] * p[1] + m[r][2] * p[2] + m[r][3] for r in range(3))


def lamp(name):
    if not name.startswith("lit_"):
        return 0
    key = name[4:].split("#")[0]
    for prefix, first in (("cd", COUNTDOWN), ("tl", TOWER)):
        if re.fullmatch(prefix + r"\d", key):
            return first + int(key[-1])
    match = max((k for k in LAMPS if key.startswith(k)), key=len, default="other")
    return LAMPS.index(match) + 1


def paint(name):
    """0 for the texture as it is, 1 for the team's colour, 2 for its ink: the order of RocketModel.Paint."""
    return 1 if name.startswith("team_") else 2 if name.startswith("ink_") else 0


def check_groups(groups):
    """The model's own list of parts and lamps: a lamp class the game has no brightness for stops the export."""
    unknown = set(groups["lampClasses"]) - set(LAMPS)
    missing = MOVING - {bone["name"] for bone in groups["core"] + groups["ground"]}
    if unknown or missing:
        sys.exit(f"lamp classes without a brightness in RocketLights: {sorted(unknown)}; bones the game moves and the model lost: {sorted(missing)}")


def step_of(name, inherited):
    return next((step for step, names in STEPS if names.match(name)), inherited)


def lengthen_ropes(nodes, by_id):
    for node in nodes:
        if isinstance(node, dict) and node["name"] == "rope":
            for cube in node["children"]:
                by_id[cube]["from"][1] = node["origin"][1] - ROPE_LENGTH
        elif isinstance(node, dict):
            lengthen_ropes(node["children"], by_id)


def bake(model, spec, level, cells, hull):
    by_id = {e["uuid"]: e for e in model["elements"]}
    width, height = model["resolution"]["width"], model["resolution"]["height"]
    pose = spec["poses"][level]
    lengthen_ropes(model["outliner"], by_id)
    # Three still groups, one per build step, so that one buffer holds the site at every step.
    bones = [(f"step{n}", -1, IDENTITY, (0, 0, 0), n) for n in (1, 2, 3)]
    quads, ports, fronts = [], {}, {}

    def cube(e, bone, m, pivot, step, port, staked, stood):
        m = mul(mul(m, shift(SEATED.get(e["name"], (0, 0, 0)))), about(e.get("origin") or pivot, e.get("rotation")))
        # The pad is 21 blocks high: a loose cube that passes it belongs to the tower.
        if bone == 0 and TOWER_CUBES.match(e["name"]) or bone == 0 and max(at(m, p)[1] for face in ("up", "down") for p in FACES[face](e["from"], e["to"])) > PAD_TOP:
            bone, step = 1, 2
        if CLOTH.match(e["name"]):
            pass
        elif bone < 3 and not staked:
            solid(e, m, step, port, cells)
        elif stood:
            solid(e, mul(stood, m), 3, None, hull)
        for side, corners in FACES.items():
            face = e["faces"].get(side)
            if not face or face.get("texture") is None:
                continue
            c = [at(m, p) for p in corners(e["from"], e["to"])]
            a, b = [c[2][i] - c[0][i] for i in range(3)], [c[1][i] - c[0][i] for i in range(3)]
            n = (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
            area = math.sqrt(sum(v * v for v in n))
            if area < 1e-6:
                continue
            u0, v0, u1, v1 = (face["uv"][0] / width, face["uv"][1] / height, face["uv"][2] / width, face["uv"][3] / height)
            uv = [(u0, v0), (u1, v0), (u0, v1), (u1, v1)]
            quads.append((math.sqrt(area) / 16, bone, lamp(e["name"]), paint(e["name"]), [(*[x / 16 for x in c[i]], *uv[i]) for i in (0, 2, 3, 1)], [v / area for v in n]))

    def solid(e, m, step, port, cells):
        """Marks the texels this cube fills, two apart, in the cells it enters."""
        axes = []
        for lo, hi in zip(map(min, zip(e["from"], e["to"])), map(max, zip(e["from"], e["to"]))):
            axes.append(np.linspace(lo + min(0.5, (hi - lo) / 2), hi - min(0.5, (hi - lo) / 2), max(1, math.ceil((hi - lo) / 2))))
        p = np.stack(np.meshgrid(*axes, indexing="ij"), -1).reshape(-1, 3)
        r = np.array(m)
        world = p @ r[:, :3].T + r[:, 3]
        cell = np.floor(world / 16).astype(int)
        for c in np.unique(cell, axis=0):
            inside = world[(cell == c).all(1)] - c * 16
            key = tuple(int(v) for v in c)
            old = cells.setdefault(key, [step, [], None])
            old[0] = min(old[0], step)
            old[1].append(inside)
        if port is not None:
            ports.setdefault(port, []).append(world)

    def walk(nodes, bone, m, pivot, step, port, staked, stood=None, goods=False):
        for node in nodes:
            if isinstance(node, str):
                if by_id[node].get("visibility") is not False and not PICTURED.match(by_id[node]["name"]) and not (goods and not SKIDS.match(by_id[node]["name"])):
                    cube(by_id[node], bone, m, pivot, step, port, staked, stood)
                continue
            name = node["name"]
            still = pose.get(name, {})
            if DROPPED.match(name) or name not in MOVING and still.get("s") and still["s"][0] < 0.05:
                continue
            here = step_of(name, step)
            o, r = node.get("origin") or (0, 0, 0), node.get("rotation") or (0, 0, 0)
            socket = name if re.fullmatch(r"port\w", name) else port
            # Stakes of what comes next only mark the ground: players may still build there.
            marks = staked or name.startswith("plot_")
            if name in MOVING:
                rel = mul(m, shift(o))
                bones.append((name, bone, tuple((*row[:3], row[3] / 16) for row in rel), r, here))
                flies = name in FLYING and (not name.startswith("booster") or spec["levels"][level]["boosters"])
                placed = mul(mul(stood or IDENTITY, rel), turn(r)) if flies or stood and not SKIN.match(name) else None
                walk(node["children"], len(bones) - 1, shift([-v for v in o]), o, here, socket, marks, placed, bool(GOODS.match(name)))
                continue
            turned = [a + b for a, b in zip(r, still.get("r") or (0, 0, 0))]
            grown = still.get("s") or (1, 1, 1)
            scale = ((grown[0], 0, 0, 0), (0, grown[1], 0, 0), (0, 0, grown[2], 0))
            moved = mul(m, mul(shift([a + b for a, b in zip(still.get("p") or (0, 0, 0), SEATED.get(name, (0, 0, 0)))]), mul(shift(o), mul(mul(turn(turned), scale), shift([-v for v in o])))))
            if socket == name:
                # A port is modelled with its mouth to the north, then turned.
                fronts[name] = side_of([-row[2] for row in moved])
            walk(node["children"], here - 1 if bone < 3 else bone, moved, o, here, socket, marks, stood)

    walk([node for node in model["outliner"] if not (isinstance(node, str) and DROPPED_CUBES.match(by_id[node]["name"]))], 0, IDENTITY, (0, 0, 0), 1, None, False)
    if len(bones) > 127:
        raise SystemExit(f"level {level} moves {len(bones)} bones, a draw holds 127")
    fixed = sorted((q for q in quads if q[1] < 3), key=lambda q: -q[0])
    moving = sorted((q for q in quads if q[1] >= 3), key=lambda q: -q[0])
    out = bytearray(b"ARFS" + struct.pack(">h", len(bones)))
    for name, parent, rel, rest, step in bones:
        raw = name.encode()
        out += struct.pack(">H", len(raw)) + raw + struct.pack(">hB12f3f", parent, step, *[v for row in rel for v in row], *rest)
    for part in (fixed, moving):
        out += struct.pack(">i", len(part))
        for size, bone, lit, painted, corners, normal in part:
            out += struct.pack(">fBBB3f", size, bone, lit, painted, *normal)
            for corner in corners:
                out += struct.pack(">5f", *corner)
    (ASSETS / f"rocket/level{level}.bin").write_bytes(out)
    print(f"level {level}: {len(bones)} matrices, {len(fixed)} fixed and {len(moving)} moving quads, {len(out) // 1024} KiB")
    return ports, fronts


def side_of(v):
    x, _, z = v
    return ("east" if x > 0 else "west") if abs(x) > abs(z) else "south" if z > 0 else "north"


def octants(points):
    """Which of the eight half-block cubes of a cell are solid, as bits x + 2y + 4z. Films thinner than 3 texels are not."""
    mask, half = 0, (points >= 8).astype(int)
    for bit in range(8):
        inside = points[(half == (bit & 1, bit >> 1 & 1, bit >> 2)).all(1)]
        spread = np.ptp(inside, axis=0) + 1 if len(inside) else (0, 0, 0)
        if len(inside) >= 4 and spread[1] >= 3 and max(spread[0], spread[2]) >= 3:
            mask |= 1 << bit
    return mask


def runs(head, rows):
    """One line per run of equal cells along x."""
    lines = []
    for (step, y, z), row in sorted(rows.items()):
        xs, start = sorted(row), 0
        for i in range(1, len(xs) + 1):
            if i == len(xs) or xs[i] != xs[i - 1] + 1 or row[xs[i]] != row[xs[start]]:
                lines.append(f"{head} {step} {y} {z} {xs[start]} {xs[i - 1]} {row[xs[start]]}")
                start = i
    return lines


def main():
    model = json.loads(Path(sys.argv[1]).read_text())
    check_groups(json.loads(Path(sys.argv[1]).with_name("c6_groups.json").read_text()))
    spec = json.loads(subprocess.run(["node", Path(__file__).with_name("spec.mjs"), sys.argv[2]], check=True, capture_output=True, text=True).stdout)
    (ASSETS / "rocket").mkdir(exist_ok=True)
    (ASSETS / "textures/rocket").mkdir(exist_ok=True)
    (ASSETS / "textures/rocket/site.png").write_bytes(base64.b64decode(model["textures"][0]["source"].split(",", 1)[1]))
    lines = ["# Generated by tools/rocket/bake.py, do not edit. Blocks and texels of the model: x east, y up, z towards the front.",
             "# hull: the same as cell, for the rocket itself, solid only while it stands on its pad",
             "# cell <level> <step> <y> <z> <first x> <last x> <solid eighths, bit x + 2y + 4z>"]
    lines.append("# port <level> <name> <x> <y> <z> <side its mouth opens to>")
    lines += [f"stand {i} {x:g} {z:g} {yaw:g}" for i, ((x, z), yaw) in enumerate(zip(spec["stands"], spec["yaw"]))]
    for level in spec["levels"]:
        lines.append(f"level {level['i']} top {level['top']:g} tip {level.get('tip') or 508 + level['top']:g} tow {level['tow']:g} lift {level['lift']:g} boosters {int(level['boosters'])} bells {level['bells']} "
                     f"ship {level['ship']:.6f} boost {level['boost']:.6f} power {level['power']:g} stands {','.join(map(str, level['stands']))}")
    for level in range(len(spec["levels"])):
        cells, hull = {}, {}
        ports, fronts = bake(model, spec, level, cells, hull)
        taken = {}
        for name, clouds in ports.items():
            middle = np.concatenate(clouds)
            cell = tuple(int(v) for v in np.floor((middle.min(0) + middle.max(0)) / 32))
            taken[cell] = name
            lines.append(f"port {level} {name[4:]} {cell[0]} {cell[1]} {cell[2]} {fronts[name]}")
        # The bollard beside a port leans a hair into the place before its mouth, where a hopper or a belt goes.
        mouths = {tuple(a + b for a, b in zip(cell, AHEAD[fronts[name]])) for cell, name in taken.items()}
        rows = {}
        for cell, (step, clouds, _) in cells.items():
            if cell == CONTROLLER or cell == (CONTROLLER[0], 1, CONTROLLER[2]) or cell[1] < 0 or cell in taken or not (GROUND[0] <= cell[0] < GROUND[1] and GROUND[2] <= cell[2] < GROUND[3]):
                continue
            mask = 0 if cell in mouths else octants(np.concatenate(clouds))
            if mask or cell[1] == 0:
                rows.setdefault((step, cell[1], cell[2]), {})[cell[0]] = mask
        lines += runs(f"cell {level}", rows)
        used = {(x, y, z) for (_, y, z), row in rows.items() for x in row} | set(taken)
        shell = {}
        for cell, (step, clouds, _) in hull.items():
            mask = octants(np.concatenate(clouds))
            if mask and cell not in used and cell[1] > 1:
                shell.setdefault((step, cell[1], cell[2]), {})[cell[0]] = mask
        lines += runs(f"hull {level}", shell)
        print(f"  {sum(map(len, shell.values()))} cells of the rocket itself")
        solid = [c for row in rows.items() for c in row[1].items() if c[1]]
        box = np.array([(x, y, z) for (_, y, z), row in rows.items() for x in row])
        print(f"  {len(solid)} solid cells and {sum(len(r) for r in rows.values()) - len(solid)} films, from {box.min(0)} to {box.max(0)}, ports {taken}")
    SITE.parent.mkdir(parents=True, exist_ok=True)
    SITE.write_text("\n".join(lines) + "\n")
    print(f"{SITE.stat().st_size // 1024} KiB -> {SITE}")


if __name__ == "__main__":
    main()
