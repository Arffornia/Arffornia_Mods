package fr.thegostsniperfr.arffornia.scene;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.zone.ZoneManifest;
import fr.thegostsniperfr.arffornia.zone.ZonePlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Preview of a {@code tools/build} zone ({@code make spawn-preview}, scene {@code zone:<ns:zone>}): on a world with real
 * terrain, picks a site with some relief (no water, a temperate biome), places the zone there through the real
 * {@code /arffornia zone place ... setspawn} command, then shoots the manifest's cameras, lifting a camera outside the
 * footprint above the ground. Before the first shot it audits the footprint the way the game spawns monsters (zombie
 * placement rules, block light 0) and writes the result to {@code audit.txt}, a cross-check of {@code tools/build/check.py}.
 */
final class ZoneScene {
    private static final int SETTLE_TICKS = 100;
    private static final long DAY = 6000;
    private static final int SEARCH = 1536;
    private static final int SEARCH_STEP = 128;
    private static final int RELIEF = 12;

    private ZoneScene() {
    }

    static List<Shot> build(MinecraftServer server, ServerLevel level, String zoneId) {
        ResourceLocation id = ResourceLocation.parse(zoneId);
        ZoneManifest manifest = ZonePlacer.manifest(server, id).orElseThrow(() -> new IllegalArgumentException("Unknown zone " + id));
        BlockPos anchor = site(level, manifest);
        String command = String.format("arffornia zone place %s %d %d %d setspawn", id, anchor.getX(), anchor.getY(), anchor.getZ());
        try {
            int tiles = server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack().withPermission(4));
            if (tiles <= 0) {
                throw new IllegalStateException("Zone " + id + " placed no tile");
            }
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("Zone command failed: " + e.getMessage(), e);
        }
        BlockPos origin = manifest.origin(anchor);
        int placedAt = server.getTickCount();
        boolean[] audited = {false};
        List<Shot> shots = new ArrayList<>();
        for (ZoneManifest.Camera camera : manifest.cameras()) {
            Vec3 base = Vec3.atLowerCornerOf(origin);
            Vec3 eye = aboveGround(level, manifest, origin, base.add(camera.eye()));
            shots.add(new Shot(camera.name(), eye, base.add(camera.target()), Optional.empty(),
                    s -> {
                        if (s.getTickCount() - placedAt < SETTLE_TICKS) {
                            return false;
                        }
                        if (!audited[0]) {
                            audited[0] = true;
                            audit(level, manifest, origin);
                        }
                        return true;
                    },
                    s -> s.overworld().setDayTime(camera.time().orElse(DAY)), false));
        }
        return shots;
    }

    private static Vec3 aboveGround(ServerLevel level, ZoneManifest manifest, BlockPos origin, Vec3 eye) {
        int x = Mth.floor(eye.x);
        int z = Mth.floor(eye.z);
        if (inFootprint(manifest, x - origin.getX(), z - origin.getZ())) {
            return eye;
        }
        double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1.7;
        return eye.y < ground ? new Vec3(eye.x, ground, eye.z) : eye;
    }

    private static boolean inFootprint(ZoneManifest manifest, int x, int z) {
        if (x < 0 || z < 0 || x >= manifest.size().getX() || z >= manifest.size().getZ()) {
            return false;
        }
        return manifest.ground().map(g -> g.footprint(x, z)).orElse(true);
    }

    /**
     * The best anchor within {@link #SEARCH} blocks of the world origin, read from the generator without generating
     * chunks: every footprint sample dry and above sea level, a temperate biome, and the height range under the zone
     * closest to {@link #RELIEF} blocks, so the preview shows both a cut and a fill.
     */
    private static BlockPos site(ServerLevel level, ZoneManifest manifest) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState random = level.getChunkSource().randomState();
        BlockPos anchor = manifest.anchor();
        int surfaceRel = manifest.ground().map(g -> g.surface()[anchor.getZ()][anchor.getX()]).orElse(anchor.getY() - 1);
        BlockPos best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int cx = -SEARCH; cx <= SEARCH; cx += SEARCH_STEP) {
            for (int cz = -SEARCH; cz <= SEARCH; cz += SEARCH_STEP) {
                Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(cx), QuartPos.fromBlock(64),
                        QuartPos.fromBlock(cz), random.sampler());
                float temperature = biome.value().getBaseTemperature();
                if (temperature < 0.5f || temperature > 1.0f || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)
                        || biome.is(BiomeTags.IS_BEACH)) {
                    continue;
                }
                List<Integer> heights = new ArrayList<>();
                boolean dry = true;
                for (int x = 0; x < manifest.size().getX() && dry; x += 8) {
                    for (int z = 0; z < manifest.size().getZ() && dry; z += 8) {
                        if (!inFootprint(manifest, x, z)) {
                            continue;
                        }
                        int wx = cx - anchor.getX() + x;
                        int wz = cz - anchor.getZ() + z;
                        int surface = generator.getBaseHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, level, random);
                        int floor = generator.getBaseHeight(wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                        dry = surface == floor && surface > generator.getSeaLevel() + 1;
                        heights.add(surface - 1);
                    }
                }
                if (!dry || heights.isEmpty()) {
                    continue;
                }
                heights.sort(null);
                int range = heights.getLast() - heights.getFirst();
                int score = Math.abs(range - RELIEF) * 1000 + (Math.abs(cx) + Math.abs(cz)) / SEARCH_STEP;
                if (score < bestScore) {
                    bestScore = score;
                    int median = heights.get(heights.size() / 2);
                    best = new BlockPos(cx, median + anchor.getY() - surfaceRel, cz);
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("No dry temperate site within " + SEARCH + " blocks");
        }
        Arffornia.LOGGER.info("Zone site: anchor {} (relief score {})", best.toShortString(), bestScore);
        return best;
    }

    private static void audit(ServerLevel level, ZoneManifest manifest, BlockPos origin) {
        List<BlockPos> dark = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + manifest.size().getY());
        for (int x = 0; x < manifest.size().getX(); x++) {
            for (int z = 0; z < manifest.size().getZ(); z++) {
                if (!inFootprint(manifest, x, z)) {
                    continue;
                }
                for (int y = origin.getY() + 1; y < top; y++) {
                    pos.set(origin.getX() + x, y, origin.getZ() + z);
                    if (level.getBrightness(LightLayer.BLOCK, pos) == 0
                            && SpawnPlacements.isSpawnPositionOk(EntityType.ZOMBIE, level, pos)
                            && level.noCollision(EntityType.ZOMBIE.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) {
                        dark.add(pos.immutable().subtract(origin));
                    }
                }
            }
        }
        StringBuilder text = new StringBuilder();
        text.append("zone ").append(manifest.zone()).append(" origin ").append(origin.toShortString()).append('\n');
        text.append("scope footprint (the blend ring around it is natural terrain)\n");
        text.append("dark_spawnable ").append(dark.size()).append('\n');
        text.append("world_spawn ").append(level.getSharedSpawnPos().toShortString()).append('\n');
        dark.stream().limit(200).forEach(p -> text.append(p.toShortString()).append('\n'));
        try {
            Path dir = Path.of(System.getProperty("arffornia.scene.out", "build/scenes"));
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("audit.txt"), text.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Arffornia.LOGGER.error("Zone audit could not be written", e);
        }
        Arffornia.LOGGER.info("Zone audit: {} dark spawnable positions", dark.size());
    }
}
