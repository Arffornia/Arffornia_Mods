"""Arffornia Station: the server spawn, a spaceport at the foot of the Space Elevator tether.

Hub and spoke around the tether: Arrivals (south, the spawn), Simulator (tutorial gate), Market hall, Crate hangar,
Event plaza. Industrial-tech in black and dark grey, copper-orange accents, one extra accent colour per branch.
"""
import math

from dsl import FACINGS, Grad, Palette, S, Zone, hash3, value_noise

SIZE = (120, 256, 120)
G = 3
F = 4
C = (60, 60)
TETHER_TOP = 232
HALFWAY = 118
TRACK = (C[0], C[1] + 4)
CAPSULE = 4

ACCENTS = {
    "arrivals": {"inlay": "waxed_cut_copper", "light": "shroomlight", "color": "#FF8A1F"},
    "simulator": {"inlay": "waxed_oxidized_cut_copper", "light": "sea_lantern", "color": "#3FD0C9"},
    "market": {"inlay": "yellow_terracotta", "light": "ochre_froglight", "color": "#F2C230"},
    "hangar": {"inlay": "red_nether_bricks", "light": "shroomlight", "color": "#E0483A"},
    "events": {"inlay": "amethyst_block", "light": "pearlescent_froglight", "color": "#B57BE0"},
}

BRANCHES = {
    "arrivals": 180,
    "market": 108,
    "hangar": 36,
    "events": 324,
    "simulator": 252,
}


def polar(theta, r):
    a = math.radians(theta)
    return C[0] + math.sin(a) * r, C[1] - math.cos(a) * r


def palette(seed):
    return Palette(
        seed,
        pave=[("polished_deepslate", 5), ("deepslate_tiles", 3), ("cracked_deepslate_tiles", 1)],
        pave_border=[("polished_blackstone_bricks", 5), ("cracked_polished_blackstone_bricks", 1)],
        wall=Grad(
            [("cobbled_deepslate", 3), ("deepslate_bricks", 3), ("tuff", 1)],
            [("deepslate_bricks", 6), ("cracked_deepslate_bricks", 1), ("deepslate_tiles", 2)],
            [("deepslate_tiles", 4), ("deepslate_bricks", 2), ("polished_deepslate", 2)],
        ),
        frame=[("polished_blackstone_bricks", 5), ("polished_blackstone", 2)],
        trim="polished_deepslate",
        roof=[("deepslate_tiles", 4), ("deepslate_bricks", 1)],
        metal=[("waxed_cut_copper", 6), ("waxed_copper_block", 1)],
        core=Grad(
            [("polished_blackstone_bricks", 4), ("polished_blackstone", 2)],
            [("polished_blackstone", 3), ("polished_deepslate", 2)],
            [("polished_deepslate", 3), ("deepslate_tiles", 1)],
        ),
        stone=[("deepslate", 5), ("tuff", 2), ("cobbled_deepslate", 1)],
        planter=[("tuff_bricks", 4), ("polished_tuff", 2)],
    )


# ---- terrain -------------------------------------------------------------------------------------------------------

BUILT = [(46, 87, 74, 114), (6, 60, 30, 80), (90, 56, 116, 84), (66, 8, 92, 34), (27, 8, 55, 34), (103, 13, 109, 20)]


def in_footprint(seed, x, zz):
    """Organic outline: a disc whose radius wanders with the angle, grown around every module by a noisy margin."""
    dx, dz = x + 0.5 - C[0], zz + 0.5 - C[1]
    a = math.atan2(dz, dx)
    radius = 44 + 13 * value_noise(seed + 40, 50 + 7 * math.cos(a), 50 + 7 * math.sin(a), 2.2)
    if math.hypot(dx, dz) <= radius:
        return True
    margin = 2 + 4 * value_noise(seed + 41, x, zz, 5)
    return any(x0 - margin <= x <= x1 + margin and z0 - margin <= zz <= z1 + margin for x0, z0, x1, z1 in BUILT)


def edge_distance(mask):
    """Blocks from each footprint column to the nearest column outside it (4-neighbour BFS)."""
    dist = {}
    queue = []
    for (x, zz) in mask:
        if any((x + dx, zz + dz) not in mask for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            dist[(x, zz)] = 1
            queue.append((x, zz))
    for p in queue:
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (p[0] + dx, p[1] + dz)
            if q in mask and q not in dist:
                dist[q] = dist[p] + 1
                queue.append(q)
    return dist


def terrain(z):
    mask = {(x, zz) for x in range(SIZE[0]) for zz in range(SIZE[2]) if in_footprint(z.seed, x, zz)}
    z.edge = edge_distance(mask)
    for (x, zz) in mask:
        n = value_noise(z.seed, x, zz, 9)
        m = value_noise(z.seed + 3, x, zz, 4)
        top = "grass_block[snowy=false]"
        if n > 0.68:
            top = "moss_block"
        elif n < 0.22:
            top = "coarse_dirt"
        elif m > 0.8:
            top = "podzol[snowy=false]"
        y_top = G
        if z.edge[(x, zz)] <= 3 and value_noise(z.seed + 42, x, zz, 6) > 0.5:
            y_top = G - 1
        for y in range(0, y_top):
            z.set(x, y, zz, "stone" if y < y_top - 1 else "dirt")
        z.set(x, y_top, zz, top)
        z.ground_at(x, zz, y_top)
    for (x, zz) in mask:
        if z.surface[(x, zz)] == G and any(z.surface.get((x + dx, zz + dz)) == G - 1 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            r = hash3(z.seed + 43, x, 0, zz)
            z.set(x, G, zz, "mossy_cobblestone" if r < 0.12 else "moss_block" if r < 0.3 else z.get(x, G, zz))


def outcrops(z):
    """Rock outcrops on the outline: half-sunk mossy boulders that carry the build's edge into the hills."""
    spots = sorted((p for p, d in z.edge.items() if d == 2), key=lambda p: hash3(z.seed + 44, p[0], 0, p[1]))
    placed = []
    for x, zz in spots:
        if len(placed) >= 6:
            break
        if any(math.dist((x, zz), q) < 30 for q in placed) or not natural(z, x, zz, 3):
            continue
        placed.append((x, zz))
        r = 2.6 + hash3(z.seed + 45, x, 1, zz) * 1.8
        for dx in range(-5, 6):
            for dz in range(-5, 6):
                for dy in range(-2, 5):
                    d = math.sqrt(dx * dx + dz * dz + (dy * 1.5) ** 2) + hash3(z.seed + 46, x + dx, dy, zz + dz) * 0.9
                    if d >= r:
                        continue
                    k = hash3(z.seed + 47, x + dx, dy, zz + dz)
                    top = dy >= 0 and d > r - 1.2
                    block = "moss_block" if top and k < 0.55 else "mossy_cobblestone" if k < 0.2 else "andesite" if k < 0.45 \
                        else "tuff" if k < 0.6 else "stone"
                    z.set(x + dx, G + dy, zz + dz, block)


def trails(z):
    """Paths that leave the station and fade into the grass before the outline: gravel, then coarse dirt, then gaps."""
    for x0, z0, x1, z1 in ((60.5, 37.5, 60.5, 1.5), (47.5, 108.5, 25.5, 118.5), (76.5, 106.5, 104.5, 116.5),
                           (33.5, 52.5, 6.5, 40.5), (100.5, 48.5, 118.5, 34.5)):
        length = math.hypot(x1 - x0, z1 - z0)

        def paint(x, zz, side, along, length=length):
            if (x, zz) not in z.surface or z.surface[(x, zz)] != G:
                return
            here = z.get(x, G, zz)
            if not any(k in here for k in ("grass_block", "moss_block", "podzol", "coarse_dirt")) or not z.is_air(x, F, zz):
                return
            t = along / length + (abs(side) - 0.6) * 0.25
            r = hash3(z.seed + 48, x, 0, zz)
            if r < t * 1.15 - 0.15:
                return
            z.set(x, G, zz, "dirt_path" if t < 0.35 and r < 0.6 else "gravel" if r < 0.45 else "coarse_dirt")
        z.brush_line((x0, z0), (x1, z1), 3, paint)


def scatter_plants(z):
    for x in range(SIZE[0]):
        for zz in range(SIZE[2]):
            y = top_y(z, x, zz)
            below = z.get(x, y - 1, zz)
            if not any(b in below for b in ("grass_block", "moss_block", "podzol")):
                continue
            r = hash3(z.seed + 5, x, y, zz)
            if r < 0.16:
                z.set(x, y, zz, "short_grass")
            elif r < 0.2:
                z.set(x, y, zz, "fern")
            elif r < 0.215:
                z.set(x, y, zz, "azure_bluet")
            elif r < 0.225:
                z.set(x, y, zz, "lily_of_the_valley")


def top_y(z, x, zz):
    y = SIZE[1] - 1
    while y > 0 and z.get(x, y, zz) == "minecraft:air":
        y -= 1
    return y + 1


def ground_y(z, x, zz):
    y = F + 6
    while y > 0 and (z.get(x, y, zz) == "minecraft:air" or "grass" in z.get(x, y, zz) and "block" not in z.get(x, y, zz)
                     or "fern" in z.get(x, y, zz)):
        y -= 1
    return y + 1


# ---- hub and tether ------------------------------------------------------------------------------------------------

def hub(z):
    cx, cz = C
    for x in range(cx - 23, cx + 24):
        for zz in range(cz - 23, cz + 24):
            if z.in_octagon(cx, cz, 23, x, zz, cut=14):
                border = not z.in_octagon(cx, cz, 22, x, zz, cut=14)
                ring = z.in_octagon(cx, cz, 18, x, zz, cut=11) and not z.in_octagon(cx, cz, 17, x, zz, cut=11)
                glow = ring and hash3(z.seed + 50, x, 0, zz) < 0.22
                z.set(x, G, zz, "shroomlight" if glow else "pave_border" if border or ring else "pave")
                for y in range(F, F + 4):
                    z.set(x, y, zz, "air")
    for x in range(cx - 13, cx + 14):
        for zz in range(cz - 13, cz + 14):
            if z.in_octagon(cx, cz, 12, x, zz, cut=7):
                z.set(x, F, zz, "pave")
            elif z.in_octagon(cx, cz, 13, x, zz, cut=7):
                z.slab(x, F, zz, "trim")
    for name, theta in BRANCHES.items():
        inlay = ACCENTS[name]["inlay"]
        for r10 in range(140, 225):
            r = r10 / 10
            x, zz = polar(theta, r)
            if int(r) % 3 != 2:
                z.set(int(math.floor(x)), G, int(math.floor(zz)), inlay)
        tx, tz = polar(theta + 9, 20)
        totem(z, int(tx), int(tz), name)
    for k in range(8):
        a = k * 45 + 22.5
        x, zz = polar(a, 16.5)
        z.lantern_post(int(x), F, int(zz), h=4, light="lantern")


def totem(z, x, zz, name):
    acc = ACCENTS[name]
    z.set(x, F, zz, "polished_blackstone_bricks")
    for y in range(F + 1, F + 6):
        z.set(x, y, zz, "polished_blackstone" if y != F + 3 else acc["inlay"])
    z.set(x, F + 6, zz, acc["light"])
    z.slab(x, F + 7, zz, "trim")
    for d in FACINGS:
        dx, dz = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}[d]
        z.stairs(x + dx, F, zz + dz, "frame", FACINGS[(FACINGS.index(d) + 2) % 4])
    z.text(x, F + 8.2, zz, f"zone.arffornia.station.{name}", name.upper(), color=acc["color"], scale=2.4 if name == "arrivals" else 1.6)


def tether(z):
    cx, cz = C
    base = F + 1
    for y in range(base, base + 9):
        t = (y - base) / 8
        for x in range(cx - 7, cx + 8):
            for zz in range(cz - 7, cz + 8):
                if z.in_octagon(cx, cz, 7, x, zz, cut=4):
                    z.set(x, y, zz, "wall", t=t)
    for x in range(cx - 8, cx + 9):
        for zz in range(cz - 8, cz + 9):
            if z.in_octagon(cx, cz, 8, x, zz, cut=5) and not z.in_octagon(cx, cz, 7, x, zz, cut=4):
                dx, dz = x - cx, zz - cz
                facing = "south" if abs(dz) >= abs(dx) and dz > 0 else "north" if abs(dz) >= abs(dx) else "east" if dx > 0 else "west"
                inward = FACINGS[(FACINGS.index(facing) + 2) % 4]
                z.stairs(x, base, zz, "frame", inward)
                z.stairs(x, base + 8, zz, "trim", inward, "top")
    for face, (dx, dz) in {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.items():
        for s in (-2, -1, 0, 1, 2):
            for y in range(base + 2, base + 7):
                px, pz = cx + dx * 7 + (s if dz else 0), cz + dz * 7 + (s if dx else 0)
                if abs(s) == 2:
                    z.set(px + dx, y, pz + dz, "frame")
                elif y in (base + 2, base + 6):
                    z.set(px, y, pz, "metal")
                else:
                    z.set(px, y, pz, "black_stained_glass")
                    z.set(px - dx, y, pz - dz, "shroomlight")
        for s in (-1, 0, 1):
            px, pz = cx + dx * 8 + (s if dz else 0), cz + dz * 8 + (s if dx else 0)
            z.stairs(px, base + 1, pz, "frame", FACINGS[(FACINGS.index(face) + 2) % 4])
    for x in range(cx - 7, cx + 8):
        for zz in range(cz - 7, cz + 8):
            if z.in_octagon(cx, cz, 7, x, zz, cut=4):
                z.set(x, base + 9, zz, "pave")
    for sx, sz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        for k in range(5, 14):
            h = int(26 - (k - 5) * 2.5)
            for off in (0, 1):
                x, zz = cx + sx * (k + off), cz + sz * k
                for y in range(base, base + h):
                    z.set(x, y, zz, "frame", t=(y - base) / max(1, h))
                outward = ("east" if sx > 0 else "west")
                z.stairs(x, base + h, zz, "frame", FACINGS[(FACINGS.index(outward) + 2) % 4])
            z.set(cx + sx * k, base + h - 1, cz + sz * k, "metal")
        z.set(cx + sx * 13, base + 2, cz + sz * 13, "waxed_copper_bulb[lit=true,powered=false]")
    core(z, base + 10)


def core_radius(y):
    return 3 if y < 70 else 2 if y < 160 else 1


def core(z, y0):
    cx, cz = C
    top = TETHER_TOP
    for y in range(y0, top):
        r = core_radius(y)
        t = (y - y0) / (top - y0)
        for x in range(cx - r, cx + r + 1):
            for zz in range(cz - r, cz + r + 1):
                ax, az = abs(x - cx), abs(zz - cz)
                if r >= 2 and ax == r and az == r:
                    continue
                if r == 3 and ax + az > 5:
                    continue
                edge = ax == r or az == r
                if edge and (ax == 0 or az == 0):
                    z.set(x, y, zz, "metal" if (y - y0) % 12 in (5, 6, 7) else "shroomlight")
                else:
                    z.set(x, y, zz, "core", t=t)
        for k in range(r + 1, TRACK[1] - cz):
            stripe = k == TRACK[1] - cz - 1
            z.set(cx, y, cz + k, ("metal" if (y - y0) % 12 in (5, 6, 7) else "shroomlight") if stripe else "frame")
        if (y - y0) % 12 == 6:
            for x in range(cx - r - 1, cx + r + 2):
                for zz in range(cz - r - 1, cz + r + 2):
                    ax, az = abs(x - cx), abs(zz - cz)
                    if max(ax, az) == r + 1 and not (ax == r + 1 and az == r + 1) and not (x == cx and zz > cz):
                        z.set(x, y, zz, "trim")
                        z.slab(x, y + 1, zz, "trim")
            for dx, dz in ((0, -1), (1, 0), (-1, 0)):
                z.set(cx + dx * (r + 1), y, cz + dz * (r + 1), "waxed_copper_bulb[lit=true,powered=false]")
        if (y - y0) % 48 == 30:
            collar(z, y, r + 4)
    halfway(z, HALFWAY)
    cap(z, top)
    track(z, y0, top)


def track(z, y0, top):
    """The capsule's slot up the south face, towards Arrivals: collars, the halfway spoke and ring trims stop short of
    it, a lit pad marks the launch on the base roof and the capsule docks under the summit cap."""
    cx, cz = C
    tx, tz = TRACK
    for y in range(y0, top):
        z.set(tx, y, tz, "air")
    z.set(tx, y0 - 1, tz, "shroomlight")
    for dx in (-1, 1):
        z.set(tx + dx, y0 - 1, tz, "waxed_cut_copper")
    sections = [(y, core_radius(y)) for y in range(y0, top) if y == y0 or core_radius(y) != core_radius(y - 1)]
    z.tether((cx + 0.5, cz + 0.5), (tx + 0.5, tz + 0.5), y0, top - CAPSULE, sections)


def collar(z, y, r):
    cx, cz = C
    for x in range(cx - r, cx + r + 1):
        for zz in range(cz - r, cz + r + 1):
            d = math.hypot(x - cx, zz - cz)
            if r - 1.6 < d <= r + 0.4:
                z.slab(x, y, zz, "trim")
                z.set(x, y - 1, zz, "trim") if d > r - 0.6 else None
            elif 2 < d <= r - 1.6:
                z.slab(x, y, zz, "roof")
    for k in range(8):
        x, zz = polar(k * 45, r - 0.5)
        z.set(int(x), y - 2, int(zz), "chain[axis=y]")
        z.set(int(x), y - 3, int(zz), "lantern[hanging=true,waterlogged=false]")


def halfway(z, y):
    """The halfway platform: a ring deck on eight spokes, its underside studded with light so it reads from the ground
    at night, lanterns hanging off the rim and four glazed pods."""
    cx, cz = C
    for x in range(cx - 15, cx + 16):
        for zz in range(cz - 15, cz + 16):
            dx, dz = x - cx, zz - cz
            d = math.hypot(dx, dz)
            ang = (math.degrees(math.atan2(dx, -dz)) + 360) % 360
            spoke = d > 2.5 and min(abs(ang - k * 45) % 360 for k in range(9)) * math.pi / 180 * d < 1.1
            if 9.5 < d <= 14.4 or (spoke and d <= 9.5):
                rim = d > 13.5
                z.set(x, y, zz, "frame" if rim or spoke and d <= 9.5 else "pave")
                if rim:
                    z.slab(x, y + 1, zz, "metal")
                if 10.5 < d <= 12.5 and (int(ang) // 6) % 4 == 0:
                    z.set(x, y - 1, zz, "shroomlight")
                elif spoke and d <= 9.5 and int(d) % 3 == 0:
                    z.set(x, y - 1, zz, "shroomlight")
                elif d <= 13.5 and 9.5 < d:
                    z.slab(x, y - 1, zz, "trim", "top")
    for k in range(16):
        x, zz = polar(k * 22.5 + 11.25, 14.0)
        for dy in (1, 2):
            z.set(int(x), y - dy, int(zz), "chain[axis=y]")
        z.set(int(x), y - 3, int(zz), "lantern[hanging=true,waterlogged=false]")
    for k in range(4):
        px, pz = polar(k * 90 + 45, 11.5)
        px, pz = int(px), int(pz)
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                for dy in range(1, 4):
                    corner = abs(dx) == 1 and abs(dz) == 1
                    z.set(px + dx, y + dy, pz + dz, "frame" if corner or dy == 3 else "black_stained_glass")
        z.set(px, y + 1, pz, "shroomlight")
        z.slab(px, y + 4, pz, "metal")
    for dy in range(-4, 0):
        for x in range(cx - 4, cx + 5):
            for zz in range(cz - 4, cz + 5):
                if max(abs(x - cx), abs(zz - cz)) == 3 + (dy == -1) and z.is_air(x, y + dy, zz) and dy >= -2:
                    z.stairs(x, y + dy, zz, "frame", "north" if zz < cz else "south" if zz > cz else "west" if x < cx else "east", "top")


def cap(z, top):
    cx, cz = C
    for x in range(cx - 6, cx + 7):
        for zz in range(cz - 6, cz + 7):
            d = math.hypot(x - cx, zz - cz)
            if d <= 6.4:
                z.set(x, top, zz, "frame" if d > 5.4 else "polished_deepslate")
                if d <= 5.4:
                    z.set(x, top + 1, zz, "metal" if d > 4.4 else "polished_blackstone")
                if d > 5.4:
                    z.slab(x, top + 1, zz, "trim")
    for x in range(cx - 1, cx + 2):
        for zz in range(cz - 1, cz + 2):
            z.set(x, top + 1, zz, "iron_block")
            z.set(x, top + 2, zz, "orange_stained_glass" if (x, zz) == C else "polished_blackstone_slab[type=bottom,waterlogged=false]")
    z.set(cx, top + 1, cz, "beacon")
    z.set(cx, top + 2, cz, "orange_stained_glass")
    for x in range(cx - 1, cx + 2):
        for zz in range(cz - 1, cz + 2):
            z.set(x, top, zz, "iron_block")
    for k in range(4):
        for h in range(0, 12):
            r = 5.6 - h * 0.22
            x, zz = polar(k * 90 + 45, r)
            z.set(int(x), top + 2 + h, int(zz), "frame" if h < 11 else "metal")
        x, zz = polar(k * 90 + 45, 5.6 - 11 * 0.22)
        z.set(int(x), top + 14, int(zz), "end_rod[facing=up]")
        z.set(int(x), top + 15, int(zz), "lightning_rod[facing=up,powered=false,waterlogged=false]")
    for k in range(8):
        x, zz = polar(k * 45 + 22, 4)
        z.set(int(x), top + 2, int(zz), "end_rod[facing=up]")
    for x in range(cx - 7, cx + 8):
        for zz in range(cz - 7, cz + 8):
            d = math.hypot(x - cx, zz - cz)
            if 4.4 < d <= 6.4:
                z.set(x, top - 1, zz, "shroomlight" if d > 5.4 else "trim")
            elif 6.4 < d <= 7.4:
                z.stairs(x, top - 1, zz, "trim", "north" if abs(zz - cz) >= abs(x - cx) and zz < cz else "south" if abs(zz - cz) >= abs(x - cx)
                         else "west" if x < cx else "east", "top")
    z.landmarks = [[cx + 0.5, y, cz + 0.5] for y in (F + 9, F + 20, F + 40, F + 80, HALFWAY, top)]


# ---- branches -------------------------------------------------------------------------------------------------------

def entrance_text(z, x, y, zz, name, facing="north"):
    acc = ACCENTS[name]
    z.text(x, y, zz, f"zone.arffornia.station.{name}", name.upper(), color=acc["color"], scale=3.0, billboard="vertical", facing=facing)


def arrivals(z):
    cx, cz = 60, 98
    with z.module("arrivals"):
        for x in range(cx - 12, cx + 13):
            for zz in range(cz - 12, cz + 13):
                d = math.hypot(x - cx, zz - cz)
                if d <= 9.4:
                    for y in range(F, F + 5):
                        z.set(x, y, zz, "air")
                    if d > 7.4:
                        z.set(x, G, zz, "metal")
                    elif d > 6.4:
                        z.set(x, G, zz, "polished_blackstone_bricks")
                    elif d <= 1.5:
                        z.set(x, G, zz, "chiseled_polished_blackstone")
                    else:
                        z.set(x, G, zz, "pave")
                elif d <= 10.4:
                    north = zz < cz - 5 and abs(x - cx) <= 4
                    northwest = x < cx and zz < cz - 2
                    northeast = x > cx and zz < cz - 2
                    if not (north or northwest or northeast):
                        z.slab(x, F, zz, "frame")
                    else:
                        z.set(x, G, zz, "pave_border")
        for k in range(8):
            x, zz = polar_at(cx, cz, k * 45 + 22.5, 8.2)
            z.set(int(x), G, int(zz), "shroomlight")
        for dz in (-4, -3, -2):
            z.set(cx, G, cz + dz, "waxed_cut_copper")
        for x in range(cx - 9, cx + 10):
            for zz in range(cz + 11, cz + 15):
                d = math.hypot(x - cx, zz - cz)
                if 10.6 < d <= 14.2 and zz > cz + 3:
                    z.set(x, F, zz, "planter")
                    if d < 13.2:
                        z.set(x, F, zz, "moss_block")
                        z.set(x, F + 1, zz, "azalea" if hash3(z.seed, x, 1, zz) < 0.3 else "short_grass")
        gantry(z, cx, cz - 10)
        kiosk(z, cx - 7, cz - 7, cx, cz)
        z.tree(cx - 11, F + 1, cz + 9, "dark_oak", 5, 3)
        z.tree(cx + 11, F + 1, cz + 9, "dark_oak", 6, 3)
        for x, zz in ((cx - 11, cz + 9), (cx + 11, cz + 9)):
            z.set(x, F, zz, "planter")
        z.slot("spawn", cx, F, cz, "north")
        z.camera("eye_spawn", (cx + 0.5, F + 1.62, cz + 0.5), (C[0] + 0.5, F + 22, C[1] + 0.5))
        z.camera("eye_spawn_night", (cx + 0.5, F + 1.62, cz + 0.5), (C[0] + 0.5, F + 22, C[1] + 0.5), time=18000)
        z.camera("end_arrivals", (cx + 0.5, F + 1.62, cz + 8.5), (C[0] + 0.5, F + 30, C[1] + 0.5))
        z.branches.append({"name": "arrivals", "entrance": [cx, F, cz - 9], "end": [cx, F, cz + 8], "first_goal": False})


def polar_at(cx, cz, theta, r):
    a = math.radians(theta)
    return cx + 0.5 + math.sin(a) * r, cz + 0.5 - math.cos(a) * r


def gantry(z, cx, zz):
    for sx in (-1, 1):
        x0 = cx + sx * 8
        for x in (x0, x0 + sx):
            for dz in (0, 1):
                z.pillar(x, zz + dz, F, 11, "frame")
                z.set(x, F + 4, zz + dz, "metal")
        for dz in (-1, 2):
            z.stairs(x0, F, zz + dz, "frame", "south" if dz < 0 else "north")
            z.stairs(x0 + sx, F, zz + dz, "frame", "south" if dz < 0 else "north")
        z.set(x0 - sx, F + 9, zz, "waxed_copper_bulb[lit=true,powered=false]")
    for x in range(cx - 9, cx + 10):
        for dz in (0, 1):
            z.set(x, F + 11, zz + dz, "trim")
            z.set(x, F + 12, zz + dz, "roof")
        z.stairs(x, F + 10, zz - 1, "trim", "south", "top")
        z.stairs(x, F + 10, zz + 2, "trim", "north", "top")
        z.slab(x, F + 13, zz, "metal")
        z.slab(x, F + 13, zz + 1, "metal")
        if abs(x - cx) < 7 and (x - cx) % 3 == 0:
            z.set(x, F + 10, zz, "chain[axis=y]")
            z.set(x, F + 9, zz, "lantern[hanging=true,waterlogged=false]")
    z.text(cx, F + 11.0, zz + 2.62, "zone.arffornia.station.title", "ARFFORNIA STATION", color="#FF8A1F", scale=2.2, billboard="fixed", facing="south", background=0)


def kiosk(z, x, zz, sx, sz):
    for dx in (-1, 1):
        for dz in (-1, 1):
            for y in range(F, F + 4):
                z.post(x + dx, y, zz + dz, "frame")
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            z.slab(x + dx, F + 4, zz + dz, "metal" if max(abs(dx), abs(dz)) == 1 else "trim")
    z.set(x, F + 4, zz, "trim")
    z.set(x, F + 3, zz, "lantern[hanging=true,waterlogged=false]")
    z.stairs(x + 1, F, zz + 1, "dark_oak_planks", "north", "top")
    yaw = math.degrees(math.atan2(-(sx - x), (sz - zz)))
    entry = z.slot("guide", x, F, zz, "south")
    entry["yaw"] = round(yaw, 1)
    z.text(x, F + 5.6, zz, "zone.arffornia.station.guide", "GUIDE", color="#FF8A1F", scale=1.4)


def simulator(z):
    ex, ez = 30, 70
    acc = ACCENTS["simulator"]
    with z.module("simulator", (ex, 0, ez), 1):
        for x in range(-10, 11):
            for zz in range(0, 22):
                for y in range(F, F + 12):
                    z.set(x, y, zz, "air")
                z.set(x, G, zz, "pave")
        hall_floor(z, -8, 1, 8, 19)
        z.wall((-8, 19), (8, 19), F, 9, "wall", frame="frame", plinth="frame", cornice="trim", outward="south", bay=4,
               windows=(3, 2, 4))
        for side, out in ((-8, "west"), (8, "east")):
            z.wall((side, 1), (side, 19), F, 9, "wall", frame="frame", plinth="frame", cornice="trim", outward=out, bay=3,
                   windows=(3, 2, 3))
        z.wall((-8, 1), (8, 1), F, 9, "wall", frame="frame", plinth="frame", cornice="trim", outward="north", bay=4,
               openings=[(6, 5, 6)])
        for y in range(F, F + 7):
            for x in (-3, 3):
                z.set(x, y, 0, acc["inlay"] if y < F + 6 else "frame")
        for x in range(-3, 4):
            z.set(x, F + 6, 0, acc["inlay"])
            z.set(x, F + 7, 0, "frame")
        z.set(0, F + 7, 0, acc["light"])
        z.roof_gable(-8, 1, 8, 19, F + 9, "z", "roof", overhang=1, gable="wall")
        for x in range(-3, 4):
            for zz in range(5, 17):
                for y in range(F + 14, F + 20):
                    if "stairs" in z.get(x, y, zz) or "slab" in z.get(x, y, zz):
                        z.set(x, y, zz, "gray_stained_glass" if zz % 4 else "frame")
        for x in range(-7, 8):
            for y in range(F + 11, F + 18):
                if "wall" not in z.get(x, y, 1) and not any(k in z.get(x, y, 1) for k in ("deepslate", "tuff", "blackstone")):
                    continue
                if y < F + 12:
                    continue
                if abs(x) >= 1 and y < F + 9 + 8 - abs(x) and abs(x) % 4 != 0:
                    z.set(x, y, 1, "glass")
                elif abs(x) == 0 and y < F + 16:
                    z.set(x, y, 1, "cyan_stained_glass" if y % 4 == 0 else "glass")
        for x in range(-5, 6, 5):
            for zz in range(4, 19, 5):
                hang(z, x, F + 6, zz)
        dais_x, dais_z = 0, 13
        for x in range(-3, 4):
            for zz in range(dais_z - 3, dais_z + 4):
                edge = max(abs(x), abs(zz - dais_z)) == 3
                if edge:
                    z.slab(x, F, zz, "trim")
                else:
                    z.set(x, F, zz, acc["inlay"] if max(abs(x), abs(zz - dais_z)) == 2 else "polished_deepslate")
        z.set(0, F, dais_z, acc["light"])
        z.slot("gate", dais_x, F + 1, dais_z, "north", block="arffornia:tutorial_gate")
        z.text(0, F + 5, dais_z, "zone.arffornia.station.gate", "TUTORIAL GATE", color=acc["color"], scale=1.2)
        for zz in range(3, 19, 4):
            z.set(0, G, zz, acc["inlay"])
        mast(z, 6, 21)
        entrance_text(z, 0, F + 9.8, -1, "simulator")
        z.camera("entrance_simulator", (0.5, F + 1.62, -9.5), (0.5, F + 5, 1.5))
        z.camera("end_simulator", (4.5, F + 1.62, 17.5), (-9.5, F + 40, -47))
        wx, wy, wz = z.world(0, F, 0)
        ex2, _, ez2 = z.world(4, F, 17)
        z.branches.append({"name": "simulator", "entrance": [wx, wy, wz], "end": [ex2, F, ez2], "first_goal": True})


def hang(z, x, y, zz, top=14):
    z.set(x, y, zz, "lantern[hanging=true,waterlogged=false]")
    for yy in range(y + 1, y + top):
        if not z.is_air(x, yy, zz):
            return
        z.set(x, yy, zz, "chain[axis=y]")


def hall_floor(z, x0, z0, x1, z1):
    for x in range(x0, x1 + 1):
        for zz in range(z0, z1 + 1):
            z.set(x, G, zz, "pave" if (x + zz) % 4 else "trim")


def mast(z, x, zz):
    for y in range(F, F + 30):
        for dx in (0, 1):
            for dz in (0, 1):
                z.post(x + dx, y, zz + dz, "frame") if (y - F) % 6 else z.set(x + dx, y, zz + dz, "trim")
    for dx in range(-2, 4):
        for dz in range(-2, 4):
            if math.hypot(dx - 0.5, dz - 0.5) <= 2.6:
                z.slab(x + dx, F + 30, zz + dz, "metal")
    z.set(x, F + 31, zz, "sea_lantern")
    z.set(x, F + 32, zz, "lightning_rod[facing=up,powered=false,waterlogged=false]")


def market(z):
    ex, ez = 90, 70
    acc = ACCENTS["market"]
    with z.module("market", (ex, 0, ez), 3):
        for x in range(-14, 15):
            for zz in range(0, 27):
                for y in range(F, F + 10):
                    z.set(x, y, zz, "air")
                z.set(x, G, zz, "pave")
        hall_floor(z, -12, 2, 12, 24)
        for side, out in ((-13, "west"), (13, "east")):
            z.wall((side, 1), (side, 25), F, 7, "wall", frame="frame", plinth="frame", cornice="trim", outward=out, bay=4,
                   windows=(2, 4, 4))
        z.wall((-13, 25), (13, 25), F, 7, "wall", frame="frame", plinth="frame", cornice="trim", outward="south", bay=4)
        z.wall((-13, 1), (13, 1), F, 7, "wall", frame="frame", plinth="frame", cornice="trim", outward="north", bay=4,
               openings=[(2, 7, 5), (10, 7, 6), (18, 7, 5)])
        for x in (-4, 4):
            for y in range(F, F + 6):
                z.set(x, y, 0, "frame")
        for x in range(-4, 5):
            z.set(x, F + 6, 0, acc["inlay"] if abs(x) < 4 else "frame")
        z.set(0, F + 6, 0, acc["light"])
        for k in range(4):
            z0 = 1 + k * 6
            for j in range(6):
                zz = z0 + j
                for x in range(-14, 15):
                    if j < 5:
                        glazed = abs(x) < 12 and x % 4 != 2
                        if glazed:
                            z.set(x, F + 7 + j, zz, "gray_stained_glass")
                        else:
                            z.stairs(x, F + 7 + j, zz, "roof", "south")
                        for y in range(F + 7, F + 7 + j):
                            if abs(x) == 13 or abs(x) == 14:
                                z.set(x, y, zz, "wall") if abs(x) == 13 else None
                    else:
                        for y in range(F + 7, F + 13):
                            z.set(x, y, zz, "black_stained_glass_pane" if abs(x) < 13 and y < F + 12 else "frame")
                        z.slab(x, F + 13, zz, "metal")
        for row, xs in (("west", range(-12, -7)), ("east", range(8, 13))):
            sign_x = -8 if row == "west" else 8
            facing_aisle = "east" if row == "west" else "west"
            for i in range(5):
                za = 3 + i * 4
                for zz in (za, za + 3):
                    for x in xs:
                        if zz == za:
                            for y in range(F, F + 3):
                                z.set(x, y, zz, "dark_oak_planks" if y < F + 2 else "polished_blackstone_slab[type=bottom,waterlogged=false]")
                for y in range(F, F + 4):
                    z.post(sign_x, y, za, "frame")
                for zz in range(za + 1, za + 3):
                    z.stairs(sign_x, F, zz, "dark_oak_planks", facing_aisle, "top")
                for zz in range(za, za + 4):
                    for x in xs:
                        z.slab(x, F + 4, zz, "metal")
                    z.slab(sign_x + (1 if row == "west" else -1), F + 4, zz, "metal")
                z.set(sign_x, F + 4, za, acc["inlay"])
                hx = sign_x - (2 if row == "west" else -2)
                z.set(hx, F + 3, za + 2, "lantern[hanging=true,waterlogged=false]")
                z.set(hx, F + 4, za + 2, "trim")
                sx = sign_x + (1 if row == "west" else -1)
                z.sign(sx, F + 2, za, facing_aisle, [("zone.arffornia.station.stall", "Stall"), ("zone.arffornia.station.stall_free", "Free")])
                z.slot("stall_sign", sx, F + 2, za, facing_aisle, stall=len(z.slots.get("stall_sign", [])) + 1)
        for zz in range(3, 25, 4):
            z.set(0, G, zz, acc["light"])
            z.set(-3, G, zz + 2, acc["inlay"])
            z.set(3, G, zz + 2, acc["inlay"])
        entrance_text(z, 0, F + 15, -1, "market")
        z.camera("entrance_market", (0.5, F + 1.62, -10.5), (0.5, F + 4, 3.5))
        z.camera("end_market", (0.5, F + 1.62, 23.5), (0.5 - 50 * 0, F + 15, -40))
        wx, wy, wz = z.world(0, F, 0)
        e2 = z.world(0, F, 23)
        z.branches.append({"name": "market", "entrance": [wx, wy, wz], "end": list(e2), "first_goal": False})


def hangar(z):
    ex, ez = 79, 34
    acc = ACCENTS["hangar"]
    with z.module("hangar", (ex, 0, ez), 2):
        for x in range(-13, 14):
            for zz in range(0, 27):
                for y in range(F, F + 14):
                    z.set(x, y, zz, "air")
                z.set(x, G, zz, "pave")
        hall_floor(z, -10, 1, 10, 24)
        tops = z.roof_barrel(0, 2, 24, F - 1, 11, "roof", skip=lambda dx, zz: abs(dx) <= 2 and zz % 8 in (3, 4, 5))
        for zz in range(2, 25):
            if zz % 8 in (3, 4, 5):
                for dx in range(-2, 3):
                    z.set(dx, F - 1 + tops[dx], zz, "gray_stained_glass")
        for zz in list(range(2, 25, 4)) + [0, 1]:
            rib(z, tops, zz)
        for dx in range(-11, 12):
            h = tops[dx]
            for yy in range(0, h + 1):
                z.set(dx, F - 1 + yy, 24, "wall", t=yy / 11)
        for dx in (-1, 0, 1):
            z.set(dx, F + tops[dx], 0, acc["inlay"])
        for dx in range(-11, 12):
            z.set(dx, G, 1, "pave_border")
        pedestals = [(-6, 8), (6, 8), (-6, 13), (6, 13), (-6, 18), (6, 18)]
        for i, (px, pz) in enumerate(pedestals):
            pedestal(z, px, pz, acc)
            z.slot("crate", px, F + 1, pz, "east" if px < 0 else "west", index=i + 1)
        for x in range(-3, 4):
            for zz in range(19, 24):
                edge = abs(x) == 3 or zz in (19, 23)
                z.slab(x, F, zz, "trim") if edge else z.set(x, F, zz, acc["inlay"] if (x + zz) % 2 else "polished_blackstone")
        z.set(0, F, 21, "polished_blackstone_bricks")
        z.slot("crate_featured", 0, F + 1, 21, "north")
        for zz in range(3, 19, 2):
            z.set(0, G, zz, acc["inlay"])
        for zz in (6, 10, 14, 18, 22):
            for dx in (-6, 0, 6):
                h = tops.get(dx, 0)
                y_top = F - 1 + h
                for y in range(F + 6, y_top):
                    z.set(dx, y, zz, "chain[axis=y]")
                z.set(dx, F + 5, zz, "lantern[hanging=true,waterlogged=false]")
        entrance_text(z, 0, F + 13.5, -1, "hangar")
        z.camera("entrance_hangar", (0.5, F + 1.62, -10.5), (0.5, F + 5, 6.5))
        z.camera("end_hangar", (0.5, F + 1.62, 19.5), (0.5, F + 20, -30))
        wx, wy, wz = z.world(0, F, 0)
        z.branches.append({"name": "hangar", "entrance": [wx, wy, wz], "end": list(z.world(0, F, 18)), "first_goal": False})


def rib(z, tops, zz):
    """A frame rib one block proud of the vault, down to its own foot at each side."""
    for dx in range(-11, 12):
        inner = tops[dx - (1 if dx > 0 else -1)] if dx else tops[0]
        for yy in range(tops[dx], max(tops[dx], inner) + 1):
            z.set(dx, F + yy, zz, "frame")
    for side in (-12, 12):
        for yy in range(0, tops[11 if side > 0 else -11] + 2):
            z.set(side, F - 1 + yy, zz, "frame")


def pedestal(z, x, zz, acc):
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            if dx == 0 and dz == 0:
                z.set(x, F, zz, "polished_blackstone_bricks")
            elif dx == 0 or dz == 0:
                facing = {(1, 0): "west", (-1, 0): "east", (0, 1): "north", (0, -1): "south"}[(dx, dz)]
                z.stairs(x + dx, F, zz + dz, "frame", facing)
            else:
                z.set(x + dx, G, zz + dz, acc["inlay"])


def events(z):
    ex, ez = 41, 34
    acc = ACCENTS["events"]
    with z.module("events", (ex, 0, ez), 2):
        cz = 15
        for x in range(-14, 15):
            for zz in range(0, 27):
                for y in range(1, F + 8):
                    if y >= G or math.hypot(x, zz - cz) <= 13.4 and zz <= cz + 2:
                        z.set(x, y, zz, "air")
                z.set(x, G, zz, "pave") if zz < 2 or zz > 24 or abs(x) > 13 else None
        for x in range(-14, 15):
            for zz in range(1, cz + 3):
                d = math.hypot(x, zz - cz)
                if d > 13.4:
                    continue
                tier = 0 if d > 11 else 1 if d > 9 else 2 if d > 7 else 3
                floor = G - tier
                for y in range(0, floor):
                    z.set(x, y, zz, "stone")
                lit = tier > 0 and d <= band_outer_of(tier) - 1.0 and x % 4 == 0
                z.set(x, floor, zz, acc["light"] if lit or tier == 3 and (x + zz) % 6 == 0 else "pave" if tier < 3 else "polished_deepslate")
                band_outer = band_outer_of(tier)
                if tier > 0 and d > band_outer - 1.0 and abs(x) > 1:
                    away = "north" if abs(zz - cz) >= abs(x) * 0.6 else ("west" if x < 0 else "east")
                    z.stairs(x, floor + 1, zz, "dark_oak_planks", away)
                if tier == 0 and d > 12.4 and abs(x) > 2:
                    z.post(x, F, zz, "frame")
        for x in range(-9, 10):
            for zz in range(cz + 3, cz + 9):
                for y in range(0, 1):
                    z.set(x, y, zz, "stone")
                z.set(x, 1, zz, "polished_blackstone" if (x + zz) % 3 else "polished_deepslate")
                for y in range(2, G + 1):
                    z.set(x, y, zz, "air")
                if zz == cz + 3:
                    z.slab(x, 2, zz, "trim")
            for zz in range(cz + 4, cz + 9):
                z.set(x, 2, zz, "polished_deepslate" if zz != cz + 5 else acc["inlay"])
        for x in range(-14, 15):
            for zz in range(cz + 3, cz + 10):
                if abs(x) > 9 and z.is_air(x, G, zz):
                    for y in range(0, G):
                        z.set(x, y, zz, "stone")
                    z.set(x, G, zz, "pave")
        for zz in range(cz + 3, cz + 10):
            for x in (-10, 10):
                for y in range(1, G + 1):
                    z.set(x, y, zz, "wall")
                z.post(x, F, zz, "frame")
        stage_arch(z, 0, cz + 9, acc)
        for sx in (-12, 12):
            light_mast(z, sx, cz + 7, acc)
        for sx in (-3, 3):
            z.pillar(sx, 0, F, 6, "frame")
            z.set(sx, F + 5, 0, acc["light"])
        for x in range(-3, 4):
            z.set(x, F + 6, 0, "trim")
            z.slab(x, F + 7, 0, "metal")
        z.set(0, F + 6, 0, acc["light"])
        z.slot("event_stage", 0, 3, cz + 6, "north")
        entrance_text(z, 0, F + 8.5, 0, "events")
        z.camera("entrance_events", (0.5, F + 1.62, -9.5), (0.5, F, 12.5))
        z.camera("end_events", (0.5, 3 + 1.62, cz + 6.5), (0.5 + 19, F + 20, -26))
        wx, wy, wz = z.world(0, F, 0)
        z.branches.append({"name": "events", "entrance": [wx, wy, wz], "end": list(z.world(0, 3, cz + 6)), "first_goal": False})


def band_outer_of(tier):
    return {0: 13.4, 1: 11, 2: 9, 3: 7}[tier]


def stage_arch(z, cx, zz, acc):
    r = 10
    for x in range(-r - 1, r + 2):
        h_out = math.sqrt(max(0.0, (r + 1.5) ** 2 - x * x))
        h_in = math.sqrt(max(0.0, (r - 0.5) ** 2 - x * x)) if abs(x) < r - 0.5 else -1
        for y in range(0, int(h_out) + 1):
            if y > h_in:
                for dz in (0, 1):
                    z.set(cx + x, 2 + y, zz + dz, "frame" if dz else "wall", t=y / r)
        if abs(x) < r - 0.5:
            z.set(cx + x, 2 + int(h_in) + 1, zz - 1, acc["light"]) if x % 3 == 0 else None
    for x in range(-r + 1, r):
        for y in range(1, int(math.sqrt(max(0.0, (r - 0.5) ** 2 - x * x))) + 1):
            z.set(cx + x, 2 + y, zz + 1, "tinted_glass")
    for x in range(-r - 1, r + 2):
        z.set(cx + x, 2, zz, "frame")
        z.set(cx + x, 2, zz + 1, "frame")


def light_mast(z, x, zz, acc):
    for y in range(G, F + 14):
        z.post(x, y, zz, "frame") if (y - G) % 5 else z.set(x, y, zz, "trim")
    z.set(x, F + 14, zz, acc["light"])
    z.slab(x, F + 15, zz, "metal")
    for d in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        z.set(x + d[0], F + 13, zz + d[1], S("waxed_copper_trapdoor", facing=FACINGS[[(0, -1), (1, 0), (0, 1), (-1, 0)].index(d)], half="top", open=True, powered=False, waterlogged=False))


# ---- paths ----------------------------------------------------------------------------------------------------------

def path(z, points, width, inlay, lamp_every=7, dashed=True, glow=None):
    half = width / 2.0
    total = 0.0
    lamp_i = 0
    for (p0, p1) in zip(points, points[1:]):
        def paint(x, zz, side, along, base=total):
            if z.in_octagon(C[0], C[1], 23, x, zz, cut=14):
                return
            here = z.get(x, G, zz)
            if any(k in here for k in ("deepslate", "blackstone", "copper", "terracotta", "nether", "purpur", "shroomlight", "froglight")) \
                    and "grass" not in here and abs(side) > half - 1.0:
                return
            for y in range(F, F + 4):
                st = z.get(x, y, zz)
                if st == "minecraft:air" or any(k in st for k in ("grass", "fern", "bluet", "valley", "azalea", "leaves")):
                    z.set(x, y, zz, "air")
            if abs(side) > half - 1.0:
                z.set(x, G, zz, "pave_border")
            elif dashed and abs(side) < 0.5 and int(base + along) % 3 != 2:
                z.set(x, G, zz, glow if glow and int(base + along) % 9 == 0 else inlay)
            else:
                z.set(x, G, zz, "pave")
        z.brush_line(p0, p1, width, paint)
        seg = math.dist(p0, p1)
        ux, uz = (p1[0] - p0[0]) / seg, (p1[1] - p0[1]) / seg
        s = 4.0
        while s < seg - 1:
            side = 1 if lamp_i % 2 == 0 else -1
            lx = p0[0] + ux * s - uz * (half + 0.8) * side
            lz = p0[1] + uz * s + ux * (half + 0.8) * side
            ix, iz = int(math.floor(lx)), int(math.floor(lz))
            if not z.in_octagon(C[0], C[1], 24, ix, iz, cut=15) and z.get(ix, F, iz) == "minecraft:air":
                z.lantern_post(ix, F, iz, h=4, arm=None)
            lamp_i += 1
            s += lamp_every
        total += seg


def paths(z):
    hub_r = 22.0
    routes = {
        "arrivals": [polar(180, hub_r), (60.5, 88.5)],
        "market": [polar(108, hub_r), (86.5, 70.5), (90.5, 70.5)],
        "hangar": [polar(36, hub_r), (79.5, 39.5), (79.5, 35.5)],
        "events": [polar(324, hub_r), (41.5, 39.5), (41.5, 35.5)],
        "simulator": [polar(252, hub_r), (33.5, 70.5), (30.5, 70.5)],
    }
    for name, pts in routes.items():
        path(z, pts, 5, ACCENTS[name]["inlay"], glow=ACCENTS[name]["light"])
    path(z, [(53.5, 91.5), (36.5, 73.5)], 3, ACCENTS["simulator"]["inlay"], lamp_every=6)
    path(z, [(67.5, 91.5), (85.5, 74.5)], 3, ACCENTS["market"]["inlay"], lamp_every=6)


def planters(z):
    cx, cz = C
    for x in range(cx - 27, cx + 28):
        for zz in range(cz - 27, cz + 28):
            inside = z.in_octagon(cx, cz, 26, x, zz, cut=16)
            inner = z.in_octagon(cx, cz, 24, x, zz, cut=15)
            if inside and not inner:
                ang = (math.degrees(math.atan2(x + 0.5 - cx, -(zz + 0.5 - cz))) + 360) % 360
                near = min(min(abs(ang - t), 360 - abs(ang - t)) for t in BRANCHES.values())
                if near < 13:
                    continue
                ring = z.in_octagon(cx, cz, 25, x, zz, cut=16) and not z.in_octagon(cx, cz, 24, x, zz, cut=15)
                z.set(x, F, zz, "planter" if not ring else "moss_block")
                if ring:
                    r = hash3(z.seed + 1, x, 0, zz)
                    z.set(x, F + 1, zz, "azalea" if r < 0.18 else "flowering_azalea" if r < 0.25 else "short_grass" if r < 0.7 else "air")
    for k, a in enumerate((72, 144, 216, 288, 0)):
        x, zz = polar(a, 25.5)
        if any(min(abs(a - t), 360 - abs(a - t)) < 14 for t in BRANCHES.values()):
            continue
        z.tree(int(x), F + 1, int(zz), "dark_oak" if k % 2 else "spruce", 7, 3)


def natural(z, x, zz, radius):
    for dx in range(-radius, radius + 1):
        for dz in range(-radius, radius + 1):
            y = ground_y(z, x + dx, zz + dz)
            below = z.get(x + dx, y - 1, zz + dz)
            if y > F + 3 or not any(k in below for k in ("grass_block", "moss_block", "podzol", "coarse_dirt")):
                return False
    return True


def trees(z):
    """Groves, not a scatter: a few clusters of mixed trees and azalea bushes, mostly toward the outline so the station
    reads as cut into a wood. Nothing within 4 blocks of a build."""
    spots = sorted((p for p, d in z.edge.items() if 4 <= d <= 16), key=lambda p: hash3(z.seed + 21, p[0], 0, p[1]))
    groves, trunks = [], []
    for gx, gz in spots:
        if len(groves) >= 8:
            break
        if any(math.dist((gx, gz), q) < 24 for q in groves) or not natural(z, gx, gz, 4):
            continue
        groves.append((gx, gz))
        count = 3 + int(hash3(z.seed + 22, gx, 0, gz) * 4)
        for k in range(count * 3):
            if count == 0:
                break
            a = hash3(z.seed + 23, gx, k, gz) * 2 * math.pi
            d = 1.5 + hash3(z.seed + 24, gx, k, gz) * 6
            x, zz = int(round(gx + math.cos(a) * d)), int(round(gz + math.sin(a) * d))
            if any(math.dist((x, zz), t) < 4 for t in trunks) or not natural(z, x, zz, 3):
                continue
            trunks.append((x, zz))
            count -= 1
            spruce = hash3(z.seed + 25, x, 0, zz) < 0.35
            h = (7 + int(hash3(z.seed + 26, x, 0, zz) * 4)) if spruce else (5 + int(hash3(z.seed + 26, x, 0, zz) * 3))
            z.tree(x, ground_y(z, x, zz), zz, "spruce" if spruce else "dark_oak", h, 2 if spruce else 3)
        for k in range(4):
            a = hash3(z.seed + 27, gx, k, gz) * 2 * math.pi
            x, zz = int(round(gx + math.cos(a) * 8)), int(round(gz + math.sin(a) * 8))
            if natural(z, x, zz, 1):
                bush(z, x, ground_y(z, x, zz), zz)


def bush(z, x, y, zz):
    leaves = S("azalea_leaves", persistent=True, distance=1, waterlogged=False)
    flowering = S("flowering_azalea_leaves", persistent=True, distance=1, waterlogged=False)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            for dy in range(0, 2):
                if math.sqrt(dx * dx + dz * dz + (dy * 1.8) ** 2) + hash3(z.seed + 28, x + dx, dy, zz + dz) * 0.7 < 2.1 \
                        and z.is_air(x + dx, y + dy, zz + dz):
                    z.set(x + dx, y + dy, zz + dz, flowering if hash3(z.seed + 29, x + dx, dy, zz + dz) < 0.3 else leaves)


def boulder(z, x, y, zz):
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            for dy in range(-1, 2):
                d = math.sqrt(dx * dx + dz * dz + (dy * 1.6) ** 2) + hash3(z.seed + 26, x + dx, y + dy, zz + dz) * 0.8
                if d < 2.2:
                    r = hash3(z.seed + 27, x + dx, y + dy, zz + dz)
                    z.set(x + dx, y + dy, zz + dz, "tuff" if r < 0.5 else "cobbled_deepslate" if r < 0.8 else "mossy_cobblestone")


def secret(z):
    """Off-path easter egg: a fallen probe half sunk in the grass, a hatch beside it, a lit bunker below."""
    x0, z0 = 106, 18
    with z.module("secret"):
        for dx in range(-3, 4):
            for dz in range(-2, 3):
                if math.hypot(dx, dz * 1.4) <= 3.2:
                    z.set(x0 + dx, G, z0 + dz, "coarse_dirt" if hash3(z.seed, dx, 9, dz) < 0.6 else "gravel")
                    z.set(x0 + dx, F, z0 + dz, "air")
        for dx in range(-2, 3):
            for dy in range(0, 3):
                if math.hypot(dx, dy - 1) <= 1.6:
                    z.set(x0 + dx + dy, F - 1 + dy, z0, "smooth_basalt" if (dx + dy) % 2 else "waxed_exposed_cut_copper")
        z.set(x0 + 3, F + 2, z0, "lightning_rod[facing=east,powered=false,waterlogged=false]")
        z.set(x0 - 2, F + 1, z0 + 1, "lantern[hanging=false,waterlogged=false]")
        z.set(x0 - 2, F, z0 + 1, "cobbled_deepslate")
        for y in range(0, G):
            for dx in range(-2, 3):
                for dz in range(-5, -1):
                    edge = abs(dx) == 2 or dz in (-5, -2)
                    z.set(x0 + dx, y, z0 + dz, "tuff_bricks" if edge or y == 0 else "air")
        for y in range(1, G + 1):
            z.set(x0, y, z0 - 2, S("ladder", facing="north", waterlogged=False))
        z.set(x0, G, z0 - 2, S("waxed_copper_trapdoor", facing="south", half="top", open=False, powered=False, waterlogged=False))
        z.set(x0 - 1, 1, z0 - 4, S("chest", facing="east", type="single", waterlogged=False))
        z.set(x0 + 1, 2, z0 - 4, "lantern[hanging=true,waterlogged=false]")
        z.set(x0 + 1, 1, z0 - 4, "air")
        z.sign(x0, 2, z0 - 4, "south", [("zone.arffornia.station.secret_1", "Probe AR-0"), ("zone.arffornia.station.secret_2", "You found it")])
        z.slot("secret", x0, 1, z0 - 3, "north")


def garden_lamp(z, p):
    """Hidden light (B10): a shroomlight sunk in the ground under a moss carpet, inside a small moss patch."""
    x, y, zz = p
    below = z.get(x, y - 1, zz)
    if "slab" in below or "stairs" in below:
        z.set(x, y, zz, "lantern[hanging=false,waterlogged=false]")
        return
    if any(k in below for k in ("grass_block", "moss_block", "podzol", "coarse_dirt", "dirt")):
        z.set(x, y - 1, zz, "shroomlight")
        z.set(x, y, zz, "moss_carpet")
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if (dx or dz) and hash3(z.seed + 9, x + dx, y, zz + dz) < 0.55 and z.is_air(x + dx, y, zz + dz) \
                        and "grass_block" in z.get(x + dx, y - 1, zz + dz):
                    z.set(x + dx, y, zz + dz, "moss_carpet")
        return
    z.set(x, y, zz, "lantern[hanging=false,waterlogged=false]")


def clear_around_cameras(z):
    """Plants in front of a camera hide the shot; a person taking the photo would step past them."""
    for cam in z.cameras:
        ex, ey, ez = cam["eye"]
        for x in range(int(ex) - 3, int(ex) + 4):
            for zz in range(int(ez) - 3, int(ez) + 4):
                for y in range(int(ey) - 2, int(ey) + 1):
                    state = z.get(x, y, zz)
                    if any(k in state for k in ("short_grass", "fern", "bluet", "valley", "azalea")) and "leaves" not in state:
                        z.set(x, y, zz, "air")


def build():
    z = Zone("station", SIZE, seed=2026, palette=palette(2026), ground=F)
    terrain(z)
    hub(z)
    planters(z)
    tether(z)
    arrivals(z)
    simulator(z)
    market(z)
    hangar(z)
    events(z)
    paths(z)
    trails(z)
    outcrops(z)
    trees(z)
    secret(z)
    scatter_plants(z)
    z.meta = {"anchor": [C[0], F, C[1]], "blend": 10, "spawn_slot": "spawn"}
    z.camera("aerial_34", (128, 80, 150), (60, 10, 55))
    z.camera("aerial_34_night", (128, 80, 150), (60, 10, 55), time=18000)
    z.camera("top_down", (60.5, 125, 100.5), (60.5, 0, 58.5))
    z.camera("capsule_arrivals", (60.5, F + 1.62, 114.5), (TRACK[0] + 0.5, F + 55, TRACK[1] + 0.5))
    z.camera("capsule_aerial", (165.5, 75, 190.5), (60.5, 118, 60.5))
    clear_around_cameras(z)
    z.camera("skyline", (60.5, 14, 200), (60.5, 110, 60.5))
    z.camera("skyline_night", (60.5, 14, 200), (60.5, 110, 60.5), time=18000)
    z.camera("summit", (84.5, TETHER_TOP + 6, 84.5), (60.5, TETHER_TOP + 4, 60.5))
    z.camera("summit_night", (84.5, TETHER_TOP + 6, 84.5), (60.5, TETHER_TOP + 4, 60.5), time=18000)
    z.camera("end_arrivals_night", (60.5, F + 1.62, 106.5), (60.5, F + 30, 60.5), time=18000)
    z.camera("edge_southwest", (-6.5, F + 14, 130.5), (24.5, F, 98.5))
    z.camera("edge_northeast", (128.5, F + 14, -10.5), (98.5, F, 22.5))
    return z, garden_lamp
