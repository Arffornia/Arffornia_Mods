#!/usr/bin/env python3
"""GUI lint checker: reads the layouts and screenshots written by GuiLintRun (make gui-lint) and fails on the
P0 rules of the UX rulebook (ops ux-rulebook.md, section GUI).

usage: tools/gui-lint/gui_lint.py <shots-dir> [--report report.md] [--json violations.json] [--strict]

<shots-dir>/<lang>/<config>/<screen>.json holds every box drawn in the screenshot's frame, in GUI pixels:
text runs (with their em size and colour), fills, textures, items, kit boxes (panel, button, tab, ...) and the
clickable targets. Checks, with the rule they implement:

  P0  overflow      GUI-02  text past its box, its scissor or the screen
  P0  overlap       GUI-02  two clickable boxes overlap
  P0  fit           GUI-01  a panel or clickable box past the screen (the 960p-s4 run is the 320x240 canvas)
  P0  contrast      GUI-06  text under 4.5:1 against the pixels behind it (3:1 for large text), kit borders under 3:1
  P0  text-size     GUI-08  text under 18 px tall at GUI scale 2 (em under 9 GUI px)
  P0  pixel-scale   GUI-12  pixel art (textures, items, the bitmap font) drawn at a non-integer texel size
      target-size   GUI-14  a clickable box under 24x24 px at GUI scale 2 (12x12 GUI px)
      near-miss     GUI-05  left edges in one panel 1 to 3 GUI px apart (meant to line up, missed)

Exit status 1 when a P0 check fails (any check with --strict).
"""
import argparse
import json
import pathlib
import sys
from collections import defaultdict

from PIL import Image

P0 = ["overflow", "overlap", "fit", "contrast", "text-size", "pixel-scale"]
ADVISORY = ["target-size", "near-miss"]
CONTAINERS = {"panel", "card", "button", "tab", "badge", "keycap", "field", "widget", "well", "chip"}
KIT_BORDERED = {"button", "tab", "field", "chip"}
TOLERANCE = 1.0


def luminance(rgb):
    def channel(c):
        c = c / 255
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = rgb[:3]
    return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)


def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)


def argb(value):
    value &= 0xFFFFFFFF
    return (value >> 16) & 255, (value >> 8) & 255, value & 255, (value >> 24) & 255


def right(b):
    return b["x"] + b["w"]


def bottom(b):
    return b["y"] + b["h"]


def inside(point, b, pad=0.0):
    x, y = point
    return b["x"] - pad <= x <= right(b) + pad and b["y"] - pad <= y <= bottom(b) + pad


def intersection(a, b):
    w = min(right(a), right(b)) - max(a["x"], b["x"])
    h = min(bottom(a), bottom(b)) - max(a["y"], b["y"])
    return max(0.0, w) * max(0.0, h)


def visible(b):
    clip = b.get("clip")
    if not clip:
        return True
    cx, cy, cw, ch = clip
    return intersection(b, {"x": cx, "y": cy, "w": cw, "h": ch}) > 0


def same_target(a, b):
    """The kit's drawn button and the click box the screen registers for it: one target, maybe cut differently by a scissor."""
    smaller = min(a["w"] * a["h"], b["w"] * b["h"])
    return smaller > 0 and intersection(a, b) >= 0.8 * smaller and abs(a["x"] - b["x"]) < 0.5 and abs(a["w"] - b["w"]) < 0.5


def clipped(b):
    """The part of a box its scissor lets through: a scrolled card or a tiled fluid sprite ends at the scissor."""
    clip = b.get("clip")
    if not clip or b["kind"] == "text":
        return b
    cx, cy, cw, ch = clip
    x0, y0 = max(b["x"], cx), max(b["y"], cy)
    x1, y1 = min(right(b), cx + cw), min(bottom(b), cy + ch)
    return dict(b, x=x0, y=y0, w=max(0.0, x1 - x0), h=max(0.0, y1 - y0))


def is_container(b, screen_w, screen_h):
    kind = b["kind"]
    if kind in CONTAINERS:
        return True
    big = b["w"] >= 16 and b["h"] >= 8
    if kind == "fill":
        return big and ((b["bg"] >> 24) & 255) >= 0x80
    if kind == "texture":
        return big
    return False


def is_backdrop(b, screen_w, screen_h):
    return b["w"] * b["h"] >= 0.9 * screen_w * screen_h


def sample_background(image, box, scale, fg):
    """Median of the pixels around and under the text that are not the text colour."""
    x0 = max(0, int((box["x"] - 1) * scale))
    y0 = max(0, int((box["y"] - 1) * scale))
    x1 = min(image.width, int((right(box) + 1) * scale) + 1)
    y1 = min(image.height, int((bottom(box) + 1) * scale) + 1)
    if x1 <= x0 or y1 <= y0:
        return None
    crop = image.crop((x0, y0, x1, y1))
    step = max(1, (crop.width * crop.height) // 4000)
    pixels = list(crop.getdata())[::step]
    others = [p for p in pixels if sum((p[i] - fg[i]) ** 2 for i in range(3)) > 70 ** 2]
    if len(others) < len(pixels) * 0.2:
        others = pixels
    channels = list(zip(*[p[:3] for p in others]))
    return tuple(sorted(c)[len(c) // 2] for c in channels)


def check(layout, image):
    screen_w, screen_h, scale = layout["guiWidth"], layout["guiHeight"], layout["guiScale"]
    boxes = [clipped(b) for b in layout["boxes"] if visible(b)]
    containers = [b for b in boxes if is_container(b, screen_w, screen_h) and not is_backdrop(b, screen_w, screen_h)]
    found = []

    def report(name, box, detail):
        found.append({"check": name, "text": box.get("text", "")[:60], "kind": box["kind"],
                      "rect": [round(box["x"], 1), round(box["y"], 1), round(box["w"], 1), round(box["h"], 1)], "detail": detail})

    def container_of(box):
        anchor = (box["x"] + min(2.0, box["w"] / 2), box["y"] + box["h"] / 2)
        owners = [c for c in containers if c["order"] < box["order"] and inside(anchor, c) and c is not box]
        return min(owners, key=lambda c: c["w"] * c["h"]) if owners else None

    texts = [b for b in boxes if b["kind"] == "text"]
    for t in texts:
        if t["x"] < -TOLERANCE or t["y"] < -TOLERANCE or right(t) > screen_w + TOLERANCE or bottom(t) > screen_h + TOLERANCE:
            report("overflow", t, "past the screen")
            continue
        clip = t.get("clip")
        if clip and (t["x"] < clip[0] - TOLERANCE or right(t) > clip[0] + clip[2] + TOLERANCE):
            report("overflow", t, "cut by its scissor")
            continue
        if clip and (t["y"] < clip[1] or bottom(t) > clip[1] + clip[3]):
            continue
        owner = container_of(t)
        if owner is not None:
            over = max(owner["x"] - t["x"], right(t) - right(owner), owner["y"] - t["y"], bottom(t) - bottom(owner))
            if over > TOLERANCE:
                report("overflow", t, f"{over:.1f} px past its {owner['kind']} {owner.get('text', '')[:30]!r}".rstrip())

    interactive = []
    for b in boxes:
        if b["interactive"] and b["w"] * b["h"] > 0 and not any(same_target(b, o) for o in interactive):
            interactive.append(b)
    for i, a in enumerate(interactive):
        for b in interactive[i + 1:]:
            area = intersection(a, b)
            if area > 1:
                report("overlap", a, f"overlaps {b['kind']} {b.get('text', '')[:30]!r} by {area:.0f} px2")
        if a["w"] < 12 or a["h"] < 12:
            report("target-size", a, f"{a['w']:.0f}x{a['h']:.0f} GUI px, {a['w'] * 2:.0f}x{a['h'] * 2:.0f} px at scale 2")

    for b in boxes:
        sized = b["kind"] in ("panel", "card") or (b["kind"] == "texture" and b["w"] >= 64 and b["h"] >= 64) or b["interactive"]
        if sized and not is_backdrop(b, screen_w, screen_h):
            if b["x"] < -TOLERANCE or b["y"] < -TOLERANCE or right(b) > screen_w + TOLERANCE or bottom(b) > screen_h + TOLERANCE:
                report("fit", b, f"{b['kind']} past the {screen_w}x{screen_h} screen")

    for t in texts:
        if t["size"] < 9 - 1e-3:
            report("text-size", t, f"em {t['size']:.1f} GUI px = {t['size'] * 2:.0f} px at scale 2 (< 18)")
        fg = argb(t["fg"])
        bg = sample_background(image, t, scale, fg)
        if bg is None:
            continue
        alpha = fg[3] / 255
        effective = tuple(fg[i] * alpha + bg[i] * (1 - alpha) for i in range(3))
        ratio = contrast(effective, bg)
        physical = t["size"] * scale
        bold = any(f in t.get("font", "") for f in ("strong", "display"))
        large = physical >= 24 or (physical >= 18.5 and bold)
        need = 3.0 if large else 4.5
        if ratio < need:
            report("contrast", t, f"{ratio:.2f}:1 on #{bg[0]:02x}{bg[1]:02x}{bg[2]:02x} (needs {need}:1)")

    for b in boxes:
        if b["kind"] in KIT_BORDERED and b["interactive"] and b["bg"] and b["fg"]:
            ratio = contrast(argb(b["fg"]), argb(b["bg"]))
            if ratio < 3:
                report("contrast", b, f"boundary {ratio:.2f}:1 against its surface (needs 3:1)")

    for b in boxes:
        texel = b.get("texel", 0)
        if texel and abs(texel - round(texel)) > 0.02 and not is_backdrop(b, screen_w, screen_h):
            what = "bitmap text" if b["kind"] in ("text", "item_count") else b["kind"]
            report("pixel-scale", b, f"{what} at {texel:.2f} px per texel")

    by_panel = defaultdict(set)
    for b in boxes:
        lefty = (b["kind"] == "text" and b.get("align", "left") == "left") or b["kind"] in ("button", "widget", "card", "well", "field", "tab")
        if not lefty:
            continue
        owner = container_of(b)
        key = owner["order"] if owner is not None and owner["kind"] in ("panel", "texture", "fill") else -1
        by_panel[key].add(round(b["x"] * 4) / 4)
    for key, edges in by_panel.items():
        edges = sorted(edges)
        for i, a in enumerate(edges):
            for b in edges[i + 1:]:
                if 1 <= b - a <= 3:
                    found.append({"check": "near-miss", "text": "", "kind": "edge", "rect": [a, 0, 0, 0],
                                  "detail": f"left edges {a:g} and {b:g} in one panel"})
    return found


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("shots", type=pathlib.Path)
    parser.add_argument("--report", type=pathlib.Path)
    parser.add_argument("--json", type=pathlib.Path)
    parser.add_argument("--strict", action="store_true")
    args = parser.parse_args()

    layouts = sorted(args.shots.glob("*/*/*.json"))
    if not layouts:
        sys.exit(f"no layouts under {args.shots}")
    results = []
    for path in layouts:
        layout = json.loads(path.read_text())
        image = Image.open(path.with_suffix(".png")).convert("RGB")
        for v in check(layout, image):
            v.update(screen=layout["screen"], config=layout["config"], lang=layout["lang"])
            results.append(v)

    screens = sorted({json.loads(p.read_text())["screen"] for p in layouts})
    counts = defaultdict(lambda: defaultdict(int))
    for v in results:
        counts[v["screen"]][v["check"]] += 1
    checks = P0 + ADVISORY
    lines = ["# GUI lint report", "",
             f"{len(layouts)} screenshots ({', '.join(sorted({p.parent.name for p in layouts}))}; {', '.join(sorted({p.parent.parent.name for p in layouts}))}).",
             "Counts are violations summed over every scale, size and language. P0 checks fail the run.", "",
             "| Screen | " + " | ".join(f"{c} (P0)" if c in P0 else c for c in checks) + " | P0 total |",
             "|---|" + "---:|" * (len(checks) + 1)]
    for s in screens:
        row = [str(counts[s][c]) for c in checks]
        lines.append(f"| {s} | " + " | ".join(row) + f" | {sum(counts[s][c] for c in P0)} |")
    lines += ["", "## Details (first 12 distinct per screen and check)", ""]
    for s in screens:
        lines.append(f"### {s}")
        for c in checks:
            seen = []
            for v in results:
                if v["screen"] == s and v["check"] == c:
                    key = (v["text"], v["detail"])
                    if key not in [k for k, _ in seen]:
                        seen.append((key, v))
            for (text, detail), v in seen[:12]:
                label = f"{v['kind']} {text!r}" if text else v["kind"]
                lines.append(f"- {c}: {label} {detail} ({v['lang']} {v['config']}, at {v['rect'][0]},{v['rect'][1]})")
            if len(seen) > 12:
                lines.append(f"- {c}: ... {len(seen) - 12} more")
        lines.append("")
    text = "\n".join(lines) + "\n"
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(text)
    if args.json:
        args.json.write_text(json.dumps(results, indent=1))
    print("\n".join(lines[: 7 + len(screens)]))
    failing = [v for v in results if args.strict or v["check"] in P0]
    if failing:
        print(f"\nGUI lint: {len(failing)} {'violations' if args.strict else 'P0 violations'}", file=sys.stderr)
        sys.exit(1)
    print("\nGUI lint: P0 checks pass")


if __name__ == "__main__":
    main()
