#!/usr/bin/env bash
# Refreshes what SmallPackTest checks the game's texts, tutorials and first goals against: the items and tags of the small
# beta pack (Arffornia_Provisioning packs/demo.registry.json.gz) and its pinned goals (docs slice-2026-12.json).
# Usage: tools/progression/refresh-small-pack.sh <Arffornia_Provisioning clone> <docs clone>   (reads their origin/main)
set -euo pipefail

provisioning="$1"
docs="$2"
out="$(cd "$(dirname "$0")/../.." && pwd)/src/test/resources/progression"

git -C "$provisioning" show origin/main:packs/demo.registry.json.gz > "$out/small-pack.registry.json.gz"
git -C "$docs" show origin/main:docs/specs/017-progression-model/slice-2026-12.json | python3 -c '
import json, sys
goals = [{k: m[k] for k in ("key", "stage", "requires", "deliver", "unlocks")} for m in json.load(sys.stdin)["milestones"]]
print(json.dumps({"goals": goals}, indent=1))' > "$out/small-pack-goals.json"
