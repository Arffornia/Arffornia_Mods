package fr.thegostsniperfr.arffornia.scene;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.zone.ZoneManifest;
import fr.thegostsniperfr.arffornia.zone.ZonePlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.LightLayer;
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
 * Preview of a {@code tools/build} zone ({@code make spawn-preview}, scene {@code zone:<ns:zone>}): places it through
 * the real {@code /arffornia zone place ... setspawn} command on the flat world, then shoots the manifest's cameras.
 * Before the first shot it audits the placed blocks the way the game spawns monsters (zombie placement rules, block
 * light 0) and writes the result to {@code audit.txt}, a cross-check of {@code tools/build/check.py}.
 */
final class ZoneScene {
    private static final int SETTLE_TICKS = 100;
    private static final long DAY = 6000;

    private ZoneScene() {
    }

    static List<Shot> build(MinecraftServer server, ServerLevel level, String zoneId) {
        ResourceLocation id = ResourceLocation.parse(zoneId);
        ZoneManifest manifest = ZonePlacer.manifest(server, id).orElseThrow(() -> new IllegalArgumentException("Unknown zone " + id));
        BlockPos anchor = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.ZERO);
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
            shots.add(new Shot(camera.name(), base.add(camera.eye()), base.add(camera.target()), Optional.empty(),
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

    private static void audit(ServerLevel level, ZoneManifest manifest, BlockPos origin) {
        List<BlockPos> dark = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + manifest.size().getY());
        for (int x = 0; x < manifest.size().getX(); x++) {
            for (int z = 0; z < manifest.size().getZ(); z++) {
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
