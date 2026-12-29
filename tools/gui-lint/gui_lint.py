#!/usr/bin/env python3
"""GUI lint checker: reads the layouts and screenshots written by GuiLintRun (make gui-lint) and fails on the
P0 rules of the UX rulebook (ops ux-rulebook.md, section GUI).

usage: tools/gui-lint/gui_lint.py <shots-dir> [--report report.md] [--json violations.json] [--strict]

<shots-dir>/<lang>/<config>/<screen>.json holds every box drawn in the screenshot's frame, in GUI pixels:
text runs (with their em size and colour), fills, textures, items, kit boxes (panel, button, tab, ...) and the
clickable targets. Checks, with the rule they implement:

  P0  overflow      GUI-02  text past its box, its scissor or the screen
  P0  overlap       GUI-02  two clickable boxes overlap; a button may lie whole on a 3D view ("surface") that is asked after it
  P0  fit           GUI-01  a panel or clickable box past the screen (the 960p-s4 run is the 320x240 canvas)
  P0  contrast      GUI-06  text under 4.5:1 against the pixels behind it (3:1 for large text), kit borders under 3:1
  P0  text-size     GUI-08  text under 18 physical px (9 at GUI scale 1, the player's choice of small text)
  P0  thin-text     GUI-08  text under 12 GUI px in a medium weight, or a counter ("1 / 5") not in the square bold face:
                            ArfKit.family picks both, so this is text drawn around the kit
  P0  pixel-scale   GUI-12  pixel art (textures, items, the bitmap font) drawn at a non-integer texel size
  P0  truncated     GUI-02  a label cut with an ellipsis, or wrapped text past its line limit (the kit records both)
  P0  text-overlap  GUI-02  text over other text, a progress bar or a clickable box it is not part of; or under a later texture
  P0  hud-zone      GUI-28  a HUD panel or its text in the middle 30 % x 30 % (the crosshair), over vanilla's bottom HUD
                            (hotbar, XP, hearts, food, armor, air), or wider than 30 % (persistent HUD only, not toasts)
  P0  scroll-clip   GUI-01  a scrolled list cut by its viewport while a smaller whole scale (2 physical px per GUI px or
                            more) would show the panel with the whole list
  P0  missing       REC-01  a box the layout requires is not drawn (the tracker's menu key hint)
  P0  text-centre   GUI-02  a one-line label in a small box (button, tab, chip, badge, key cap, row, bar, toast) whose
                            ink is not vertically centred: the centre of its cap-height band, found in the screenshot,
                            more than 1 layout px (2 physical px at GUI scale 2) from the box's centre; a lone "_"
                            (the EditBox cursor, frozen visible during the lint) sits on the baseline and is skipped
  P0  glyph-raster  GUI-12  a TTF glyph not drawn texel for pixel: its quad is not as many physical px as its atlas cell
                            has texels, or does not start on a pixel edge. Glyph textures are sampled without
                            filtering, so a cell drawn smaller drops texel columns or rows (a stem, an ascender)
                            and a larger one doubles some
  P0  glyph-ink     GUI-12  on the glyph probe pages (one font family, flat background, the kit's text sizes): a copy
                            of a letter with fewer ink columns or rows than another copy of the same letter in the
                            same font and size, measured in the screenshot ("only" read as "orly")
  P0  toast-cover   GUI-02  a toast (ours: tips, notices, achievements) or the tutorial tracker over a widget, button or slot of the open screen:
                            the container and kit screens are shot under a tip and an achievement toast; each must be
                            drawn clear or recorded as waiting, and both drawn where there is room (1080p, scale 1-2)
  P0  one-sided-border    a coloured line on one side only of a panel or card: a border goes all round
  P0  slot-border   GUI-05  two slots side by side whose borders add up: they share one line, like the vanilla inventory's, or
                            stand apart. Counts the kit's slots and any slot-sized fill drawn by hand
      target-size   GUI-14  a clickable box under 24x24 px at GUI scale 2 (12x12 GUI px)
      near-miss     GUI-05  left edges in one panel 1 to 3 GUI px apart (meant to line up, missed)

Exit status 1 when a P0 check fails (any check with --strict).
"""
import argparse
import math
import json
import pathlib
import re
import sys
from collections import defaultdict

from PIL import Image

P0 = ["overflow", "overlap", "fit", "contrast", "text-size", "thin-text", "pixel-scale", "truncated", "text-overlap", "hud-zone", "missing", "scroll-clip", "text-centre", "glyph-raster",
      "glyph-ink", "toast-cover", "slot-border", "one-sided-border"]
HUD_KINDS = {"panel", "card", "chip", "keycap", "badge"}
VANILLA_HUD_HALF = 121
VANILLA_HUD_H = 59
ADVISORY = ["target-size", "near-miss"]
CONTAINERS = {"panel", "tracker", "card", "button", "tab", "badge", "keycap", "field", "widget", "well", "chip", "slot"}
KIT_BORDERED = {"button", "tab", "field", "chip"}
THIN_FAMILIES = {"ui", "body", "text"}
SMALL_TEXT = 12
COUNTER = re.compile(r"[\d\s]*\d[\d\s]*/[\d\s]*\d[\d\s]*")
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


def contains(outer, inner):
    return (outer["x"] - 1 <= inner["x"] and outer["y"] - 1 <= inner["y"]
            and right(inner) <= right(outer) + 1 and bottom(inner) <= bottom(outer) + 1)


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


def click_boxes(boxes):
    """One box per click target, in the order the screen asks them for a click. The kit's face may be shorter than the click box
    around it (a button's lip), so the larger counts, except in a scrolled list, where the face is what its scissor leaves."""
    targets = []
    for b in boxes:
        if not b["interactive"] or b["w"] * b["h"] <= 0:
            continue
        same = next((i for i, o in enumerate(targets) if "surface" not in (b["kind"], o["kind"]) and same_target(b, o)), None)
        if same is None:
            targets.append(b)
            continue
        drawn = targets[same]
        is_larger = not b.get("clip") and not drawn.get("clip") and b["w"] * b["h"] > drawn["w"] * drawn["h"]
        targets[same] = dict(b if is_larger else drawn, order=b["order"])
    return targets


def is_on_surface(surface, b):
    """A button that lies whole on a 3D view and is asked before it: covering the view is its purpose."""
    return surface["kind"] == "surface" and b["kind"] != "surface" and contains(surface, b) and b["order"] < surface["order"]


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
    pixels = list(crop.get_flattened_data() if hasattr(crop, 'get_flattened_data') else crop.getdata())[::step]
    others = [p for p in pixels if sum((p[i] - fg[i]) ** 2 for i in range(3)) > 70 ** 2]
    if len(others) < len(pixels) * 0.2:
        others = pixels
    channels = list(zip(*[p[:3] for p in others]))
    return tuple(sorted(c)[len(c) // 2] for c in channels)


CENTRED_KINDS = CONTAINERS | {"fill", "texture"}
CENTRED_MAX_CAPS = 3.2


def ink_rows(image, x0, x1, y0, y1, fg, bg):
    """Per physical row of the rectangle, how many pixels are closer to the text colour than to the background."""
    d = [fg[i] - bg[i] for i in range(3)]
    norm = sum(v * v for v in d)
    if norm < 40 ** 2:
        return None
    crop = image.crop((x0, y0, x1, y1))
    width = crop.width
    data = list(crop.get_flattened_data() if hasattr(crop, 'get_flattened_data') else crop.getdata())
    rows = []
    for r in range(crop.height):
        count = 0
        for p in data[r * width:(r + 1) * width]:
            if sum((p[i] - bg[i]) * d[i] for i in range(3)) >= 0.5 * norm:
                count += 1
        rows.append(count)
    return rows


def cap_band_centre(rows, cap_px, letters, expected_baseline):
    """Centre (in rows) of the cap-height band that ends on the baseline. The baseline is a sharp fall of ink going down
    (letter bodies end there; descenders are few, accents sit above); crossbars make other sharp falls, so among the
    falls at least half the sharpest, the one nearest where the font metrics put the baseline. Text without letters or
    digits (a minus, a cross) has no baseline to speak of: the centre of its ink then."""
    inked = [i for i, c in enumerate(rows) if c > 0]
    if not inked:
        return None
    if not letters:
        return (inked[0] + inked[-1] + 1) / 2
    padded = rows + [0]
    falls = [padded[r] - padded[r + 1] for r in range(len(rows))]
    sharp = [r for r in range(len(rows)) if falls[r] >= 0.5 * max(falls)]
    fall = min(sharp, key=lambda r: (abs(r + 1 - expected_baseline), -r))
    return fall + 1 - cap_px / 2


def text_centre(layout, image, boxes, texts, report):
    gui = layout["guiScale"]
    screen_w, screen_h = layout["guiWidth"], layout["guiHeight"]
    candidates = [b for b in boxes if b["kind"] in CENTRED_KINDS and b["w"] * b["h"] > 0 and not is_backdrop(b, screen_w, screen_h)]
    measured = fallback = 0
    for t in texts:
        cap = t.get("cap", 0)
        if cap <= 0 or not t.get("text", "").strip():
            continue
        # An EditBox draws its end-of-text cursor as a lone "_", on the baseline by design.
        if t["text"].strip() == "_":
            continue
        band_top, band_bottom = t["baseline"] - cap, t["baseline"]
        holders = [b for b in candidates if (b["order"] < t["order"] or b["kind"] in CONTAINERS)
                   and b["x"] - 1 <= t["x"] and right(t) <= right(b) + 1
                   and b["y"] - 1 <= band_top and band_bottom <= bottom(b) + 1
                   and b["h"] <= CENTRED_MAX_CAPS * cap]
        if not holders:
            continue
        box = min(holders, key=lambda b: b["w"] * b["h"])
        lines = [o for o in texts if o is not t and o.get("cap", 0) > 0 and o.get("text", "").strip()
                 and abs(o["baseline"] - t["baseline"]) > cap / 2 and intersection(o, box) > 0
                 and box["y"] <= o["baseline"] - o["cap"] / 2 <= bottom(box)]
        if lines:
            continue
        x0, x1 = max(t["x"], box["x"]), min(right(t), right(box))
        px0, px1 = int(math.floor(x0 * gui)), int(math.ceil(x1 * gui))
        py0, py1 = int(math.floor((box["y"] + 1) * gui)), int(math.ceil((bottom(box) - 1) * gui))
        px0, py0 = max(0, px0), max(0, py0)
        px1, py1 = min(image.width, px1), min(image.height, py1)
        centre = None
        if px1 > px0 and py1 > py0:
            fg = argb(t["fg"])
            bg = sample_background(image, box, gui, fg)
            rows = ink_rows(image, px0, px1, py0, py1, fg, bg) if bg else None
            # a 4 and a 7 lose more ink under their bar than at their foot: "7/7" measures as if its baseline were up there, so the font's own is used
            letters = [c for c in t["text"] if c.isalnum()]
            rows = None if letters and all(c in "47" for c in letters) else rows
            row = cap_band_centre(rows, cap * gui, any(c.isalnum() for c in t["text"]), t["baseline"] * gui - py0) if rows else None
            if row is not None:
                centre = (py0 + row) / gui
                measured += 1
        if centre is None:
            centre = t["baseline"] - cap / 2
            fallback += 1
        offset = centre - (box["y"] + box["h"] / 2)
        unit = t.get("pixelScale", gui) / gui
        if abs(offset) > unit + 1e-3:
            where = "high" if offset < 0 else "low"
            report("text-centre", t, f"ink {abs(offset) / unit:.1f} px too {where} in its {box['kind']} "
                                     f"{box['w'] / unit:.0f}x{box['h'] / unit:.0f} {box.get('text', '')[:24]!r}".rstrip())
    return measured, fallback


GLYPH_TOLERANCE = 0.01


def off_grid(v):
    return abs(v - round(v)) > GLYPH_TOLERANCE


def glyph_raster(layout, report):
    gui = layout["guiScale"]
    bad = defaultdict(list)
    for g in layout.get("glyphs", []):
        w, h = g["x1"] - g["x0"], g["y1"] - g["y0"]
        sx, sy = w / g["texelsWide"], h / g["texelsHigh"]
        if abs(sx - 1) > GLYPH_TOLERANCE or abs(sy - 1) > GLYPH_TOLERANCE or off_grid(g["x0"]) or off_grid(g["y0"]):
            bad[g["font"]].append((g, sx, sy))
    for font, glyphs in bad.items():
        worst = min(glyphs, key=lambda e: min(e[1], e[2]))
        g, sx, sy = worst
        text = "".join(e[0]["text"] for e in glyphs)
        effect = "texels dropped" if min(sx, sy) < 1 - GLYPH_TOLERANCE else "texels doubled" if max(sx, sy) > 1 + GLYPH_TOLERANCE \
            else "quads off the pixel grid"
        report("glyph-raster", {"text": text, "kind": "glyph", "x": g["x0"] / gui, "y": g["y0"] / gui, "w": (g["x1"] - g["x0"]) / gui,
                                "h": (g["y1"] - g["y0"]) / gui},
               f"{font}: {len(glyphs)} glyphs not 1:1, worst {g['text']!r} at {sx:.3f} x {sy:.3f} px per texel ({effect})")


def ink_extent(image, g, fg, bg):
    """Ink columns and rows of one glyph quad in the screenshot: pixels at least half way from the background to the text colour."""
    x0, y0 = max(0, math.floor(g["x0"] + 1e-3)), max(0, math.floor(g["y0"] + 1e-3))
    x1, y1 = min(image.width, math.ceil(g["x1"] - 1e-3)), min(image.height, math.ceil(g["y1"] - 1e-3))
    if x1 <= x0 or y1 <= y0:
        return None
    d = [fg[i] - bg[i] for i in range(3)]
    norm = sum(v * v for v in d)
    px = image.load()
    cols, rows = set(), set()
    for y in range(y0, y1):
        for x in range(x0, x1):
            p = px[x, y]
            if sum((p[i] - bg[i]) * d[i] for i in range(3)) >= 0.5 * norm:
                cols.add(x)
                rows.add(y)
    return len(cols), len(rows)


def glyph_ink(layout, image, report):
    if not layout["screen"].startswith("glyph_probe_"):
        return
    gui = layout["guiScale"]
    glyphs = [g for g in layout.get("glyphs", []) if g["text"].isalpha()]
    counts = defaultdict(int)
    for p in (image.get_flattened_data() if hasattr(image, "get_flattened_data") else image.getdata()):
        counts[p] += 1
    bg = max(counts, key=counts.get)

    def overlaps(a, b):
        return a is not b and a["x0"] < b["x1"] and b["x0"] < a["x1"] and a["y0"] < b["y1"] and b["y0"] < a["y1"]

    groups = defaultdict(list)
    for g in glyphs:
        if any(overlaps(g, o) for o in glyphs):
            continue
        fg = ((g["rgb"] >> 16) & 255, (g["rgb"] >> 8) & 255, g["rgb"] & 255)
        extent = ink_extent(image, g, fg, bg)
        if extent:
            groups[(g["font"], g["text"])].append((g, extent))
    lost = defaultdict(list)
    for (font, letter), copies in groups.items():
        if len(copies) < 2:
            continue
        most_cols = max(e[0] for _, e in copies)
        most_rows = max(e[1] for _, e in copies)
        for g, (cols, rows) in copies:
            if cols < most_cols or rows < most_rows:
                lost[font].append((letter, most_cols - cols, most_rows - rows, g))
    for font, items in lost.items():
        letters = "".join(sorted({i[0] for i in items}))
        worst = max(items, key=lambda i: i[1] + i[2])
        g = worst[3]
        report("glyph-ink", {"text": letters, "kind": "glyph", "x": g["x0"] / gui, "y": g["y0"] / gui, "w": (g["x1"] - g["x0"]) / gui,
                             "h": (g["y1"] - g["y0"]) / gui},
               f"{font}: {len(items)} letter copies lost ink against another copy, worst {worst[0]!r} "
               f"{worst[1]} column(s) and {worst[2]} row(s)")


SLOT_SIDE = (17, 20)


def slot_borders(layout, boxes, report):
    """Neighbouring slot frames either overlap by the one line they share or leave a gap: touching frames draw it twice."""
    gui = layout["guiScale"]

    def is_slot(b):
        unit = b.get("pixelScale", gui) / gui
        w, h = b["w"] / unit, b["h"] / unit
        return b["kind"] == "slot" or b["kind"] in ("fill", "well") and abs(w - h) < 0.01 and SLOT_SIDE[0] < w <= SLOT_SIDE[1]

    slots = [b for b in boxes if is_slot(b)]
    for side, far, across, along in (("x", right, "y", "w"), ("y", bottom, "x", "h")):
        rows = defaultdict(list)
        for b in slots:
            rows[(round(b[across], 2), round(b[along], 2))].append(b)
        for row in rows.values():
            places = sorted({round(b[side], 3): b for b in row}.items())
            for (_, a), (_, b) in zip(places, places[1:]):
                unit = a.get("pixelScale", gui) / gui
                gap = (b[side] - far(a)) / unit
                if abs(gap + 1) > 0.02 and gap < 0.98:
                    report("slot-border", b, f"{gap:.2f} px from the slot before it: two borders side by side (share one line, -1, or leave 1 or more)")


def one_sided_borders(boxes, report):
    """A coloured rule down one side of a panel or a card: a border goes all round, thin, or is not there."""
    def hue(b):
        r, g, blue, a = argb(b["bg"])
        return (r, g, blue) if a >= 0x80 and max(r, g, blue) - min(r, g, blue) >= 90 else None

    def is_flat(b):
        return b["kind"] == "fill" and b["h"] <= 4 and b["w"] >= 30 and hue(b)

    lids = [b for b in boxes if is_flat(b)]
    rules = [b for b in boxes if b["kind"] == "fill" and b["w"] <= 4 and b["h"] >= 8 and hue(b)]
    for frame in boxes:
        if frame["kind"] not in ("panel", "card", "tracker") or frame["w"] < 30:
            continue
        for lid in [] if frame.get("clip") else lids:
            is_top = abs(lid["y"] - frame["y"]) <= 1 and lid["x"] >= frame["x"] - 1 and right(lid) <= right(frame) + 1 and lid["w"] >= 0.6 * frame["w"]
            if is_top and not any(o["bg"] == lid["bg"] and abs(bottom(o) - bottom(frame)) <= 1 and abs(o["w"] - lid["w"]) <= 6 and abs(o["x"] - lid["x"]) <= 6 for o in lids):
                report("one-sided-border", lid, f"a coloured line on the top side only of a {frame['kind']}")
        for rule in rules:
            if not frame["y"] - 1 <= rule["y"] or bottom(rule) > bottom(frame) + 1 or rule["h"] < 0.6 * frame["h"]:
                continue
            is_left, is_right = abs(rule["x"] - frame["x"]) <= 1, abs(right(rule) - right(frame)) <= 1
            if not is_left and not is_right:
                continue
            far = [o for o in rules if o["bg"] == rule["bg"] and abs(o["h"] - rule["h"]) <= 6 and abs(o["y"] - rule["y"]) <= 6
                   and (abs(right(o) - right(frame)) <= 1 if is_left else abs(o["x"] - frame["x"]) <= 1)]
            if not far:
                report("one-sided-border", rule, f"a coloured line on the {'left' if is_left else 'right'} side only of a {frame['kind']}")


def thin_text(t):
    """What is thin about a text run in one of our fonts ("arffornia:ui/p18"), or None."""
    namespace, _, path = t.get("font", "").partition(":")
    if namespace != "arffornia":
        return None
    family = path.split("/")[0]
    if COUNTER.fullmatch(t.get("text", "")) and family != "display":
        return f"counter in {family}, not display"
    if family in THIN_FAMILIES and t["size"] < SMALL_TEXT - 0.5:
        return f"{family} at {t['size']:.1f} GUI px"
    return None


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

    interactive = click_boxes(boxes)
    for i, a in enumerate(interactive):
        for b in interactive[i + 1:]:
            area = intersection(a, b)
            if area > 1 and not is_on_surface(a, b) and not is_on_surface(b, a):
                report("overlap", a, f"overlaps {b['kind']} {b.get('text', '')[:30]!r} by {area:.0f} px2")
        if a["w"] < 12 or a["h"] < 12:
            report("target-size", a, f"{a['w']:.0f}x{a['h']:.0f} GUI px, {a['w'] * 2:.0f}x{a['h'] * 2:.0f} px at scale 2")

    for b in boxes:
        sized = b["kind"] in ("panel", "card") or (b["kind"] == "texture" and b["w"] >= 64 and b["h"] >= 64) or b["interactive"]
        if sized and not is_backdrop(b, screen_w, screen_h):
            if b["x"] < -TOLERANCE or b["y"] < -TOLERANCE or right(b) > screen_w + TOLERANCE or bottom(b) > screen_h + TOLERANCE:
                report("fit", b, f"{b['kind']} past the {screen_w}x{screen_h} screen")

    for t in texts:
        need_px = 9 * min(scale, 2)
        if t["size"] * scale < need_px - 1e-3:
            report("text-size", t, f"em {t['size'] * scale:.1f} physical px at GUI scale {scale:g} (< {need_px:g})")
        thin = thin_text(t)
        if thin:
            report("thin-text", t, thin)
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

    for b in boxes:
        if b["kind"] == "truncated":
            report("truncated", b, f"{b.get('align', 'label')} cut short")

    def scrolled_off(t):
        clip = t.get("clip")
        return bool(clip) and (t["y"] < clip[1] - TOLERANCE or bottom(t) > clip[1] + clip[3] + TOLERANCE)

    glyph_raster(layout, report)
    glyph_ink(layout, image, report)

    shown = [t for t in texts if t["w"] > 0.5 and t.get("text", "").strip() and not scrolled_off(t)]
    for i, a in enumerate(shown):
        for b in shown[i + 1:]:
            if intersection(a, b) > 1:
                report("text-overlap", a, f"overlaps text {b.get('text', '')[:30]!r}")
        for b in boxes:
            if b["kind"] == "progress" and intersection(a, b) > 1:
                report("text-overlap", a, "overlaps a progress bar")
            elif b["interactive"] and intersection(a, b) > 1 and intersection(a, b) < a["w"] * a["h"] - 2 * a["h"]:
                report("text-overlap", a, f"runs into {b['kind']} {b.get('text', '')[:30]!r}")
            elif b["kind"] in ("texture", "item") and b["order"] > a["order"] and intersection(a, b) > 4 and not is_backdrop(b, screen_w, screen_h):
                report("text-overlap", a, f"covered by a later {b['kind']} {b.get('text', '')[:40]!r}")

    if layout.get("screen") in ("hud", "hud_recipe", "goal_line_choose", "goal_line_lesson", "goal_line_module", "goal_line_tour", "goal_line_deliver", "goal_line_followed", "hud_folded", "toast", "toast_basics", "recap", "recap_long", "recap_post", "recap_deliver", "pin_blocks"):
        zone = {"x": 0.35 * screen_w, "y": 0.35 * screen_h, "w": 0.3 * screen_w, "h": 0.3 * screen_h}
        vanilla = {"x": screen_w / 2 - VANILLA_HUD_HALF, "y": screen_h - VANILLA_HUD_H, "w": 2 * VANILLA_HUD_HALF, "h": VANILLA_HUD_H}
        for b in boxes:
            ours = b["kind"] in HUD_KINDS or (b["kind"] == "text" and "arffornia" in b.get("font", ""))
            if not ours:
                continue
            if intersection(b, zone) > 0:
                report("hud-zone", b, "in the crosshair zone (middle 30 % x 30 %)")
            if intersection(b, vanilla) > 0:
                report("hud-zone", b, "over vanilla's hotbar, XP bar, hearts, food, armor or air")
            if layout.get("screen").startswith(("hud", "goal_line", "pin_")) and b["kind"] == "panel" and b["w"] > 0.3 * screen_w + TOLERANCE:
                report("hud-zone", b, f"panel {b['w']:.0f} of {screen_w} GUI px wide (> 30 %)")

    gui_scale = layout["guiScale"]
    for v in boxes:
        if v["kind"] != "viewport":
            continue
        content, pixel_scale = (float(t) for t in v["text"].split())
        if content <= v["h"] + 1:
            continue
        panels = [b for b in boxes if b["kind"] == "panel" and contains(b, v)]
        panel = max(panels, key=lambda b: b["w"] * b["h"]) if panels else v
        natural_h = (panel["h"] + content - v["h"] + 16) * gui_scale / pixel_scale
        natural_w = (panel["w"] + 16) * gui_scale / pixel_scale
        for scale in range(int(math.ceil(pixel_scale)) - 1, 1, -1):
            if natural_h * scale <= layout["windowHeight"] and natural_w * scale <= layout["windowWidth"]:
                found.append({"check": "scroll-clip", "text": "", "kind": "viewport", "rect": [v["x"], v["y"], v["w"], v["h"]],
                              "detail": f"list of {content:.0f} GUI px in a {v['h']:.0f} px viewport; whole at pixel scale {scale}"})
                break

    if "toasts" in layout:
        raw = layout["boxes"]
        drawn = sum(1 for b in raw if b["kind"] == "toast")
        held = sum(1 for b in raw if b["kind"] == "toast_held")
        if drawn + held != layout["toasts"]:
            found.append({"check": "toast-cover", "text": "", "kind": "toast", "rect": [0, 0, 0, 0],
                          "detail": f"{drawn} drawn and {held} waiting of {layout['toasts']} toasts: one neither drew nor waited"})
        if drawn < layout.get("toastsDrawn", 0):
            found.append({"check": "toast-cover", "text": "", "kind": "toast", "rect": [0, 0, 0, 0],
                          "detail": f"only {drawn} of {layout['toastsDrawn']} toasts drawn where there is room for them"})
    for toast in (b for b in boxes if b["kind"] in ("toast", "tracker")):
        for b in interactive:
            if intersection(toast, b) > 1:
                report("toast-cover", toast, f"over {b['kind']} {b.get('text', '')[:30]!r}".rstrip())

    slot_borders(layout, boxes, report)
    text_centre(layout, image, boxes, [b for b in boxes if b["kind"] == "text" and not scrolled_off(b)], report)

    for need in layout.get("required", []):
        if not any(b["kind"] == need["kind"] and b.get("text") == need["text"] for b in boxes):
            found.append({"check": "missing", "text": need["text"], "kind": need["kind"], "rect": [0, 0, 0, 0],
                          "detail": need.get("why", "required by the layout")})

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
