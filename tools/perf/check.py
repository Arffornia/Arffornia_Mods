#!/usr/bin/env python3
"""Spec 032 performance gate: compares benchmark results with tools/perf/budgets.json.

  check.py results --server build/perf/server.json [--client build/perf/client.json] [--ci] --report build/perf/report.md
  check.py models <assets/<modid> dir> [<java src dir>]
  check.py fps <fps.txt> <out.json>

Exit 1 when a budget is exceeded. On CI (--ci) time budgets are multiplied by budgets.ci_time_factor, since shared
runners are slower and noisier than the reference workstation; byte and count budgets are never scaled.
"""
import argparse
import json
import re
import sys
from pathlib import Path

BUDGETS = Path(__file__).with_name("budgets.json")


def load(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


class Gate:
    """Budget rows. A waiver ("area:check" in budgets.waivers) replaces a budget a known problem exceeds by a ratchet:
    the measured value may not grow past the waiver's limit, and the row names the issue that will remove it."""

    def __init__(self, waivers=None):
        self.rows = []
        self.waivers = waivers or {}

    def check(self, area, name, value, limit, unit):
        waiver = self.waivers.get(f"{area}:{name}")
        if waiver:
            limit = waiver["limit"]
            unit = f"{unit} (waived, {waiver['issue']})".strip()
        ok = value is not None and value <= limit
        self.rows.append((area, name, value, limit, unit, ok))
        return ok

    def require(self, area, name, ok, detail):
        self.rows.append((area, name, detail, "", "", ok))

    @property
    def failed(self):
        return [r for r in self.rows if not r[5]]

    def markdown(self, title, notes):
        lines = [f"# {title}", ""]
        lines += [f"- {n}" for n in notes]
        lines += ["", f"**{'FAIL' if self.failed else 'PASS'}**: {len(self.rows) - len(self.failed)}/{len(self.rows)} checks within budget", "",
                  "| Area | Check | Value | Budget | |", "|---|---|---|---|---|"]
        for area, name, value, limit, unit, ok in self.rows:
            shown = f"{value:g} {unit}".strip() if isinstance(value, (int, float)) else str(value)
            budget = f"<= {limit:g} {unit}".strip() if isinstance(limit, (int, float)) else str(limit)
            lines.append(f"| {area} | {name} | {shown} | {budget} | {'ok' if ok else '**over**'} |")
        return "\n".join(lines) + "\n"


def check_server(gate, server, budgets, time_factor):
    b = budgets["server"]
    mspt = server["mspt"]
    gate.check("server", "MSPT median added by the factory", mspt["delta_median_ms"], b["delta_mspt_median_ms"] * time_factor, "ms")
    gate.check("server", "MSPT p95 with the factory", mspt["loaded"]["p95_ms"], b["loaded_mspt_p95_ms"] * time_factor, "ms")
    for master, need in b["working_fraction"].items():
        group = server["scenario"]["masters_by_type"].get(master)
        if group is None:
            gate.require("server", f"{master} built", False, "missing from the scenario")
            continue
        fraction = group["working_at_end"] / group["count"] if group["count"] else 0
        gate.require("server", f"{master} working", fraction >= need, f"{group['working_at_end']}/{group['count']} (need {need:.0%})")
    entities = server["block_entities"]
    for type_id, limits in b["block_entities"].items():
        group = entities.get(type_id)
        if group is None:
            gate.require("server", f"{type_id} ticked", limits.get("may_not_tick", False), "no tick recorded")
            continue
        gate.check("server", f"{type_id} mean per entity", group["mean_us_per_entity"], limits["mean_us_per_entity"] * time_factor, "us/tick")
    unbudgeted = sorted(t for t in entities if t.startswith("arffornia:") and t not in b["block_entities"])
    for type_id in unbudgeted:
        gate.require("server", f"{type_id} has a budget", False, "ticks but has no entry in budgets.json")
    n = budgets["network"]
    net = server["network"]
    gate.check("network", "clientbound bytes/s, whole factory", net["bytes_per_second"], n["bytes_per_second"], "B/s")
    for kind, limit in n["by_kind_bytes_per_second"].items():
        value = net["by_kind"].get(kind, {}).get("bytes_per_second", 0)
        gate.check("network", kind, value, limit, "B/s")
    for kind, group in net["by_kind"].items():
        if group.get("unmeasured_packets"):
            gate.require("network", f"{kind} encoded", False, f"{group['unmeasured_packets']} packets not encodable, so their bytes are missing")


def check_client(gate, client, budgets):
    c = budgets["client"]
    views = {v["name"]: v for v in client["views"]}
    for name, limits in c["views"].items():
        view = views.get(name)
        if view is None:
            gate.require("client", name, False, "view not timed")
            continue
        gate.check("client", f"{name} frame median", view["median_ms"], limits["median_ms"], "ms")
        gate.check("client", f"{name} frame p95", view["p95_ms"], limits["p95_ms"], "ms")
    sky = views.get(c["reference_view"])
    if sky:
        for name in c["views"]:
            if name != c["reference_view"] and name in views:
                delta = round(views[name]["median_ms"] - sky["median_ms"], 3)
                gate.check("client", f"{name} cost over {c['reference_view']}", delta, c["delta_median_ms"], "ms")


def cmd_results(args):
    budgets = load(args.budgets)
    gate = Gate(budgets.get("waivers"))
    notes = []
    time_factor = budgets["ci_time_factor"] if args.ci else 1.0
    if args.server:
        server = load(args.server)
        check_server(gate, server, budgets, time_factor)
        notes.append(f"server: commit {server['commit']}, {server['scenario']['masters']} masters, "
                     f"{server['env']['cpus']} CPUs, Java {server['env']['java']}, time budgets x{time_factor:g}")
        notes.append(f"server MSPT baseline median {server['mspt']['baseline']['median_ms']} ms, "
                     f"loaded median {server['mspt']['loaded']['median_ms']} ms, p95 {server['mspt']['loaded']['p95_ms']} ms")
    if args.client:
        client = load(args.client)
        server_commit = load(args.server).get("commit") if args.server else None
        if server_commit in (None, "unknown") or client.get("commit") != server_commit:
            notes.append(f"client: skipped, its run is from commit {client.get('commit')} (run make perf-client again)")
        else:
            check_client(gate, client, budgets)
            notes.append(f"client: commit {client.get('commit')}, {client.get('gpu', 'unknown GPU')}")
    if budgets.get("waivers"):
        notes.append("waivers: " + ", ".join(f"{key} ({w['issue']})" for key, w in budgets["waivers"].items()))
    report = gate.markdown("Performance budgets (spec 032)", notes)
    if args.report:
        Path(args.report).parent.mkdir(parents=True, exist_ok=True)
        Path(args.report).write_text(report, encoding="utf-8")
    print(report)
    return 1 if gate.failed else 0


def geo_counts(path):
    data = load(path)
    bones = cubes = 0
    for geometry in data.get("minecraft:geometry", []):
        for bone in geometry.get("bones", []):
            bones += 1
            cubes += len(bone.get("cubes", []))
    return bones, cubes


def classify(rel):
    """World model geo/block/<id>, distance LOD geo/block/lod/<id>, GUI cutaway geo/gui/<id>; None for a misplaced GUI model."""
    parts = rel.parts[rel.parts.index("geo") + 1:] if "geo" in rel.parts else rel.parts
    if parts[:1] == ("gui",):
        return "gui_cutaway"
    if "gui" in parts:
        return None
    if "lod" in parts:
        return "world_lod"
    return "world"


def cmd_models(args):
    budgets = load(args.budgets)["models"]
    root = Path(args.assets)
    gate = Gate()
    world = {}
    for path in sorted(root.rglob("*.geo.json")):
        rel = path.relative_to(root)
        kind = classify(rel)
        name = path.name.removesuffix(".geo.json")
        if kind is None:
            gate.require("models", f"{rel} placed", False, "a GUI cutaway lives in geo/gui/, where world renderers cannot load it")
            continue
        limits = dict(budgets[kind])
        limits.update(budgets.get("overrides", {}).get(f"{kind}:{name}", {}))
        bones, cubes = geo_counts(path)
        if kind == "world":
            world[name] = cubes
        gate.check("models", f"{rel} cubes", cubes, limits["cubes"], "")
        gate.check("models", f"{rel} bones", bones, limits["bones"], "")
    for path in sorted(root.rglob("*.geo.json")):
        rel = path.relative_to(root)
        if classify(rel) == "world_lod":
            name = path.name.removesuffix(".geo.json")
            _, cubes = geo_counts(path)
            if name not in world:
                gate.require("models", f"{rel} has a world model", False, f"no geo/block/{name}.geo.json to be the LOD of")
                continue
            gate.check("models", f"{rel} share of world model", round(cubes / world[name], 3), budgets["world_lod"]["max_share_of_world"], "")
    if args.java:
        # A GUI cutaway model is drawn only by its screen: no world renderer may name one.
        for java in sorted(Path(args.java).rglob("*.java")):
            text = java.read_text(encoding="utf-8")
            if "geo/gui/" in text and "/client/screen/" not in java.as_posix():
                gate.require("models", f"{java.name} uses a GUI cutaway model", False, "only screens may draw geo/gui models")
    print(gate.markdown("Model budgets (spec 032)", [f"{len(world)} world models under {root}"]))
    return 1 if gate.failed else 0


FPS_LINE = re.compile(r"^(\S+) frames=(\d+) mean_ms=([\d.]+) median_ms=([\d.]+) p95_ms=([\d.]+) fps=([\d.]+)$")


def cmd_fps(args):
    views = []
    for line in Path(args.fps).read_text(encoding="utf-8").splitlines():
        match = FPS_LINE.match(line.strip())
        if match:
            name, frames, mean, median, p95, fps = match.groups()
            views.append({"name": name, "frames": int(frames), "mean_ms": float(mean), "median_ms": float(median),
                          "p95_ms": float(p95), "fps": float(fps)})
    if not views:
        print(f"no frame timings in {args.fps}", file=sys.stderr)
        return 1
    out = {"schema": 1, "kind": "client", "gpu": args.gpu, "commit": args.commit, "views": views}
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    Path(args.out).write_text(json.dumps(out, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(out, indent=2))
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--budgets", default=str(BUDGETS))
    sub = parser.add_subparsers(dest="cmd", required=True)
    results = sub.add_parser("results")
    results.add_argument("--server")
    results.add_argument("--client")
    results.add_argument("--report")
    results.add_argument("--ci", action="store_true")
    models = sub.add_parser("models")
    models.add_argument("assets")
    models.add_argument("java", nargs="?")
    fps = sub.add_parser("fps")
    fps.add_argument("fps")
    fps.add_argument("out")
    fps.add_argument("--gpu", default="unknown")
    fps.add_argument("--commit", default="unknown")
    args = parser.parse_args(argv)
    return {"results": cmd_results, "models": cmd_models, "fps": cmd_fps}[args.cmd](args)


if __name__ == "__main__":
    sys.exit(main())
