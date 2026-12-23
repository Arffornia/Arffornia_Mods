#!/usr/bin/env bash
# Refreshes src/test/playthrough/web, the snapshot of the website's progression viewer that `make playthrough` serves on
# loopback (client/playthrough/PageServer): the embed page in EN and FR, its CSS and JS, the published model and the
# icons of the stage 1 milestones (the stage a playthrough shows). Playthroughs then run at night and in CI without staging.
# Usage: tools/playthrough/refresh-web.sh [base-url]   (default https://arffornia.com, which never sleeps)
set -euo pipefail

base="${1:-https://arffornia.com}"
case "$base" in
  https://*) ;;
  *) echo "refresh-web: the base must be an https:// URL, got $base" >&2; exit 2 ;;
esac
root="$(cd "$(dirname "$0")/../.." && pwd)"
out="$root/src/test/playthrough/web"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

fetch() { curl -fsS --retry 3 --retry-all-errors --retry-delay 5 -o "$2" "$base$1"; }

mkdir -p "$tmp/embed" "$tmp/api/progression" "$tmp/icons"
for locale in en fr; do
  fetch "/embed/progression?locale=$locale" "$tmp/embed/progression.$locale.raw.html"
  fetch "/api/progression/item-names?locale=$locale" "$tmp/api/progression/item-names.$locale.json"
done
fetch /api/progression/model "$tmp/api/progression/model.raw.json"
fetch /icons/manifest.json "$tmp/icons/manifest.raw.json"

python3 - "$tmp" "$base" "$root/src/test/resources/progression/model-snapshot.json" <<'PY'
import glob, json, os, re, subprocess, sys, urllib.parse

tmp, base, snapshot_path = sys.argv[1:4]
escaped = base.replace("/", "\\/")

root = os.path.realpath(tmp)

def fetch(path):
    # Paths come from the downloaded page and model: a hostile or broken site must not write outside the snapshot.
    rel = urllib.parse.unquote(path.split("?")[0]).lstrip("/")
    if not re.fullmatch(r"[\w./-]+", rel) or any(part in ("", ".", "..") for part in rel.split("/")):
        sys.exit(f"refresh-web: refusing the path {path!r}")
    dest = os.path.realpath(os.path.join(root, rel))
    if os.path.commonpath([root, dest]) != root:
        sys.exit(f"refresh-web: refusing the path {path!r}")
    if os.path.exists(dest):
        return dest
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    subprocess.run(["curl", "-fsS", "--retry", "3", "--retry-all-errors", "--retry-delay", "5", "-o", dest, base + path], check=True)
    return dest

assets = set()
for locale in ("en", "fr"):
    raw = os.path.join(tmp, f"embed/progression.{locale}.raw.html")
    html = open(raw, encoding="utf-8").read()
    os.remove(raw)
    assets.update(re.findall(re.escape(base) + r'(/(?:css|build)/[^"\']+)', html))
    html = html.replace(escaped, "").replace(base, "")
    open(os.path.join(tmp, f"embed/progression.{locale}.html"), "w", encoding="utf-8").write(html)

pending = sorted(assets)
while pending:
    path = pending.pop()
    dest = fetch(path)
    if path.endswith(".js"):
        # Vite chunks (name-hash): static imports ("./x.js"), dynamic ones (`./x.js`) and the preload list ("assets/x.js").
        for rel in re.findall(r'["\'`](?:\./|assets/)([\w.-]+-[A-Za-z0-9_-]{8}\.(?:js|css))["\'`]', open(dest, encoding="utf-8").read()):
            ref = os.path.dirname(path) + "/" + rel
            if ref not in assets:
                assets.add(ref)
                pending.append(ref)

model = json.load(open(os.path.join(tmp, "api/progression/model.raw.json"), encoding="utf-8"))
os.remove(os.path.join(tmp, "api/progression/model.raw.json"))
json.dump(model, open(os.path.join(tmp, "api/progression/model.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))

# The dev backend of a playthrough reads model-snapshot.json: a page showing other milestones fails like a tutorial bug.
snapshot = json.load(open(snapshot_path, encoding="utf-8"))
site = {m["key"]: m for m in model["milestones"]}
kept = {m["key"]: m for m in snapshot["milestones"]}
if model["version"] != snapshot["version"] or site.keys() != kept.keys() or any(
        {field: site[key].get(field) for field in milestone} != milestone for key, milestone in kept.items()):
    sys.exit(f"refresh-web: the site's model (version {model['version']}) differs from {snapshot_path} "
             f"(version {snapshot['version']}); run tools/progression/refresh-model-snapshot.sh {base} first")

wanted = set()
for milestone in model["milestones"]:
    if milestone.get("stage", 99) > 1:
        continue
    for item in (milestone.get("validation") or {}).get("items", []):
        wanted.add(item["item"])
    for unlock in milestone.get("unlocks") or []:
        wanted.add(unlock["item"])
# What the tour's own goals name (data/*/arffornia_tutorial_milestone): the page shows them in a plot.
for sandbox in glob.glob(os.path.join(os.path.dirname(snapshot_path), "../../../main/resources/data/*/arffornia_tutorial_milestone/**/*.json"), recursive=True):
    wanted.update(re.findall(r'"([a-z0-9_.-]+:[a-z0-9_./-]+)"', open(sandbox, encoding="utf-8").read()))
manifest = json.load(open(os.path.join(tmp, "icons/manifest.raw.json"), encoding="utf-8"))
os.remove(os.path.join(tmp, "icons/manifest.raw.json"))
items = {item: h for item, h in manifest["items"].items() if item in wanted}
for item in sorted(items):
    ns, path = item.split(":", 1)
    fetch(f"/icons/128/{urllib.parse.quote(ns)}/{'/'.join(urllib.parse.quote(p) for p in path.split('/'))}.png")
json.dump({"format": manifest["format"], "items": items}, open(os.path.join(tmp, "icons/manifest.json"), "w", encoding="utf-8"), indent=1, sort_keys=True)
print(f"{len(assets)} assets, model version {model['version']} ({len(model['milestones'])} milestones), {len(items)} icons")
PY

printf '%s\n' "$base/embed/progression" > "$tmp/SOURCE"
rm -rf "$out"
mv "$tmp" "$out"
trap - EXIT
echo "$out refreshed from $base"
