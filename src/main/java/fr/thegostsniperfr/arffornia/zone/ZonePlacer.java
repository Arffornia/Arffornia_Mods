package fr.thegostsniperfr.arffornia.zone;

import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Places a zone's structure tiles into a level and, on request, makes its spawn slot the world spawn. */
public final class ZonePlacer {
    public record Placed(BlockPos origin, BlockPos spawn, int tiles, int clippedTiles, Optional<ZoneGround.Report> ground) {
    }

    private ZonePlacer() {
    }

    public static Optional<ZoneManifest> manifest(MinecraftServer server, ResourceLocation zone) {
        Optional<Resource> resource = server.getResourceManager().getResource(ZoneManifest.file(zone));
        if (resource.isEmpty()) {
            return Optional.empty();
        }
        try (Reader reader = resource.get().openAsReader()) {
            return Optional.of(ZoneManifest.parse(JsonParser.parseReader(reader).getAsJsonObject()));
        } catch (IOException | RuntimeException e) {
            Arffornia.LOGGER.error("Cannot read zone manifest {}: {}", zone, e.getMessage());
            return Optional.empty();
        }
    }

    public static List<ResourceLocation> zones(MinecraftServer server) {
        List<ResourceLocation> zones = new ArrayList<>();
        server.getResourceManager().listResources(ZoneManifest.FOLDER, file -> file.getPath().endsWith(".json"))
                .keySet().forEach(file -> zones.add(file.withPath(path ->
                        path.substring(ZoneManifest.FOLDER.length() + 1, path.length() - ".json".length()))));
        zones.sort(null);
        return zones;
    }

    /**
     * Loads every chunk under the zone and its blend ring, removes the labels a previous placement left, then places
     * each tile. A zone with a footprint is seated in the terrain: its footprint is cleared first, then filled under
     * and graded around ({@link ZoneGround}). The template's own edge update joins fences, walls and panes across tile
     * seams. Tiles above the build limit are skipped and counted.
     */
    public static Placed place(ServerLevel level, ZoneManifest manifest, BlockPos anchorInWorld) {
        BlockPos origin = manifest.origin(anchorInWorld);
        BlockPos max = origin.offset(manifest.size()).offset(-1, -1, -1);
        int margin = manifest.ground().map(ZoneManifest.Ground::blend).orElse(0);
        for (int cx = SectionPos.blockToSectionCoord(origin.getX() - margin); cx <= SectionPos.blockToSectionCoord(max.getX() + margin); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(origin.getZ() - margin); cz <= SectionPos.blockToSectionCoord(max.getZ() + margin); cz++) {
                level.getChunk(cx, cz);
            }
        }
        AABB box = new AABB(origin.getX(), origin.getY(), origin.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
        level.getEntities((Entity) null, box, entity -> entity.getTags().contains(manifest.entityTag())).forEach(Entity::discard);
        Optional<ZoneGround> ground = manifest.ground().map(g -> ZoneGround.survey(level, g, origin));
        ground.ifPresent(g -> g.clear(level, origin.getY()));
        StructurePlaceSettings settings = new StructurePlaceSettings();
        int placed = 0;
        int clipped = 0;
        for (ZoneManifest.Tile tile : manifest.tiles()) {
            StructureTemplate template = level.getStructureManager().get(tile.id())
                    .orElseThrow(() -> new IllegalStateException("Missing zone tile " + tile.id()));
            BlockPos at = origin.offset(tile.offset());
            if (at.getY() >= level.getMaxBuildHeight() || at.getY() + template.getSize().getY() <= level.getMinBuildHeight()) {
                clipped++;
                continue;
            }
            template.placeInWorld(level, at, at, settings, level.getRandom(), Block.UPDATE_CLIENTS);
            placed++;
        }
        Optional<ZoneGround.Report> report = ground.map(g -> g.settle(level, origin.getY()));
        return new Placed(origin, origin.offset(manifest.spawn().pos()), placed, clipped, report);
    }

    public static void setWorldSpawn(ServerLevel level, ZoneManifest manifest, Placed placed) {
        level.setDefaultSpawnPos(placed.spawn(), manifest.spawn().yaw());
        level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, level.getServer());
    }
}
