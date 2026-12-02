#!/usr/bin/env python3
"""Writes the pack's default key bindings, read from the options.txt of a fresh pack instance, to the snapshot the
key test reads (src/test/resources/keys/pack-keys.txt), and prints the bindings our keys share with other mods.

Usage: tools/keys/pack_keys.py <instance>/options.txt
Run it on an instance whose keys were never changed by hand, after the mod list changes.
"""
import pathlib
import sys

SNAPSHOT = pathlib.Path(__file__).resolve().parents[2] / "src/test/resources/keys/pack-keys.txt"


def bindings(options):
    for line in options.read_text(encoding="utf-8").splitlines():
        if not line.startswith("key_"):
            continue
        name, _, value = line[4:].partition(":")
        key, _, modifier = value.partition(":")
        if key != "key.keyboard.unknown":
            yield name, key, modifier or "NONE"


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    rows = sorted(bindings(pathlib.Path(sys.argv[1])))
    SNAPSHOT.parent.mkdir(parents=True, exist_ok=True)
    SNAPSHOT.write_text("".join(f"{name} {key} {modifier}\n" for name, key, modifier in rows), encoding="utf-8")
    ours = {(k, m) for n, k, m in rows if n.startswith("key.arffornia.")}
    for name, key, modifier in rows:
        if (key, modifier) in ours and not name.startswith("key.arffornia."):
            print(f"shared with Arffornia: {name} {key} {modifier}")
    print(f"{len(rows)} bindings written to {SNAPSHOT}")


if __name__ == "__main__":
    main()
