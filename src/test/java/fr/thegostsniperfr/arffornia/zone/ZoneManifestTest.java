package fr.thegostsniperfr.arffornia.zone;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZoneManifestTest {
    private static final Path DATA = Path.of("src/main/resources/data/arffornia");

    private static List<Path> manifests() throws IOException {
        try (Stream<Path> files = Files.list(DATA.resolve(ZoneManifest.FOLDER))) {
            return files.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static ZoneManifest read(Path file) throws IOException {
        return ZoneManifest.parse(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
    }

    @Test
    void shippedZonesHaveEveryTileWithinTheStructureBlockLimit() throws IOException {
        List<Path> files = manifests();
        assertFalse(files.isEmpty());
        for (Path file : files) {
            ZoneManifest manifest = read(file);
            assertFalse(manifest.tiles().isEmpty(), file + " has no tiles");
            for (ZoneManifest.Tile tile : manifest.tiles()) {
                Path nbt = Path.of("src/main/resources/data", tile.id().getNamespace(), "structure", tile.id().getPath() + ".nbt");
                assertTrue(Files.isRegularFile(nbt), "missing " + nbt);
                CompoundTag root = NbtIo.readCompressed(nbt, NbtAccounter.unlimitedHeap());
                ListTag size = root.getList("size", Tag.TAG_INT);
                for (int axis = 0; axis < 3; axis++) {
                    assertTrue(size.getInt(axis) <= ZoneManifest.MAX_TILE, nbt + " is " + size + " blocks");
                }
            }
        }
    }

    @Test
    void stationSpawnHasTheSlotsTheServerNeeds() throws IOException {
        ZoneManifest station = read(DATA.resolve(ZoneManifest.FOLDER).resolve("station.json"));

        assertEquals(1, station.slots().get("guide").size());
        assertEquals(1, station.slots().get("gate").size());
        assertEquals(1, station.slots().get("arrival").size());
        assertEquals(station.spawn().pos(), station.slots().get("arrival").getFirst().pos());
        assertEquals(3, station.slots().get("crate").size(), "streak, stage and vote");
        assertEquals(1, station.slots().get("crate_featured").size(), "legendary");
    }

    @Test
    void stationSeatsItsSpawnOnItsOwnGround() throws IOException {
        ZoneManifest station = read(DATA.resolve(ZoneManifest.FOLDER).resolve("station.json"));
        ZoneManifest.Ground ground = station.ground().orElseThrow();
        int sx = station.spawn().pos().getX();
        int sz = station.spawn().pos().getZ();

        assertTrue(ground.footprint(sx, sz));
        assertEquals(station.spawn().pos().getY() - 1, ground.surface()[sz][sx]);
        assertFalse(ground.footprint(0, 0), "the outline should not fill the zone's square corners");
    }

    @Test
    void surfaceWithAMissingRowIsRefused() {
        JsonObject json = JsonParser.parseString("""
                {"zone": "z", "size": [2, 10, 2], "anchor": [1, 1, 1], "spawn": {"pos": [1, 1, 1], "yaw": 0},
                 "tiles": [], "slots": {}, "entity_tag": "t", "terrain": {"blend": 4, "surface": ["00"]}}
                """).getAsJsonObject();

        assertThrows(IllegalArgumentException.class, () -> ZoneManifest.parse(json));
    }

    @Test
    void tileOffTheGridIsRefused() {
        JsonObject json = JsonParser.parseString("""
                {"zone": "z", "size": [96, 10, 96], "anchor": [1, 1, 1], "spawn": {"pos": [1, 1, 1], "yaw": 0},
                 "tiles": [{"id": "arffornia:zone/z/t", "offset": [10, 0, 0]}], "slots": {}, "entity_tag": "t"}
                """).getAsJsonObject();

        assertThrows(IllegalArgumentException.class, () -> ZoneManifest.parse(json));
    }

    @Test
    void protectedBoxIsTheFootprintWidenedByTheBlendRing() {
        JsonObject json = JsonParser.parseString("""
                {"zone": "z", "size": [4, 10, 3], "anchor": [1, 1, 1], "spawn": {"pos": [1, 1, 1], "yaw": 0},
                 "tiles": [], "slots": {}, "entity_tag": "t", "terrain": {"blend": 2, "surface": ["....", ".00.", "..0."]}}
                """).getAsJsonObject();
        ZoneManifest manifest = ZoneManifest.parse(json);

        BoundingBox box = manifest.protectedBox(new BlockPos(100, 64, 200));

        assertEquals(new BoundingBox(99, 62, 199, 104, 73, 204), box);
    }

    @Test
    void protectedBoxWithoutGroundIsTheWholeZone() {
        JsonObject json = JsonParser.parseString("""
                {"zone": "z", "size": [4, 10, 3], "anchor": [1, 1, 1], "spawn": {"pos": [1, 1, 1], "yaw": 0},
                 "tiles": [], "slots": {}, "entity_tag": "t"}
                """).getAsJsonObject();

        BoundingBox box = ZoneManifest.parse(json).protectedBox(BlockPos.ZERO);

        assertEquals(new BoundingBox(0, 0, 0, 3, 9, 2), box);
    }

    @Test
    void stationProtectedBoxHoldsItsSpawn() throws IOException {
        ZoneManifest station = read(DATA.resolve(ZoneManifest.FOLDER).resolve("station.json"));
        BlockPos origin = station.origin(new BlockPos(0, 70, 0));

        BoundingBox box = station.protectedBox(origin);

        assertTrue(box.isInside(origin.offset(station.spawn().pos())));
    }
}
