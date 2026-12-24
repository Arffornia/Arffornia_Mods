"""Small DSL to design a Minecraft zone in code: palette roles, primitives, modules with offsets and rotation.

Coordinates are (x, y, z) block positions, x east, y up, z south. Inside `zone.at(origin, rot)` they are local:
a module is drawn facing north (its entrance on the -z side) and `rot` turns it clockwise in quarter turns.
"""
import contextlib
import json
import math

FACINGS = ["north", "east", "south", "west"]
DIRS = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}

# Family of shapes per full block: (stairs, slab, wall). None when vanilla has no such shape.
FAMILIES = {
    "deepslate_bricks": ("deepslate_brick_stairs", "deepslate_brick_slab", "deepslate_brick_wall"),
    "cracked_deepslate_bricks": ("deepslate_brick_stairs", "deepslate_brick_slab", "deepslate_brick_wall"),
    "deepslate_tiles": ("deepslate_tile_stairs", "deepslate_tile_slab", "deepslate_tile_wall"),
    "cracked_deepslate_tiles": ("deepslate_tile_stairs", "deepslate_tile_slab", "deepslate_tile_wall"),
    "polished_deepslate": ("polished_deepslate_stairs", "polished_deepslate_slab", "polished_deepslate_wall"),
    "cobbled_deepslate": ("cobbled_deepslate_stairs", "cobbled_deepslate_slab", "cobbled_deepslate_wall"),
    "chiseled_deepslate": ("polished_deepslate_stairs", "polished_deepslate_slab", "polished_deepslate_wall"),
    "blackstone": ("blackstone_stairs", "blackstone_slab", "blackstone_wall"),
    "polished_blackstone": ("polished_blackstone_stairs", "polished_blackstone_slab", "polished_blackstone_wall"),
    "polished_blackstone_bricks": ("polished_blackstone_brick_stairs", "polished_blackstone_brick_slab", "polished_blackstone_brick_wall"),
    "cracked_polished_blackstone_bricks": ("polished_blackstone_brick_stairs", "polished_blackstone_brick_slab", "polished_blackstone_brick_wall"),
    "chiseled_polished_blackstone": ("polished_blackstone_stairs", "polished_blackstone_slab", "polished_blackstone_wall"),
    "gilded_blackstone": ("blackstone_stairs", "blackstone_slab", "blackstone_wall"),
    "tuff": ("tuff_stairs", "tuff_slab", "tuff_wall"),
    "polished_tuff": ("polished_tuff_stairs", "polished_tuff_slab", "polished_tuff_wall"),
    "tuff_bricks": ("tuff_brick_stairs", "tuff_brick_slab", "tuff_brick_wall"),
    "chiseled_tuff_bricks": ("tuff_brick_stairs", "tuff_brick_slab", "tuff_brick_wall"),
    "waxed_cut_copper": ("waxed_cut_copper_stairs", "waxed_cut_copper_slab", None),
    "waxed_copper_block": ("waxed_cut_copper_stairs", "waxed_cut_copper_slab", None),
    "waxed_exposed_cut_copper": ("waxed_exposed_cut_copper_stairs", "waxed_exposed_cut_copper_slab", None),
    "waxed_exposed_copper": ("waxed_exposed_cut_copper_stairs", "waxed_exposed_cut_copper_slab", None),
    "waxed_oxidized_cut_copper": ("waxed_oxidized_cut_copper_stairs", "waxed_oxidized_cut_copper_slab", None),
    "dark_oak_planks": ("dark_oak_stairs", "dark_oak_slab", "dark_oak_fence"),
    "spruce_planks": ("spruce_stairs", "spruce_slab", "spruce_fence"),
    "stone_bricks": ("stone_brick_stairs", "stone_brick_slab", "stone_brick_wall"),
    "mossy_cobblestone": ("mossy_cobblestone_stairs", "mossy_cobblestone_slab", "mossy_cobblestone_wall"),
    "smooth_stone": (None, "smooth_stone_slab", None),
    "mud_bricks": ("mud_brick_stairs", "mud_brick_slab", "mud_brick_wall"),
    "smooth_basalt": ("polished_deepslate_stairs", "polished_deepslate_slab", "polished_deepslate_wall"),
    "polished_basalt": ("polished_blackstone_stairs", "polished_blackstone_slab", "polished_blackstone_wall"),
}


def ns(name):
    return name if ":" in name else "minecraft:" + name


def S(name, **props):
    name = ns(name)
    if not props:
        return name
    parts = []
    for k, v in sorted(props.items()):
        if isinstance(v, bool):
            v = "true" if v else "false"
        parts.append(f"{k}={v}")
    return f"{name}[{','.join(parts)}]"


def parse(state):
    if "[" not in state:
        return ns(state), {}
    name, rest = state.split("[", 1)
    props = dict(p.split("=", 1) for p in rest.rstrip("]").split(",") if p)
    return ns(name), props


def base_name(state):
    return parse(state)[0].split(":", 1)[1]


def rotate_state(state, rot):
    rot %= 4
    if rot == 0 or "[" not in state:
        return state
    name, props = parse(state)
    out = {}
    for k, v in props.items():
        if k == "facing" and v in FACINGS:
            v = FACINGS[(FACINGS.index(v) + rot) % 4]
        elif k == "axis" and rot % 2 == 1 and v in ("x", "z"):
            v = "z" if v == "x" else "x"
        elif k == "rotation":
            v = str((int(v) + 4 * rot) % 16)
        if k in FACINGS:
            k = FACINGS[(FACINGS.index(k) + rot) % 4]
        out[k] = v
    return S(name, **out)


def hash3(seed, x, y, z):
    h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ (seed * 2654435761)
    h &= 0xFFFFFFFF
    h ^= h >> 16
    h = (h * 0x45D9F3B) & 0xFFFFFFFF
    h ^= h >> 16
    h = (h * 0x45D9F3B) & 0xFFFFFFFF
    h ^= h >> 16
    return h / 0xFFFFFFFF


def value_noise(seed, x, z, scale):
    """Smooth 2D noise in [0, 1], for terrain patches."""
    fx, fz = x / scale, z / scale
    x0, z0 = math.floor(fx), math.floor(fz)
    tx, tz = fx - x0, fz - z0
    tx, tz = tx * tx * (3 - 2 * tx), tz * tz * (3 - 2 * tz)
    a = hash3(seed, x0, 0, z0)
    b = hash3(seed, x0 + 1, 0, z0)
    c = hash3(seed, x0, 0, z0 + 1)
    d = hash3(seed, x0 + 1, 0, z0 + 1)
    return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz


class Grad:
    """A role whose mix changes with height: stops[i] is used for t in [i/n, (i+1)/n)."""

    def __init__(self, *stops):
        self.stops = stops


class Palette:
    def __init__(self, seed, **roles):
        self.seed = seed
        self.roles = roles

    def __contains__(self, role):
        return role in self.roles

    def pick(self, role, x, y, z, t=0.5):
        spec = self.roles[role]
        if isinstance(spec, Grad):
            spec = spec.stops[min(len(spec.stops) - 1, max(0, int(t * len(spec.stops))))]
        return self._weighted(spec, x, y, z)

    def _weighted(self, spec, x, y, z):
        if isinstance(spec, str):
            return ns(spec)
        total = sum(w for _, w in spec)
        r = hash3(self.seed, x, y, z) * total
        for block, w in spec:
            r -= w
            if r <= 0:
                return ns(block)
        return ns(spec[-1][0])


class Zone:
    def __init__(self, name, size, seed, palette, ground=4):
        self.name = name
        self.size = size
        self.seed = seed
        self.pal = palette
        self.ground = ground
        self.blocks = {}
        self.block_nbt = {}
        self.entities = []
        self.slots = {}
        self.cameras = []
        self.branches = []
        self.landmarks = []
        self.tether_line = None
        self.modules = {}
        self.meta = {}
        self.surface = {}
        self._tf = [((0, 0, 0), 0)]
        self._open_modules = []

    # ---- transforms ----------------------------------------------------------------------------------------------

    @contextlib.contextmanager
    def at(self, origin, rot=0):
        self._tf.append((tuple(origin), rot % 4))
        try:
            yield self
        finally:
            self._tf.pop()

    @contextlib.contextmanager
    def module(self, name, origin=(0, 0, 0), rot=0):
        self.modules.setdefault(name, [None, None])
        self._open_modules.append(name)
        with self.at(origin, rot):
            try:
                yield self
            finally:
                self._open_modules.pop()

    def rot(self):
        return sum(r for _, r in self._tf) % 4

    def world(self, x, y, z):
        for (ox, oy, oz), r in reversed(self._tf):
            for _ in range(r):
                x, z = -z, x
            x, y, z = x + ox, y + oy, z + oz
        return x, y, z

    def world_f(self, x, y, z):
        """World position of a point (not a block): block centres stay centres under rotation."""
        cx, cy, cz = x - 0.5, y, z - 0.5
        for (ox, oy, oz), r in reversed(self._tf):
            for _ in range(r):
                cx, cz = -cz, cx
            cx, cy, cz = cx + ox, cy + oy, cz + oz
        return cx + 0.5, cy, cz + 0.5

    def world_dir(self, facing):
        return FACINGS[(FACINGS.index(facing) + self.rot()) % 4]

    def yaw_of(self, facing):
        return {"south": 0.0, "west": 90.0, "north": 180.0, "east": -90.0}[self.world_dir(facing)]

    # ---- blocks ----------------------------------------------------------------------------------------------------

    def mat(self, spec, x, y, z, t=0.5):
        if spec in self.pal:
            wx, wy, wz = self.world(x, y, z)
            return self.pal.pick(spec, wx, wy, wz, t)
        return ns(spec) if "[" not in spec else spec

    def set(self, x, y, z, state, nbt=None, t=0.5):
        if state in self.pal:
            state = self.mat(state, x, y, z, t)
        wx, wy, wz = self.world(x, y, z)
        if not (0 <= wx < self.size[0] and 0 <= wy < self.size[1] and 0 <= wz < self.size[2]):
            return
        pos = (wx, wy, wz)
        self.blocks[pos] = rotate_state(state if "[" in state or ":" in state else ns(state), self.rot())
        if nbt is not None:
            self.block_nbt[pos] = nbt
        else:
            self.block_nbt.pop(pos, None)
        for name in self._open_modules:
            box = self.modules[name]
            box[0] = pos if box[0] is None else tuple(min(a, b) for a, b in zip(box[0], pos))
            box[1] = pos if box[1] is None else tuple(max(a, b) for a, b in zip(box[1], pos))

    def ground_at(self, x, z, y):
        """Marks column (x, z) as part of the footprint, its natural ground top at y; placement blends terrain to it."""
        wx, wy, wz = self.world(x, y, z)
        if 0 <= wx < self.size[0] and 0 <= wz < self.size[2]:
            self.surface[(wx, wz)] = wy

    def get(self, x, y, z):
        return self.blocks.get(self.world(x, y, z), "minecraft:air")

    def is_air(self, x, y, z):
        return self.get(x, y, z) == "minecraft:air"

    def fill(self, x0, y0, z0, x1, y1, z1, spec, hollow=False, only_air=False):
        xa, xb = sorted((x0, x1))
        ya, yb = sorted((y0, y1))
        za, zb = sorted((z0, z1))
        for x in range(xa, xb + 1):
            for y in range(ya, yb + 1):
                t = (y - ya) / max(1, yb - ya)
                for z in range(za, zb + 1):
                    if hollow and xa < x < xb and za < z < zb and ya < y < yb:
                        continue
                    if only_air and not self.is_air(x, y, z):
                        continue
                    self.set(x, y, z, spec, t=t)

    def clear(self, x0, y0, z0, x1, y1, z1):
        self.fill(x0, y0, z0, x1, y1, z1, "air")

    def shape(self, spec, kind, x, y, z, **props):
        """A stairs, slab or wall of the family of the block `spec` picks at this position."""
        block = base_name(self.mat(spec, x, y, z))
        family = FAMILIES.get(block)
        index = {"stairs": 0, "slab": 1, "wall": 2}[kind]
        if family is None or family[index] is None:
            family = FAMILIES["polished_deepslate"]
        return S(family[index], **props)

    def stairs(self, x, y, z, spec, facing, half="bottom"):
        self.set(x, y, z, self.shape(spec, "stairs", x, y, z, facing=facing, half=half, shape="straight", waterlogged=False))

    def slab(self, x, y, z, spec, kind="bottom"):
        self.set(x, y, z, self.shape(spec, "slab", x, y, z, type=kind, waterlogged=False))

    def post(self, x, y, z, spec):
        self.set(x, y, z, self.shape(spec, "wall", x, y, z))

    # ---- primitives ------------------------------------------------------------------------------------------------

    def pillar(self, x, z, y0, h, body, base=None, cap=None):
        for y in range(y0, y0 + h):
            self.set(x, y, z, body, t=(y - y0) / max(1, h - 1))
        if base:
            self.set(x, y0, z, base)
        if cap:
            self.set(x, y0 + h - 1, z, cap)

    def wall(self, a, b, y0, h, body, frame=None, plinth=None, cornice=None, outward="north", bay=4,
             openings=(), windows=None, window_block="gray_stained_glass_pane"):
        """A straight wall from a to b ((x, z), same x or same z), with depth layers on its `outward` side.

        frame: pilasters every `bay` blocks standing 1 block out. plinth: a stairs course at the foot, 1 out.
        cornice: upside-down stairs at the top, 1 out. openings: (offset, width, height) doorways from a.
        windows: (height, sill_y, every) window strips set 1 block in, between pilasters.
        """
        (ax, az), (bx, bz) = a, b
        dx, dz = (1 if bx > ax else -1 if bx < ax else 0), (1 if bz > az else -1 if bz < az else 0)
        n = max(abs(bx - ax), abs(bz - az))
        ox, oz = DIRS[outward]
        for i in range(n + 1):
            x, z = ax + dx * i, az + dz * i
            is_frame = frame and (i % bay == 0 or i == n)
            door = next((o for o in openings if o[0] <= i < o[0] + o[1]), None)
            for y in range(y0, y0 + h):
                t = (y - y0) / max(1, h - 1)
                if door and y < y0 + door[2]:
                    self.set(x, y, z, "air")
                    continue
                if windows and not is_frame and windows[1] <= y - y0 < windows[1] + windows[0] and (i % windows[2] != 0):
                    self.set(x, y, z, window_block)
                    continue
                self.set(x, y, z, frame if is_frame else body, t=t)
            if is_frame and not door:
                for y in range(y0, y0 + h):
                    self.set(x + ox, y, z + oz, frame, t=(y - y0) / max(1, h - 1))
            if plinth and not door and not is_frame:
                self.stairs(x + ox, y0, z + oz, plinth, FACINGS[(FACINGS.index(outward) + 2) % 4])
            if cornice and not door:
                self.stairs(x + ox, y0 + h - 1, z + oz, cornice, FACINGS[(FACINGS.index(outward) + 2) % 4], "top")

    def arch(self, cx, cz, y0, half_width, rise, axis, body, depth=1):
        """A segmental arch opening along `axis` ('x' or 'z'): fills the spandrels above a curve."""
        for i in range(-half_width - 1, half_width + 2):
            r = abs(i) / (half_width + 0.5)
            top = y0 + int(round(rise * math.sqrt(max(0.0, 1 - r * r))))
            for d in range(depth):
                for y in range(top, y0 + rise + 1):
                    x, z = (cx + i, cz + d) if axis == "x" else (cx + d, cz + i)
                    self.set(x, y, z, body)

    def roof_gable(self, x0, z0, x1, z1, y, axis, spec, overhang=1, ridge=None, gable=None):
        """Pitched roof of stairs whose ridge runs along `axis`, overhanging the box (x0..x1, z0..z1) on every side."""
        xa, xb = sorted((x0, x1))
        za, zb = sorted((z0, z1))
        if axis == "z":
            lo, hi, ends = xa - overhang, xb + overhang, (za, zb)
            run = range(za - overhang, zb + overhang + 1)
        else:
            lo, hi, ends = za - overhang, zb + overhang, (xa, xb)
            run = range(xa - overhang, xb + overhang + 1)
        up = ("east", "west") if axis == "z" else ("south", "north")
        level = 0
        while lo + level <= hi - level:
            a, b = lo + level, hi - level
            for r in run:
                if a == b:
                    pos = (a, r) if axis == "z" else (r, a)
                    self.slab(pos[0], y + level, pos[1], ridge or spec)
                    continue
                for c, facing in ((a, up[0]), (b, up[1])):
                    pos = (c, r) if axis == "z" else (r, c)
                    self.stairs(pos[0], y + level, pos[1], spec, facing)
            if gable:
                for end in ends:
                    for c in range(a + 1, b):
                        pos = (c, end) if axis == "z" else (end, c)
                        self.set(pos[0], y + level, pos[1], gable)
            level += 1
        return y + level

    def roof_barrel(self, cx, z0, z1, y, radius, shell, skip=None):
        """Half-cylinder vault (a quonset) of `radius` around x=cx from z0 to z1, springing at y. Each column is
        filled down to its outer neighbour's height so the shell has no holes, and a one-block step gets a stair."""
        top = {dx: int(round(math.sqrt(max(0.0, (radius + 0.5) ** 2 - dx * dx)))) for dx in range(-radius, radius + 1)}
        for dx in range(-radius, radius + 1):
            outer = top.get(dx + (1 if dx > 0 else -1), -1) if dx != 0 else top[dx]
            lo = max(0, outer + 1) if dx != 0 else top[dx]
            for z in range(z0, z1 + 1):
                if skip and skip(dx, z):
                    continue
                for yy in range(min(lo, top[dx]), top[dx] + 1):
                    self.set(cx + dx, y + yy, z, shell, t=yy / max(1, radius))
                inner = top.get(dx - (1 if dx > 0 else -1), top[dx]) if dx != 0 else top[dx]
                if dx != 0 and inner > top[dx]:
                    self.stairs(cx + dx, y + top[dx] + 1, z, shell, "west" if dx > 0 else "east")
                elif dx == 0:
                    self.slab(cx, y + top[0] + 1, z, shell)
        return top

    def disc(self, cx, cz, y, r, spec, ring=None, ring_width=1):
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                d = math.hypot(x - cx, z - cz)
                if d <= r + 0.4:
                    self.set(x, y, z, ring if ring and d > r + 0.4 - ring_width else spec)

    def octagon(self, cx, cz, y, r, spec, cut=None, hollow=False):
        cut = cut if cut is not None else int(round(r * 0.6))
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                ax, az = abs(x - cx), abs(z - cz)
                if ax + az > r + (r - cut):
                    continue
                if hollow and ax < r and az < r and ax + az < 2 * r - cut:
                    continue
                self.set(x, y, z, spec)

    def in_octagon(self, cx, cz, r, x, z, cut=None):
        cut = cut if cut is not None else int(round(r * 0.6))
        ax, az = abs(x - cx), abs(z - cz)
        return ax <= r and az <= r and ax + az <= 2 * r - cut

    def brush_line(self, p0, p1, width, paint):
        """Calls paint(x, z, d_side, along) for every column within width/2 of the segment p0-p1 (world-free, local)."""
        (x0, z0), (x1, z1) = p0, p1
        length = math.hypot(x1 - x0, z1 - z0) or 1.0
        ux, uz = (x1 - x0) / length, (z1 - z0) / length
        half = width / 2.0
        xa, xb = int(math.floor(min(x0, x1) - half - 1)), int(math.ceil(max(x0, x1) + half + 1))
        za, zb = int(math.floor(min(z0, z1) - half - 1)), int(math.ceil(max(z0, z1) + half + 1))
        for x in range(xa, xb + 1):
            for z in range(za, zb + 1):
                px, pz = x + 0.5 - x0, z + 0.5 - z0
                along = px * ux + pz * uz
                if along < -half or along > length + half:
                    continue
                side = -px * uz + pz * ux
                if along < 0 or along > length:
                    side = math.hypot(px - ux * min(max(along, 0), length), pz - uz * min(max(along, 0), length))
                if abs(side) <= half:
                    paint(x, z, side, along)

    def lantern_post(self, x, y, z, h=4, body="polished_blackstone", arm=None, light="lantern"):
        """A lamp post: wall-block shaft, a cap, and a lantern on top or hanging from an arm (facing)."""
        self.set(x, y, z, "polished_blackstone_bricks")
        for i in range(1, h):
            self.post(x, y + i, z, body)
        if arm:
            ax, az = DIRS[arm]
            self.slab(x, y + h, z, body, "bottom")
            self.set(x + ax, y + h - 1, z + az, S("waxed_copper_trapdoor", facing=arm, half="top", open=False, powered=False, waterlogged=False))
            self.set(x + ax, y + h - 2, z + az, S(light, hanging=True, waterlogged=False))
        else:
            self.set(x, y + h, z, S(light, hanging=False, waterlogged=False))

    def tree(self, x, y, z, kind="dark_oak", height=6, radius=3):
        log = S(f"{kind}_log", axis="y")
        leaves = S(f"{kind}_leaves", persistent=True, distance=1, waterlogged=False)
        for i in range(height):
            self.set(x, y + i, z, log)
        for dy in range(-2, 3):
            r = radius - (1 if dy in (-2, 2) else 0)
            for dx in range(-r, r + 1):
                for dz in range(-r, r + 1):
                    d = math.sqrt(dx * dx + dz * dz + (dy * 1.3) ** 2)
                    if d > r + 0.3 or hash3(self.seed + 7, *self.world(x + dx, y + height + dy, z + dz)) < 0.12:
                        continue
                    if (dx, dz) == (0, 0) and dy < 1:
                        continue
                    if self.is_air(x + dx, y + height - 1 + dy, z + dz):
                        self.set(x + dx, y + height - 1 + dy, z + dz, leaves)

    # ---- annotations -----------------------------------------------------------------------------------------------

    def text(self, x, y, z, key, fallback, color="#FF8A1F", scale=3.0, billboard="vertical", facing="north", background=0xC0101014):
        wx, wy, wz = self.world_f(x + 0.5, y, z + 0.5)
        component = json.dumps({"translate": key, "fallback": fallback, "color": color, "bold": True})
        self.entities.append({
            "pos": (wx, wy, wz),
            "nbt": {
                "id": "minecraft:text_display",
                "text": component,
                "billboard": billboard,
                "yaw": self.yaw_of(facing),
                "scale": scale,
                "background": background,
                "tags": [f"arffornia_zone_{self.name}"],
            },
        })

    def item(self, x, y, z, item, components, scale=1.0, facing="north"):
        """An item floating still, flat towards `facing`."""
        wx, wy, wz = self.world_f(x + 0.5, y, z + 0.5)
        self.entities.append({
            "pos": (wx, wy, wz),
            "nbt": {"id": "minecraft:item_display", "item": item, "components": components, "billboard": "fixed",
                    "yaw": self.yaw_of(facing), "scale": scale, "tags": [f"arffornia_zone_{self.name}"]},
        })

    def sign(self, x, y, z, facing, lines, wall=True, wood="dark_oak"):
        state = S(f"{wood}_wall_sign", facing=facing, waterlogged=False) if wall else S(f"{wood}_sign", rotation=0, waterlogged=False)
        self.set(x, y, z, state, nbt={"kind": "sign", "lines": lines})

    def slot(self, kind, x, y, z, facing="north", **extra):
        wx, wy, wz = self.world(x, y, z)
        entry = {"pos": [wx, wy, wz], "yaw": self.yaw_of(facing)}
        entry.update(extra)
        self.slots.setdefault(kind, []).append(entry)
        return entry

    def tether(self, axis, track, base, summit, sections):
        """The line a milestone capsule climbs: the tether's centre (x, z) for range checks, the track column (x, z) the
        capsule rides, the capsule's bottom at launch and at the summit, and the tether's block radius from each height
        up (y, r) for the light wave hugging it, in zone coordinates."""
        ax, _, az = self.world_f(axis[0], 0, axis[1])
        tx, _, tz = self.world_f(track[0], 0, track[1])
        self.tether_line = {"axis": [ax, az], "track": [tx, tz], "base": base, "summit": summit,
                            "sections": [[y, r] for y, r in sections]}

    def camera(self, name, eye, target, time=None):
        self.cameras.append({"name": name, "eye": [round(v, 2) for v in self.world_f(*eye)],
                             "target": [round(v, 2) for v in self.world_f(*target)], **({"time": time} if time is not None else {})})
