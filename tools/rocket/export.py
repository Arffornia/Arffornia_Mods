#!/usr/bin/env python3
"""Bake one level of the rocket .bbmodel into the mesh the mod draws.

python3 tools/rocket/export.py <c5_rocket.bbmodel>  -> assets/arffornia/rocket/middle.bin and textures/rocket/middle.png

Bones listed in MOVING keep their own matrix; every other bone is melted into its nearest moving parent. Quads are
sorted by size, largest first, so a level of detail is a shorter prefix of the same buffer.
"""
import base64
import json
import math
import re
import struct
import sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/arffornia"
MOVING = re.compile(
    r"^(ship|booster_[lr]|gridfin_\w+|flap_[lr]|door_[lr]|load\d+|soot_\w+|soot2_\w+|frost_\w+|hold\d|carriage|jaw_[lr]|finger_[lr]"
    r"|arm_[lr]|fore_[lr]|head_[lr]|claw_\w+|counterweight|winch|cable_[lr]|slew|boom|trolley|hang|rope|hook|sling|hose_\w+|lever"
    r"|pal\d|unit\d_\d|cur\d_\d|wheel|pinion|portk_gear)$")
# What the "middle" level does not show, see levelPose in c5_motion.mjs, and marks of later flights.
DROPPED = re.compile(r"^(bell1|sg_pods|sg_cap|sg_extra|nm_short|bx_[lr]|bay8|in_power|plot_winch|plot_fuel|yard4|badge[2-9]|mark[5-9])$")
# Lamp classes, in the order of RocketMotion.Lamp; the longest match wins.
LAMPS = ["red", "fl", "arm", "ca", "lever", "house", "dock", "sign", "guide", "stand", "yard", "plot", "gauge", "cap", "bay", "other"]
COUNTDOWN, TOWER = 20, 30
FACES = {
    "south": lambda a, b: [(a[0], b[1], b[2]), (b[0], b[1], b[2]), (a[0], a[1], b[2]), (b[0], a[1], b[2])],
    "north": lambda a, b: [(b[0], b[1], a[2]), (a[0], b[1], a[2]), (b[0], a[1], a[2]), (a[0], a[1], a[2])],
    "east": lambda a, b: [(b[0], b[1], b[2]), (b[0], b[1], a[2]), (b[0], a[1], b[2]), (b[0], a[1], a[2])],
    "west": lambda a, b: [(a[0], b[1], a[2]), (a[0], b[1], b[2]), (a[0], a[1], a[2]), (a[0], a[1], b[2])],
    "up": lambda a, b: [(a[0], b[1], a[2]), (b[0], b[1], a[2]), (a[0], b[1], b[2]), (b[0], b[1], b[2])],
    "down": lambda a, b: [(a[0], a[1], b[2]), (b[0], a[1], b[2]), (a[0], a[1], a[2]), (b[0], a[1], a[2])],
}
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


def main():
    model = json.loads(Path(sys.argv[1]).read_text())
    by_id = {e["uuid"]: e for e in model["elements"]}
    width, height = model["resolution"]["width"], model["resolution"]["height"]
    bones = [("root", -1, IDENTITY, (0, 0, 0))]
    quads = []

    def cube(e, bone, m, pivot):
        m = mul(m, about(e.get("origin") or pivot, e.get("rotation")))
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
            quads.append((math.sqrt(area) / 16, bone, lamp(e["name"]), [(*[x / 16 for x in c[i]], *uv[i]) for i in (0, 2, 3, 1)], [v / area for v in n]))

    def walk(nodes, bone, m, pivot):
        for node in nodes:
            if isinstance(node, str):
                if by_id[node].get("visibility") is not False:
                    cube(by_id[node], bone, m, pivot)
                continue
            if DROPPED.match(node["name"]):
                continue
            o, r = node.get("origin") or (0, 0, 0), node.get("rotation") or (0, 0, 0)
            if MOVING.match(node["name"]):
                rel = mul(m, shift(o))
                bones.append((node["name"], bone, tuple((*row[:3], row[3] / 16) for row in rel), r))
                walk(node["children"], len(bones) - 1, shift([-v for v in o]), o)
            else:
                walk(node["children"], bone, mul(m, about(o, r)), o)

    walk(model["outliner"], 0, IDENTITY, (0, 0, 0))
    # A bone that only carries others keeps its matrix; one that carries nothing at all is dead weight.
    fixed = sorted((q for q in quads if q[1] == 0), key=lambda q: -q[0])
    moving = sorted((q for q in quads if q[1] != 0), key=lambda q: -q[0])
    out = bytearray(b"ARFR" + struct.pack(">h", len(bones)))
    for name, parent, rel, rest in bones:
        raw = name.encode()
        out += struct.pack(">H", len(raw)) + raw + struct.pack(">h12f3f", parent, *[v for row in rel for v in row], *rest)
    for part in (fixed, moving):
        out += struct.pack(">i", len(part))
        for size, bone, lit, corners, normal in part:
            out += struct.pack(">fBB3f", size, bone, lit, *normal)
            for corner in corners:
                out += struct.pack(">5f", *corner)
    (ASSETS / "rocket").mkdir(exist_ok=True)
    (ASSETS / "textures/rocket").mkdir(exist_ok=True)
    (ASSETS / "rocket/middle.bin").write_bytes(out)
    (ASSETS / "textures/rocket/middle.png").write_bytes(base64.b64decode(model["textures"][0]["source"].split(",", 1)[1]))
    print(f"{len(bones)} matrices, {len(fixed)} fixed and {len(moving)} moving quads, {len(out) // 1024} KiB")
    for limit in (0.1, 0.25, 0.5, 1):
        print(f"  quads of at least {limit} block: {sum(q[0] >= limit for q in fixed)} fixed, {sum(q[0] >= limit for q in moving)} moving")


if __name__ == "__main__":
    main()
