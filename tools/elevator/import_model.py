#!/usr/bin/env python3
"""Exports the Space Elevator GeckoLib model from an Arffornia_Assets checkout and copies it into the mod.

    python3 tools/elevator/import_model.py <Arffornia_Assets checkout>

Runs the Assets exporter (tools/pix/geckolib.mjs space_elevator), then writes geo/block, animations/block and
textures/block space_elevator files under src/main/resources/assets/arffornia/.

GeckoLib 4 reads keyframes in file order and the exporter writes them from a JavaScript object, which puts integer
times ("0", "4") before fractional ones ("0.24"); the keyframes are re-sorted by time here, or GeckoLib plays them
with negative lengths.
"""
import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

MODEL = "space_elevator"
ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/arffornia"


def sort_keyframes(animation):
    for anim in animation["animations"].values():
        for channels in anim.get("bones", {}).values():
            for name, track in channels.items():
                if isinstance(track, dict):
                    channels[name] = dict(sorted(track.items(), key=lambda kv: float(kv[0])))
    return animation


def main(assets_repo):
    exporter = Path(assets_repo) / "tools/pix/geckolib.mjs"
    if not exporter.is_file():
        raise SystemExit(f"{exporter} not found: pass an Arffornia_Assets checkout")
    with tempfile.TemporaryDirectory() as out:
        subprocess.run(["node", str(exporter), MODEL, "--out", out], check=True)
        out = Path(out)
        animation = sort_keyframes(json.loads((out / f"{MODEL}.animation.json").read_text()))
        (ASSETS / "animations/block" / f"{MODEL}.animation.json").write_text(json.dumps(animation, indent=1) + "\n")
        shutil.copyfile(out / f"{MODEL}.geo.json", ASSETS / "geo/block" / f"{MODEL}.geo.json")
        for suffix in ("", "_glowmask"):
            shutil.copyfile(out / f"{MODEL}{suffix}.png", ASSETS / "textures/block" / f"{MODEL}{suffix}.png")
    commit = subprocess.run(["git", "-C", assets_repo, "rev-parse", "--short", "HEAD"], capture_output=True, text=True).stdout.strip()
    print(f"{MODEL} imported from Arffornia_Assets {commit or '(not a git checkout)'}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    main(sys.argv[1])
