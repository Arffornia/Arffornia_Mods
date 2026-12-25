#!/usr/bin/env python3
"""What the mod's own pictures and models cost, computed from the files: `make perf-textures`.

Everything here is COMPUTED, nothing is measured on a card. Pictures are counted as RGBA, 4 bytes a pixel, which is how
the game uploads them, plus the reduced copies (mipmaps) of the path that loads them. An animated sprite takes one frame
of the block atlas. The atlas itself is a power of two shared with every other mod: its size is in the game's log
("Created: 8192x8192x4 minecraft:textures/atlas/blocks.png-atlas"), so our share only counts when it crosses a step.
"""
import json
import struct
import sys
from collections import defaultdict
from pathlib import Path

import numpy as np
from PIL import Image

MIB = 1024 * 1024
ATLAS_LEVELS, ROCKET_LEVELS = 4, 3
# DefaultVertexFormat.NEW_ENTITY and BLOCK
ENTITY_VERTEX, BLOCK_VERTEX = 36, 32


def with_mipmaps(width, height, levels):
    return 4 * sum(max(1, width >> n) * max(1, height >> n) for n in range(levels + 1))


def frame(path, width, height):
    meta = path.with_name(path.name + ".mcmeta")
    if not meta.exists():
        return width, height, None
    animation = json.loads(meta.read_text())["animation"]
    side = min(width, height)
    return animation.get("width", side), animation.get("height", side), animation


def place(rel, skins):
    """Where a picture goes, and how many reduced copies it gets there."""
    if rel.startswith("rocket/"):
        return "launch site (from the first site in view)", ROCKET_LEVELS
    if rel.startswith("gui/title/menu/"):
        return "title screen (freed on joining a world)", 0 if rel.endswith("plates.png") else None
    if rel.startswith("gui/"):
        return "screens (from the first time one is open)", 0
    if rel.removesuffix(".png").removesuffix("_glowmask") in skins:
        return "machine skins (from the first machine in view)", 0
    return "block atlas (always)", ATLAS_LEVELS


def pictures(assets):
    skins = {f"block/{p.name.removesuffix('.geo.json')}" for p in (assets / "geo/block").glob("*.geo.json")}
    root = assets / "textures"
    for path in sorted([*root.rglob("*.png"), *root.rglob("*.jpg")]):
        with Image.open(path) as image:
            width, height = image.size
        rel = path.relative_to(root).as_posix()
        where, levels = place(rel, skins)
        w, h, animation = frame(path, width, height)
        if levels is None:
            levels = max(w, h).bit_length() - 1
        yield {"file": rel, "size": f"{width}x{height}", "where": where, "bytes": with_mipmaps(w, h, levels), "animation": animation, "frame": (w, h)}


def json_models(*roots):
    for root in roots:
        for path in sorted((root / "models/block").rglob("*.json")):
            model = json.loads(path.read_text())
            if model.get("elements"):
                yield path.relative_to(root / "models/block").as_posix().removesuffix(".json"), model


def texels_per_block(assets, models):
    """The middle density of each picture's faces: Minecraft's own blocks have 16."""
    found = defaultdict(list)
    for _, model in models:
        for element in model["elements"]:
            x, y, z = (abs(b - a) for a, b in zip(element["from"], element["to"]))
            for side, face in element["faces"].items():
                name = model.get("textures", {}).get(face["texture"].lstrip("#"), "")
                path = assets / "textures" / f"{name.removeprefix('arffornia:')}.png"
                across = z if side in ("east", "west") else x
                if name.startswith("arffornia:") and path.exists() and "uv" in face and across >= 1 and face.get("rotation", 0) % 180 == 0:
                    with Image.open(path) as image:
                        width = frame(path, *image.size)[0]
                    found[name.removeprefix("arffornia:")].append(abs(face["uv"][2] - face["uv"][0]) * width / across)
    return {name: float(np.median(values)) for name, values in found.items()}


def geo_faces(path, mask):
    """Faces of a GeckoLib model, and those of the cubes that show a lit pixel of the glow mask."""
    faces = glowing = 0
    for geometry in json.loads(path.read_text())["minecraft:geometry"]:
        for cube in (c for bone in geometry["bones"] for c in bone.get("cubes", [])):
            faces += len(cube["uv"])
            if mask is not None and any(is_lit(mask, face) for face in cube["uv"].values()):
                glowing += len(cube["uv"])
    return faces, glowing


def is_lit(mask, face):
    (u, v), (w, h) = face["uv"], face["uv_size"]
    left, right, top, bottom = min(u, u + w), max(u, u + w), min(v, v + h), max(v, v + h)
    return bool(mask[int(np.floor(top)):int(np.ceil(bottom)), int(np.floor(left)):int(np.ceil(right))].any())


def rocket_level(path):
    """(faces that stay, faces that move, lowest row used as a share of the picture) of a baked level: the layout RocketModel reads."""
    data = path.read_bytes()
    at = 4
    parts, = struct.unpack_from(">h", data, at)
    at += 2
    for _ in range(parts):
        at += 2 + struct.unpack_from(">H", data, at)[0] + 2 + 1 + 15 * 4
    counts, lowest = [], 0.0
    quad = np.dtype([("size", ">f4"), ("ids", "u1", 3), ("normal", ">f4", 3), ("corners", ">f4", (4, 5))])
    for _ in range(2):
        count, = struct.unpack_from(">i", data, at)
        quads = np.frombuffer(data, quad, count, at + 4)
        at += 4 + count * quad.itemsize
        counts.append(count)
        lowest = max(lowest, float(quads["corners"][:, :, 4].max()))
    return counts[0], counts[1], lowest


def report(assets, generated):
    files = list(pictures(assets))
    models = list(json_models(assets, generated))
    groups = defaultdict(list)
    for f in files:
        groups[f["where"]].append(f)
    print("# Our textures and models, computed from the files\n\n| Where | Files | Memory on the card (MiB) |\n|---|---|---|")
    for where, group in sorted(groups.items(), key=lambda g: -sum(f["bytes"] for f in g[1])):
        print(f"| {where} | {len(group)} | {sum(f['bytes'] for f in group) / MIB:.2f} |")
    print("\nThe title screen holds one of its four places at a time, two while one fades into the next.\n")
    density = texels_per_block(assets, models)
    print("| Largest pictures | Size | Memory (MiB) | Texels per block |\n|---|---|---|---|")
    for f in sorted(files, key=lambda f: -f["bytes"])[:24]:
        texels = density.get(f["file"].removesuffix(".png"))
        print(f"| {f['file']} | {f['size']} | {f['bytes'] / MIB:.2f} | {'' if texels is None else f'{texels:.0f}'} |")
    print("\n| Animated sprite | Frame | Uploads a second | Sent to the card (MiB/s) |\n|---|---|---|---|")
    for f in (f for f in files if f["animation"] is not None):
        rate = 20 / f["animation"].get("frametime", 1)
        print(f"| {f['file']} | {f['frame'][0]}x{f['frame'][1]} | {rate:g} | {f['bytes'] * rate / MIB:.2f} |")
    print("\n| Machine drawn every frame | Faces | Drawn again by the glow layer | Without the sorting of GlowingCubes |\n|---|---|---|---|")
    for path in sorted((assets / "geo/block").glob("*.geo.json")):
        name = path.name.removesuffix(".geo.json")
        mask = assets / f"textures/block/{name}_glowmask.png"
        faces, glowing = geo_faces(path, np.array(Image.open(mask).convert("RGBA"))[..., 3] > 0 if mask.exists() else None)
        print(f"| {name} | {faces} | {glowing} | {faces if mask.exists() else 0} |")
    print("\n| Launch site level | Still faces | Moving faces | Vertices on the card (MiB) | Picture used down to |\n|---|---|---|---|---|")
    for path in sorted((assets / "rocket").glob("level*.bin")):
        fixed, moving, lowest = rocket_level(path)
        print(f"| {path.stem} | {fixed} | {moving} | {(fixed + moving) * 4 * ENTITY_VERTEX / MIB:.2f} | {lowest:.0%} |")
    print("\n| Heaviest block models (in the chunk, drawn once) | Faces | KiB for each block |\n|---|---|---|")
    for name, faces in sorted(((n, sum(len(e["faces"]) for e in m["elements"])) for n, m in models), key=lambda m: -m[1])[:12]:
        print(f"| {name} | {faces} | {faces * 4 * BLOCK_VERTEX / 1024:.0f} |")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("usage: textures.py <assets/arffornia> <generated assets/arffornia>")
    report(Path(sys.argv[1]), Path(sys.argv[2]))
