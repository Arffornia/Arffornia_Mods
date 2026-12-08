#!/usr/bin/env bash
# Refreshes src/test/resources/progression/model-snapshot.json from the website's published progression model, the
# document the game reads (GET /api/progression/model). TutorialLintTest checks the shipped tutorials against it.
# Usage: tools/progression/refresh-model-snapshot.sh [base-url]   (default https://arffornia.com)
set -euo pipefail

base="${1:-https://arffornia.com}"
root="$(cd "$(dirname "$0")/../.." && pwd)"
out="$root/src/test/resources/progression/model-snapshot.json"
tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT

curl -fsS -H 'Accept: application/json' "$base/api/progression/model" -o "$tmp"
python3 - "$tmp" "$out" "$base" <<'PY'
import json, sys
src, out, base = sys.argv[1:4]
model = json.load(open(src, encoding="utf-8"))
keep = ("key", "graph", "stage", "requires", "title", "validation")
snapshot = {
    "source": base + "/api/progression/model",
    "schema_version": model["schema_version"],
    "version": model["version"],
    "milestones": sorted(({k: m[k] for k in keep if k in m} for m in model["milestones"]), key=lambda m: m["key"]),
}
with open(out, "w", encoding="utf-8") as f:
    json.dump(snapshot, f, ensure_ascii=False, indent=1)
    f.write("\n")
print(f"{out}: {len(snapshot['milestones'])} milestones, model version {snapshot['version']}")
PY
