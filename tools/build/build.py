#!/usr/bin/env python3
"""Builds a zone: python3 tools/build/build.py <zone> [--build-dir build/zones] [--resources src/main/resources].

The zone file tools/build/zones/<zone>.py defines build() -> (Zone, lamp) where lamp(zone, pos) lights a dark spot.
After the design, auto-lighting adds lamps until no monster can spawn, then the zone is exported.
"""
import argparse
import importlib
import os
import sys
import time
from collections import defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "zones"))

from analysis import Grid, block_light, dark_spawn_surfaces  # noqa: E402
from export import export  # noqa: E402


def auto_light(zone, lamp, rounds=8, cover=9):
    added = 0
    for _ in range(rounds):
        grid = Grid(zone.blocks, zone.size)
        risks = sorted(dark_spawn_surfaces(grid, block_light(grid)))
        if not risks:
            break
        buckets = defaultdict(list)
        for p in risks:
            buckets[(p[0] // 8, p[1] // 4, p[2] // 8)].append(p)
        covered = set()
        for key in sorted(buckets, key=lambda k: (-len(buckets[k]), k)):
            group = [p for p in buckets[key] if p not in covered]
            if not group:
                continue
            mx = sum(p[0] for p in group) / len(group)
            mz = sum(p[2] for p in group) / len(group)
            spot = min(group, key=lambda p: (abs(p[0] - mx) + abs(p[2] - mz), p))
            lamp(zone, spot)
            added += 1
            for p in risks:
                if abs(p[0] - spot[0]) + abs(p[1] - spot[1]) + abs(p[2] - spot[2]) <= cover:
                    covered.add(p)
    return added


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("zone")
    parser.add_argument("--build-dir", default="build/zones")
    parser.add_argument("--resources", default="src/main/resources")
    parser.add_argument("--no-auto-light", action="store_true")
    args = parser.parse_args()
    started = time.time()
    module = importlib.import_module(args.zone)
    zone, lamp = module.build()
    lamps = 0 if args.no_auto_light else auto_light(zone, lamp)
    stats = export(zone, args.build_dir, args.resources)
    print(f"zone {zone.name}: {stats['blocks']} blocks, {stats['modules']} modules, {stats['tiles']} tiles, "
          f"{lamps} lamps added by auto-light, {time.time() - started:.1f}s")


if __name__ == "__main__":
    main()
