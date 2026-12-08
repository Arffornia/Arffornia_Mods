#!/usr/bin/env python3
"""Checks a built zone against the hub rules: python3 tools/build/check.py <zone> [--build-dir build/zones].

Reads build/zones/<zone>/<zone>.nbt and manifest.json (any structure with a manifest works). Prints a report, writes
check.json next to it and exits 1 when a P0 rule fails.
"""
import argparse
import json
import math
import os
import sys
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import nbt  # noqa: E402
from analysis import Grid, block_light, classify, dark_spawn_surfaces, line_of_sight, nearest_walk, sees_landmark, sky_access, walk_distances, HAZARDS  # noqa: E402

FIRST_GOAL_MAX = 60
GUIDE_MAX = 12
SAFE_RADIUS = 8
MAX_BRANCHES = 5
LANDMARK_RADIUS = 8.6


def load(path):
    root = nbt.read(path)
    palette = []
    for entry in root["palette"]:
        props = entry.get("Properties", {})
        state = entry["Name"] + ("[" + ",".join(f"{k}={v}" for k, v in sorted(props.items())) + "]" if props else "")
        palette.append(state)
    blocks = {}
    for b in root["blocks"]:
        state = palette[b["state"]]
        if state != "minecraft:air":
            blocks[tuple(b["pos"])] = state
    return blocks, tuple(root["size"])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("zone")
    parser.add_argument("--build-dir", default="build/zones")
    args = parser.parse_args()
    out = os.path.join(args.build_dir, args.zone)
    manifest = json.load(open(os.path.join(out, "manifest.json")))
    blocks, size = load(os.path.join(out, f"{args.zone}.nbt"))
    grid = Grid(blocks, size)
    results = []

    def rule(rid, level, ok, detail):
        results.append({"rule": rid, "level": level, "ok": bool(ok), "detail": detail})

    light = block_light(grid)
    risks = dark_spawn_surfaces(grid, light)
    sky = sum(1 for p in risks if sky_access(grid, p))
    rule("HUB-09 light", "P0", not risks,
         f"{len(risks)} dark spawnable surfaces ({sky} with sky access, {len(risks) - sky} roofed)"
         + (f"; first: {sorted(risks)[:8]}" if risks else ""))

    spawn = tuple(manifest["spawn"]["pos"])
    sx, sy, sz = spawn
    hazards = [p for p, s in blocks.items()
               if math.dist(p, spawn) <= SAFE_RADIUS and any(h == s.split("[")[0].split(":")[1] for h in HAZARDS)]
    holes = []
    for x in range(sx - SAFE_RADIUS, sx + SAFE_RADIUS + 1):
        for z in range(sz - SAFE_RADIUS, sz + SAFE_RADIUS + 1):
            if math.hypot(x - sx, z - sz) > SAFE_RADIUS:
                continue
            if not any(not classify(grid.state((x, y, z)))[1] for y in range(0, sy)):
                holes.append((x, z))
    rule("HUB-09 hazards", "P0", not hazards and not holes,
         f"{len(hazards)} lava/fire/hazard blocks and {len(holes)} void columns within {SAFE_RADIUS} blocks of spawn")

    rule("HUB-09 spawn", "P0", grid.passable(spawn) and grid.passable((sx, sy + 1, sz)) and classify(grid.state((sx, sy - 1, sz)))[3],
         f"spawn {list(spawn)} stands on {grid.state((sx, sy - 1, sz))}")

    branches = manifest["branches"]
    rule("HUB-03 branches", "P0", 0 < len(branches) <= MAX_BRANCHES, f"{len(branches)} branches: {[b['name'] for b in branches]}")

    dist = walk_distances(grid, spawn, max_cost=300, y_max=manifest["anchor"][1] + 12)
    walks = {}
    for b in branches:
        d_in = nearest_walk(dist, tuple(b["entrance"]))
        d_end = nearest_walk(dist, tuple(b["end"]))
        walks[b["name"]] = (d_in, d_end)
        rule(f"walk {b['name']}", "P0", d_in is not None and d_end is not None,
             f"entrance {round(d_in, 1) if d_in is not None else 'UNREACHABLE'} blocks, end {round(d_end, 1) if d_end is not None else 'UNREACHABLE'} blocks")
    first = [b for b in branches if b.get("first_goal")]
    for b in first:
        d = walks[b["name"]][0]
        rule("HUB-13 first goal", "P0", d is not None and d <= FIRST_GOAL_MAX,
             f"{b['name']} entrance at {round(d, 1) if d else None} blocks walked (max {FIRST_GOAL_MAX}, {round((d or 0) / 4.317, 1)} s)")

    eye = (sx + 0.5, sy + 1.62, sz + 0.5)
    for g in manifest["slots"].get("guide", []):
        gx, gy, gz = g["pos"]
        d = math.dist((gx, gz), (sx, sz))
        yaw = manifest["spawn"]["yaw"]
        look = (-math.sin(math.radians(yaw)), math.cos(math.radians(yaw)))
        to = ((gx - sx) / max(d, 1e-6), (gz - sz) / max(d, 1e-6))
        angle = math.degrees(math.acos(max(-1, min(1, look[0] * to[0] + look[1] * to[1]))))
        seen = line_of_sight(grid, eye, (gx + 0.5, gy + 1.0, gz + 0.5))
        rule("HUB-05 guide", "P0", d <= GUIDE_MAX and angle <= 50 and seen,
             f"guide {round(d, 1)} blocks from spawn, {round(angle)} deg off the spawn view, line of sight {seen}")

    marks = [tuple(p) for p in manifest["landmarks"]]
    seen_from_spawn = [p for p in marks if sees_landmark(grid, eye, p, LANDMARK_RADIUS)]
    rule("HUB-01 landmark", "P0", bool(seen_from_spawn), f"{len(seen_from_spawn)}/{len(marks)} landmark points visible from the spawn eye")
    for b in branches:
        ex, ey, ez = b["end"]
        end_eye = (ex + 0.5, ey + 1.62, ez + 0.5)
        n = sum(1 for p in marks if sees_landmark(grid, end_eye, p, LANDMARK_RADIUS))
        rule(f"HUB-10 {b['name']}", "P1", n > 0, f"{n}/{len(marks)} landmark points visible from the {b['name']} end")

    counts = Counter(s.split("[")[0].split(":")[1] for p, s in blocks.items() if p[1] >= manifest["anchor"][1] - 1)
    total = sum(counts.values())
    accents = sum(c for n, c in counts.items() if any(k in n for k in ("copper", "terracotta", "nether_brick", "purpur", "froglight", "shroomlight", "sea_lantern", "concrete")))
    rule("B3 accent share", "P1", accents / max(1, total) <= 0.10, f"accent blocks {round(100 * accents / max(1, total), 1)} % of {total} blocks above ground")
    top = ", ".join(f"{n} {c}" for n, c in counts.most_common(8))
    rule("B3 palette", "INFO", True, f"top blocks above ground: {top}")

    width = max(len(r["rule"]) for r in results)
    failed = [r for r in results if r["level"] == "P0" and not r["ok"]]
    for r in results:
        mark = "PASS" if r["ok"] else "FAIL"
        print(f"{mark} {r['level']:4} {r['rule']:<{width}}  {r['detail']}")
    with open(os.path.join(out, "check.json"), "w") as f:
        json.dump({"zone": args.zone, "results": results, "p0_failures": len(failed)}, f, indent=1)
    print(f"{len(failed)} P0 failure(s)")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
