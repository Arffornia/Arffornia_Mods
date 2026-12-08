"""Block-grid analysis shared by the generator (auto lighting) and check.py: light, spawnable surfaces, walking, sight.

The block model follows Java 1.21 rules closely enough to match the in-game audit: slabs and stairs hold light and only
their full faces stop it (a bottom slab's underside, a stair's back), like the game's shape-based light occlusion. Positions are (x, y, z) tuples; `blocks` maps them to
block state strings, absent means air.
"""
import heapq
import math
from collections import deque

EMISSION = {
    "lantern": 15, "soul_lantern": 10, "shroomlight": 15, "glowstone": 15, "sea_lantern": 15,
    "ochre_froglight": 15, "verdant_froglight": 15, "pearlescent_froglight": 15, "end_rod": 14,
    "torch": 14, "wall_torch": 14, "soul_torch": 10, "jack_o_lantern": 15, "beacon": 15, "conduit": 15,
    "lava": 15, "fire": 15, "magma_block": 3, "crying_obsidian": 10, "amethyst_cluster": 5,
}
COPPER_BULB = {"waxed_copper_bulb": 15, "copper_bulb": 15, "waxed_exposed_copper_bulb": 12, "exposed_copper_bulb": 12,
               "waxed_weathered_copper_bulb": 8, "waxed_oxidized_copper_bulb": 4}
HAZARDS = ("lava", "fire", "magma_block", "campfire", "soul_campfire", "cactus", "sweet_berry_bush", "wither_rose", "powder_snow")

_TRANSPARENT_PARTS = ("glass", "pane", "iron_bars", "chain", "lantern", "fence", "_wall", "trapdoor", "door", "sign",
                      "carpet", "button", "pressure_plate", "torch", "end_rod", "lightning_rod", "candle", "banner", "rail",
                      "ladder", "leaves", "grate", "scaffolding", "flower", "sapling", "vine", "short_grass", "tall_grass",
                      "fern", "dandelion", "poppy", "orchid", "allium", "azure_bluet", "tulip", "oxeye", "cornflower",
                      "lily_of_the_valley", "bush", "lilac", "peony", "rose_bush", "moss_carpet", "hanging_roots",
                      "glow_lichen", "sculk_vein", "pointed_dripstone", "amethyst_cluster", "frame", "pot", "flower_pot",
                      "azalea", "dead_bush", "sea_pickle", "kelp", "seagrass")
_FULL_OVERRIDES = ("sea_lantern", "glowstone", "shroomlight")
_AIR = ("air", "cave_air", "void_air", "structure_void", "light")
_PASSABLE_PARTS = ("carpet", "button", "pressure_plate", "torch", "sign", "banner", "rail", "flower", "sapling",
                   "vine", "short_grass", "tall_grass", "fern", "dandelion", "poppy", "orchid", "allium", "azure_bluet",
                   "tulip", "oxeye", "cornflower", "lily_of_the_valley", "rose_bush", "lilac", "peony", "dead_bush",
                   "glow_lichen", "hanging_roots", "pink_petals")
_NO_SPAWN_TOP = ("glass", "leaves", "trapdoor", "grate", "bedrock", "barrier", "ice", "scaffolding", "chorus_flower")
_PARTIAL = ("slab", "stairs", "chest", "anvil", "cauldron", "hopper", "campfire", "lectern", "bell", "composter",
            "brewing_stand", "enchanting_table", "grindstone", "stonecutter", "daylight", "_bed", "cake", "pot", "skull",
            "head", "candle", "end_rod", "lightning_rod", "chain", "lantern", "pointed_dripstone", "cluster", "_bud",
            "heavy_core", "conduit", "fence", "_wall", "pane", "iron_bars", "door", "sign", "carpet", "button",
            "pressure_plate", "torch", "rail", "ladder", "banner", "flower", "sapling", "grass", "fern", "bush",
            "snow", "dirt_path", "farmland", "lily_pad", "azalea", "frame")
_NOT_FLOOR = ("fence", "_wall", "pane", "iron_bars", "chain", "lantern", "end_rod", "lightning_rod", "leaves", "door")

_cache = {}
_faces = {}


def _name(state):
    return state.split("[", 1)[0].split(":", 1)[-1]


def _props(state):
    if "[" not in state:
        return {}
    return dict(p.split("=", 1) for p in state.split("[", 1)[1].rstrip("]").split(",") if p)


def full_faces(state):
    """Directions (dx, dy, dz) of the faces of a slab or stairs that fully cover the block side and so stop light."""
    hit = _faces.get(state)
    if hit is not None:
        return hit
    name = _name(state)
    props = _props(state)
    faces = ()
    if "slab" in name:
        faces = {"bottom": ((0, -1, 0),), "top": ((0, 1, 0),)}.get(props.get("type"), ())
    elif "stairs" in name:
        faces = ((0, 1, 0),) if props.get("half") == "top" else ((0, -1, 0),)
        if not props.get("shape", "straight").startswith("outer"):
            dx, dz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.get(props.get("facing"), (0, 0))
            if dx or dz:
                faces += ((dx, 0, dz),)
    _faces[state] = faces
    return faces


def blocks_sight(state):
    name = _name(state)
    return "slab" in name or "stairs" in name


def classify(state):
    """(transparent, passable, spawn_top, floor, emission) for a block state."""
    hit = _cache.get(state)
    if hit is not None:
        return hit
    name = _name(state)
    props = _props(state)
    if name in _AIR:
        result = (True, True, False, False, 0)
    else:
        transparent = any(p in name for p in _TRANSPARENT_PARTS) and name not in _FULL_OVERRIDES
        if name == "grass_block" or name.endswith("_block") and "glass" not in name:
            transparent = False if "grate" not in name else True
        passable = any(p in name for p in _PASSABLE_PARTS) and not name.endswith("_block") and "slab" not in name and "stairs" not in name
        if name.endswith("_carpet") or name == "moss_carpet":
            passable = True
        partial = any(p in name for p in _PARTIAL) and not name.endswith("_block") and name not in _FULL_OVERRIDES
        if "slab" in name:
            partial = props.get("type") == "bottom"
        if "stairs" in name:
            partial = props.get("half") == "bottom"
        spawn_top = not transparent and not partial and not passable and not any(p in name for p in _NO_SPAWN_TOP)
        if "slab" in name and props.get("type") in ("top", "double"):
            spawn_top = True
        if "stairs" in name and props.get("half") == "top":
            spawn_top = True
        floor = not passable and (name in _FULL_OVERRIDES or not any(p in name for p in _NOT_FLOOR))
        emission = EMISSION.get(name, 0)
        if name in COPPER_BULB and props.get("lit") == "true":
            emission = COPPER_BULB[name]
        if name in ("campfire", "soul_campfire") and props.get("lit") == "true":
            emission = 15
        if name in ("redstone_lamp",) and props.get("lit") == "true":
            emission = 15
        if "slab" in name or "stairs" in name:
            transparent = props.get("type") != "double"
        result = (transparent, passable, spawn_top, floor, emission)
    _cache[state] = result
    return result


class Grid:
    def __init__(self, blocks, size):
        self.blocks = blocks
        self.size = size

    def state(self, p):
        return self.blocks.get(p, "minecraft:air")

    def inside(self, p):
        return 0 <= p[0] < self.size[0] and 0 <= p[1] < self.size[1] and 0 <= p[2] < self.size[2]

    def transparent(self, p):
        return classify(self.state(p))[0]

    def passable(self, p):
        return classify(self.state(p))[1]

    def light_passes(self, p, q, d):
        """Light can go from p into its neighbour q = p + d."""
        if not self.transparent(q):
            return False
        if d in full_faces(self.state(p)):
            return False
        return (-d[0], -d[1], -d[2]) not in full_faces(self.state(q))


NEIGHBOURS = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))


def block_light(grid, sources=None):
    """Block light per transparent position, flooded from every emitter (BFS with decreasing levels)."""
    light = {}
    buckets = [[] for _ in range(16)]
    items = sources if sources is not None else [(p, classify(s)[4]) for p, s in grid.blocks.items() if classify(s)[4] > 0]
    for p, level in items:
        if level <= 0:
            continue
        if grid.transparent(p):
            if light.get(p, 0) < level:
                light[p] = level
                buckets[level].append(p)
        else:
            for d in NEIGHBOURS:
                q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                if grid.inside(q) and light.get(q, 0) < level - 1 and grid.light_passes(p, q, d):
                    light[q] = level - 1
                    buckets[level - 1].append(q)
    for level in range(15, 1, -1):
        for p in buckets[level]:
            if light.get(p, 0) != level:
                continue
            for d in NEIGHBOURS:
                q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                if grid.inside(q) and light.get(q, 0) < level - 1 and grid.light_passes(p, q, d):
                    light[q] = level - 1
                    buckets[level - 1].append(q)
    return light


def dark_spawn_surfaces(grid, light, y_min=0):
    """Positions where a monster could stand in the dark: complete top surface, two passable blocks above, block light 0."""
    risks = []
    for p, s in grid.blocks.items():
        if p[1] < y_min or not classify(s)[2]:
            continue
        a = (p[0], p[1] + 1, p[2])
        b = (p[0], p[1] + 2, p[2])
        if not grid.inside(a):
            continue
        if not grid.passable(a) or (grid.inside(b) and not grid.passable(b)):
            continue
        if light.get(a, 0) == 0:
            risks.append(a)
    return risks


def sky_access(grid, p):
    x, y, z = p
    for yy in range(y + 1, grid.size[1]):
        if not grid.transparent((x, yy, z)) or blocks_sight(grid.state((x, yy, z))):
            return False
    return True


def walkable(grid, p):
    below = (p[0], p[1] - 1, p[2])
    head = (p[0], p[1] + 1, p[2])
    if p[1] < 1 or not grid.inside(p):
        return False
    return classify(grid.state(below))[3] and grid.passable(p) and grid.passable(head)


def walk_distances(grid, start, max_cost=400.0, y_max=None):
    """Dijkstra over standing positions (8 directions, step up 1, drop up to 3). Returns {pos: blocks walked}."""
    dist = {start: 0.0}
    heap = [(0.0, start)]
    y_max = y_max if y_max is not None else grid.size[1] - 2
    while heap:
        d, p = heapq.heappop(heap)
        if d > dist.get(p, 1e9) or d > max_cost:
            continue
        x, y, z = p
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if dx == 0 and dz == 0:
                    continue
                for dy in (0, 1, -1, -2, -3):
                    q = (x + dx, y + dy, z + dz)
                    if q[1] > y_max or not walkable(grid, q):
                        continue
                    if dy == 1 and not grid.passable((x, y + 2, z)):
                        break
                    if dx and dz and not (walkable(grid, (x + dx, y + dy, z)) and walkable(grid, (x, y + dy, z + dz))):
                        break
                    nd = d + (1.4142 if dx and dz else 1.0) + (0.3 if dy else 0.0)
                    if nd < dist.get(q, 1e9):
                        dist[q] = nd
                        heapq.heappush(heap, (nd, q))
                    break
    return dist


def nearest_walk(dist, target, radius=2.5):
    best = None
    tx, ty, tz = target
    for (x, y, z), d in dist.items():
        if abs(y - ty) <= 2 and math.hypot(x - tx, z - tz) <= radius:
            if best is None or d < best:
                best = d
    return best


def first_hit(grid, a, b, step=0.25):
    """First opaque, non-glass cell on the segment a-b (points in block coordinates), or None."""
    ax, ay, az = a
    bx, by, bz = b
    n = max(1, int(math.dist(a, b) / step))
    start_cell = (math.floor(ax), math.floor(ay), math.floor(az))
    for i in range(1, n):
        t = i / n
        cell = (math.floor(ax + (bx - ax) * t), math.floor(ay + (by - ay) * t), math.floor(az + (bz - az) * t))
        if cell == start_cell or not grid.inside(cell):
            continue
        state = grid.state(cell)
        if not classify(state)[0] or "leaves" in _name(state) or blocks_sight(state):
            return cell
    return None


def line_of_sight(grid, a, b):
    hit = first_hit(grid, a, b)
    return hit is None or hit == (math.floor(b[0]), math.floor(b[1]), math.floor(b[2]))


def sees_landmark(grid, eye, point, radius):
    """True when the first thing the eye hits toward `point` is the landmark (a column of `radius` around it)."""
    hit = first_hit(grid, eye, point)
    return hit is None or math.hypot(hit[0] + 0.5 - point[0], hit[2] + 0.5 - point[2]) <= radius
