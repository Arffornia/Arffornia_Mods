package fr.thegostsniperfr.arffornia.zone;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A zone built by {@code tools/build} ({@code data/<ns>/arffornia_zone/<zone>.json}): its size, the anchor an admin
 * points at (the centre of the zone at walking level), the structure tiles that make it, the spawn point, named slots
 * (guide spot, tutorial gate, stall signs, crates), preview cameras and, for a zone that sits in the landscape, its
 * footprint and ground ({@link Ground}). Positions are relative to the zone's origin.
 */
public record ZoneManifest(String zone, Vec3i size, BlockPos anchor, Slot spawn, List<Tile> tiles,
                           Map<String, List<Slot>> slots, List<Camera> cameras, String entityTag, Optional<Ground> ground,
                           Optional<Tether> tether) {
    /** Vanilla structure blocks save at most 48 blocks per axis; tiles stay within it so any tool can read them. */
    public static final int MAX_TILE = 48;
    public static final String FOLDER = "arffornia_zone";
    public static final int MAX_BLEND = 16;

    public record Tile(ResourceLocation id, BlockPos offset) {
    }

    public record Slot(BlockPos pos, float yaw) {
    }

    public record Camera(String name, Vec3 eye, Vec3 target, OptionalLong time) {
    }

    /**
     * The zone's footprint and its ground top per column ({@code surface[z][x]}, relative to the origin,
     * {@link GroundPlan#OUTSIDE} off the footprint), and how many columns of terrain around it are graded to meet it.
     */
    public record Ground(int blend, int[][] surface) {
        public boolean footprint(int x, int z) {
            return surface[z][x] != GroundPlan.OUTSIDE;
        }
    }

    /**
     * The line a milestone capsule climbs, relative to the anchor: the tether's centre for range checks, the track it
     * rides, the capsule's bottom at launch and at the summit, and the tether's block radius from each height up.
     */
    public record Tether(double axisX, double axisZ, double trackX, double trackZ, double base, double summit,
                         List<Section> sections) {
        public record Section(double fromY, int radius) {
        }

        public List<Section> sections(BlockPos anchorInWorld) {
            return sections.stream().map(s -> new Section(anchorInWorld.getY() + s.fromY(), s.radius())).toList();
        }

        public Vec3 axis(BlockPos anchorInWorld) {
            return new Vec3(anchorInWorld.getX() + axisX, anchorInWorld.getY() + base, anchorInWorld.getZ() + axisZ);
        }

        public Vec3 launch(BlockPos anchorInWorld) {
            return new Vec3(anchorInWorld.getX() + trackX, anchorInWorld.getY() + base, anchorInWorld.getZ() + trackZ);
        }

        public double summitY(BlockPos anchorInWorld) {
            return anchorInWorld.getY() + summit;
        }
    }

    public BlockPos origin(BlockPos anchorInWorld) {
        return anchorInWorld.subtract(anchor);
    }

    /**
     * The blocks the zone owns once placed from {@code origin}: its footprint columns (the whole size without a ground)
     * widened by the blend ring, from {@code blend} blocks under the origin up to the top of the zone.
     */
    public BoundingBox protectedBox(BlockPos origin) {
        int minX = 0, minZ = 0, maxX = size.getX() - 1, maxZ = size.getZ() - 1, blend = 0;
        if (ground.isPresent()) {
            Ground g = ground.get();
            blend = g.blend();
            minX = size.getX();
            minZ = size.getZ();
            maxX = -1;
            maxZ = -1;
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    if (g.footprint(x, z)) {
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minZ = Math.min(minZ, z);
                        maxZ = Math.max(maxZ, z);
                    }
                }
            }
            if (maxX < 0) {
                throw new IllegalStateException("Zone " + zone + " has a ground with no footprint");
            }
        }
        return new BoundingBox(origin.getX() + minX - blend, origin.getY() - blend, origin.getZ() + minZ - blend,
                origin.getX() + maxX + blend, origin.getY() + size.getY() - 1, origin.getZ() + maxZ + blend);
    }

    public static ResourceLocation file(ResourceLocation zone) {
        return zone.withPath(path -> FOLDER + "/" + path + ".json");
    }

    public static ZoneManifest parse(JsonObject json) {
        Vec3i size = vec3i(json.getAsJsonArray("size"));
        List<Tile> tiles = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("tiles")) {
            JsonObject tile = element.getAsJsonObject();
            BlockPos offset = pos(tile.getAsJsonArray("offset"));
            if (offset.getX() % MAX_TILE != 0 || offset.getY() % MAX_TILE != 0 || offset.getZ() % MAX_TILE != 0) {
                throw new IllegalArgumentException("Tile " + tile.get("id") + " is not on the " + MAX_TILE + "-block grid");
            }
            tiles.add(new Tile(ResourceLocation.parse(tile.get("id").getAsString()), offset));
        }
        Map<String, List<Slot>> slots = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("slots").entrySet()) {
            List<Slot> list = new ArrayList<>();
            for (JsonElement element : entry.getValue().getAsJsonArray()) {
                list.add(slot(element.getAsJsonObject()));
            }
            slots.put(entry.getKey(), List.copyOf(list));
        }
        List<Camera> cameras = new ArrayList<>();
        if (json.has("cameras")) {
            for (JsonElement element : json.getAsJsonArray("cameras")) {
                JsonObject camera = element.getAsJsonObject();
                cameras.add(new Camera(camera.get("name").getAsString(), vec3(camera.getAsJsonArray("eye")),
                        vec3(camera.getAsJsonArray("target")),
                        camera.has("time") ? OptionalLong.of(camera.get("time").getAsLong()) : OptionalLong.empty()));
            }
        }
        BlockPos anchor = pos(json.getAsJsonArray("anchor"));
        Slot spawn = slot(json.getAsJsonObject("spawn"));
        if (!inside(size, anchor) || !inside(size, spawn.pos())) {
            throw new IllegalArgumentException("Anchor or spawn outside the zone");
        }
        Optional<Ground> ground = json.has("terrain") ? Optional.of(ground(json.getAsJsonObject("terrain"), size)) : Optional.empty();
        Optional<Tether> tether = json.has("tether") ? Optional.of(tether(json.getAsJsonObject("tether"))) : Optional.empty();
        return new ZoneManifest(json.get("zone").getAsString(), size, anchor, spawn, List.copyOf(tiles), slots,
                List.copyOf(cameras), json.get("entity_tag").getAsString(), ground, tether);
    }

    private static Tether tether(JsonObject json) {
        JsonArray axis = json.getAsJsonArray("axis");
        JsonArray track = json.getAsJsonArray("track");
        List<Tether.Section> sections = new ArrayList<>();
        if (json.has("sections")) {
            for (var element : json.getAsJsonArray("sections")) {
                JsonArray section = element.getAsJsonArray();
                sections.add(new Tether.Section(section.get(0).getAsDouble(), section.get(1).getAsInt()));
            }
        }
        Tether tether = new Tether(axis.get(0).getAsDouble(), axis.get(1).getAsDouble(), track.get(0).getAsDouble(),
                track.get(1).getAsDouble(), json.get("base").getAsDouble(), json.get("summit").getAsDouble(), List.copyOf(sections));
        if (tether.summit() <= tether.base()) {
            throw new IllegalArgumentException("Tether summit " + tether.summit() + " is not above its base " + tether.base());
        }
        return tether;
    }

    private static Ground ground(JsonObject json, Vec3i size) {
        int blend = json.get("blend").getAsInt();
        if (blend < 0 || blend > MAX_BLEND) {
            throw new IllegalArgumentException("Blend ring of " + blend + " columns, at most " + MAX_BLEND);
        }
        JsonArray rows = json.getAsJsonArray("surface");
        if (rows.size() != size.getZ()) {
            throw new IllegalArgumentException("Surface has " + rows.size() + " rows for a zone " + size.getZ() + " deep");
        }
        int[][] surface = new int[size.getZ()][size.getX()];
        for (int z = 0; z < size.getZ(); z++) {
            String row = rows.get(z).getAsString();
            if (row.length() != size.getX()) {
                throw new IllegalArgumentException("Surface row " + z + " has " + row.length() + " columns");
            }
            for (int x = 0; x < size.getX(); x++) {
                char c = row.charAt(x);
                if (c != '.' && (c < '0' || c - '0' >= size.getY())) {
                    throw new IllegalArgumentException("Surface row " + z + " has an invalid height '" + c + "'");
                }
                surface[z][x] = c == '.' ? GroundPlan.OUTSIDE : c - '0';
            }
        }
        return new Ground(blend, surface);
    }

    private static boolean inside(Vec3i size, BlockPos pos) {
        return pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0
                && pos.getX() < size.getX() && pos.getY() < size.getY() && pos.getZ() < size.getZ();
    }

    private static Slot slot(JsonObject json) {
        return new Slot(pos(json.getAsJsonArray("pos")), json.has("yaw") ? json.get("yaw").getAsFloat() : 0f);
    }

    private static Vec3i vec3i(JsonArray array) {
        return new Vec3i(array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt());
    }

    private static BlockPos pos(JsonArray array) {
        return new BlockPos(vec3i(array));
    }

    private static Vec3 vec3(JsonArray array) {
        return new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
    }
}
