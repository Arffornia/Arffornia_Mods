"""Writes a Zone as vanilla structure templates: the whole zone, one file per module, 48-block tiles and a manifest."""
import json
import math
import os

import nbt
from dsl import parse

DATA_VERSION = 3955
TILE = 48


def _signed(v):
    return v - (1 << 32) if v >= 1 << 31 else v


def _block_entity(spec):
    if spec["kind"] == "sign":
        lines = [json.dumps({"translate": k, "fallback": f}) for k, f in spec["lines"]]
        lines += ['""'] * (4 - len(lines))
        empty = {"messages": ['""'] * 4, "color": "black", "has_glowing_text": nbt.byte(0)}
        return {"id": "minecraft:sign", "is_waxed": nbt.byte(1),
                "front_text": {"messages": lines, "color": "orange", "has_glowing_text": nbt.byte(1)},
                "back_text": empty}
    raise ValueError(spec["kind"])


def _entity(e):
    n = e["nbt"]
    s = float(n["scale"])
    shared = {
        "id": n["id"],
        "billboard": n["billboard"],
        "Rotation": nbt.typed_list(nbt.FLOAT, [nbt.float_(n["yaw"]), nbt.float_(0.0)]),
        "transformation": {
            "left_rotation": nbt.typed_list(nbt.FLOAT, [nbt.float_(0.0)] * 3 + [nbt.float_(1.0)]),
            "right_rotation": nbt.typed_list(nbt.FLOAT, [nbt.float_(0.0)] * 3 + [nbt.float_(1.0)]),
            "translation": nbt.typed_list(nbt.FLOAT, [nbt.float_(0.0)] * 3),
            "scale": nbt.typed_list(nbt.FLOAT, [nbt.float_(s)] * 3),
        },
        "view_range": nbt.float_(3.0),
        "brightness": {"block": 15, "sky": 15},
        "Tags": nbt.typed_list(nbt.STRING, n["tags"]),
    }
    if n["id"] == "minecraft:item_display":
        return shared | {"item": {"id": n["item"], "count": 1, "components": n["components"]}, "item_display": "fixed"}
    return shared | {"text": n["text"], "background": _signed(n["background"]), "line_width": 400, "shadow": nbt.byte(1)}


def structure(zone, lo, hi, entities=True):
    """NBT root for the box lo..hi (inclusive); air is never written, placement clears the footprint first."""
    palette, index, blocks = [], {}, []
    for x in range(lo[0], hi[0] + 1):
        for y in range(lo[1], hi[1] + 1):
            for z in range(lo[2], hi[2] + 1):
                state = zone.blocks.get((x, y, z))
                if state is None or state == "minecraft:air":
                    continue
                if state not in index:
                    name, props = parse(state)
                    entry = {"Name": name}
                    if props:
                        entry["Properties"] = dict(props)
                    index[state] = len(palette)
                    palette.append(entry)
                block = {"pos": nbt.typed_list(nbt.INT, [x - lo[0], y - lo[1], z - lo[2]]), "state": index[state]}
                be = zone.block_nbt.get((x, y, z))
                if be is not None:
                    block["nbt"] = _block_entity(be)
                blocks.append(block)
    ents = []
    if entities:
        for e in zone.entities:
            px, py, pz = e["pos"]
            if lo[0] <= px < hi[0] + 1 and lo[1] <= py < hi[1] + 1 and lo[2] <= pz < hi[2] + 1:
                rel = [px - lo[0], py - lo[1], pz - lo[2]]
                ents.append({
                    "pos": nbt.typed_list(nbt.DOUBLE, [nbt.double(v) for v in rel]),
                    "blockPos": nbt.typed_list(nbt.INT, [math.floor(v) for v in rel]),
                    "nbt": _entity(e),
                })
    return {
        "DataVersion": DATA_VERSION,
        "size": nbt.typed_list(nbt.INT, [hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1]),
        "palette": nbt.typed_list(nbt.COMPOUND, palette),
        "blocks": nbt.typed_list(nbt.COMPOUND, blocks),
        "entities": nbt.typed_list(nbt.COMPOUND, ents),
    }, len(blocks)


def surface_rows(zone):
    """One string per z row, one character per x: '.' outside the footprint, else chr(48 + ground top y)."""
    rows = []
    for z in range(zone.size[2]):
        rows.append("".join(chr(48 + zone.surface[(x, z)]) if (x, z) in zone.surface else "." for x in range(zone.size[0])))
    return rows


def export(zone, build_dir, resources_dir, namespace="arffornia"):
    out = os.path.join(build_dir, zone.name)
    os.makedirs(os.path.join(out, "modules"), exist_ok=True)
    sx, sy, sz = zone.size
    root, n = structure(zone, (0, 0, 0), (sx - 1, sy - 1, sz - 1))
    nbt.write(os.path.join(out, f"{zone.name}.nbt"), root)
    for name, (lo, hi) in zone.modules.items():
        if lo is not None:
            mroot, _ = structure(zone, lo, hi, entities=True)
            nbt.write(os.path.join(out, "modules", f"{name}.nbt"), mroot)
    tile_dir = os.path.join(resources_dir, "data", namespace, "structure", "zone", zone.name)
    os.makedirs(tile_dir, exist_ok=True)
    for f in os.listdir(tile_dir):
        if f.endswith(".nbt"):
            os.remove(os.path.join(tile_dir, f))
    tiles = []
    for tx in range(math.ceil(sx / TILE)):
        for ty in range(math.ceil(sy / TILE)):
            for tz in range(math.ceil(sz / TILE)):
                lo = (tx * TILE, ty * TILE, tz * TILE)
                hi = (min(sx, lo[0] + TILE) - 1, min(sy, lo[1] + TILE) - 1, min(sz, lo[2] + TILE) - 1)
                troot, count = structure(zone, lo, hi)
                if count == 0 and not troot["entities"].value[1]:
                    continue
                tile_id = f"t_{tx}_{ty}_{tz}"
                nbt.write(os.path.join(tile_dir, f"{tile_id}.nbt"), troot)
                tiles.append({"id": f"{namespace}:zone/{zone.name}/{tile_id}", "offset": list(lo)})
    spawn = zone.slots[zone.meta["spawn_slot"]][0]
    manifest = {
        "zone": zone.name,
        "size": list(zone.size),
        "anchor": zone.meta["anchor"],
        "terrain": {"blend": zone.meta.get("blend", 7), "surface": surface_rows(zone)},
        "spawn": spawn,
        "tiles": tiles,
        "slots": {k: v for k, v in zone.slots.items() if k != zone.meta["spawn_slot"]},
        "branches": zone.branches,
        "landmarks": zone.landmarks,
        "cameras": zone.cameras,
        "entity_tag": f"arffornia_zone_{zone.name}",
    }
    if zone.tether_line:
        ax, ay, az = zone.meta["anchor"]
        line = zone.tether_line
        manifest["tether"] = {"axis": [line["axis"][0] - ax, line["axis"][1] - az],
                              "track": [line["track"][0] - ax, line["track"][1] - az],
                              "base": line["base"] - ay, "summit": line["summit"] - ay,
                              "sections": [[y - ay, r] for y, r in line["sections"]]}
    text = json.dumps(manifest, indent=1)
    manifest_dir = os.path.join(resources_dir, "data", namespace, "arffornia_zone")
    os.makedirs(manifest_dir, exist_ok=True)
    with open(os.path.join(manifest_dir, f"{zone.name}.json"), "w") as f:
        f.write(text + "\n")
    with open(os.path.join(out, "manifest.json"), "w") as f:
        f.write(text + "\n")
    return {"blocks": n, "tiles": len(tiles), "modules": len(zone.modules)}
