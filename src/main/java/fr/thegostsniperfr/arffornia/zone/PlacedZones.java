package fr.thegostsniperfr.arffornia.zone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The zones placed with {@code /arffornia zone place ... setspawn} (the station): where they stand, their spawn point
 * and the box they protect ({@link ZoneManifest#protectedBox}). Saved with the world; {@code /arffornia zone forget}
 * removes one.
 */
public final class PlacedZones extends SavedData {
    private static final String NAME = Arffornia.MODID + "_placed_zones";

    public record Placed(ResourceLocation zone, ResourceKey<Level> dimension, BlockPos anchor, BlockPos spawn, float yaw, BoundingBox box) {
        static final Codec<Placed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("zone").forGetter(Placed::zone),
                Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Placed::dimension),
                BlockPos.CODEC.fieldOf("anchor").forGetter(Placed::anchor),
                BlockPos.CODEC.fieldOf("spawn").forGetter(Placed::spawn),
                Codec.FLOAT.fieldOf("yaw").forGetter(Placed::yaw),
                BoundingBox.CODEC.fieldOf("box").forGetter(Placed::box)
        ).apply(instance, Placed::new));

        public boolean contains(Level level, BlockPos pos) {
            return level.dimension() == dimension && box.isInside(pos);
        }
    }

    private final Map<ResourceLocation, Placed> zones = new LinkedHashMap<>();

    public static PlacedZones get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PlacedZones::new, PlacedZones::load, null), NAME);
    }

    private static PlacedZones load(CompoundTag tag, HolderLookup.Provider registries) {
        PlacedZones placed = new PlacedZones();
        Placed.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("zones"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read placed zones: {}", error))
                .ifPresent(list -> list.forEach(zone -> placed.zones.put(zone.zone(), zone)));
        return placed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("zones", Placed.CODEC.listOf().encodeStart(NbtOps.INSTANCE, List.copyOf(zones.values())).getOrThrow());
        return tag;
    }

    public void record(ResourceLocation zone, ServerLevel level, ZoneManifest manifest, ZonePlacer.Placed placed, BlockPos anchor) {
        zones.put(zone, new Placed(zone, level.dimension(), anchor, placed.spawn(), manifest.spawn().yaw(),
                manifest.protectedBox(placed.origin())));
        setDirty();
    }

    public void put(Placed zone) {
        zones.put(zone.zone(), zone);
        setDirty();
    }

    public boolean forget(ResourceLocation zone) {
        boolean removed = zones.remove(zone) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public List<ResourceLocation> zones() {
        return List.copyOf(zones.keySet());
    }

    public Optional<Placed> find(ResourceLocation zone) {
        return Optional.ofNullable(zones.get(zone));
    }

    public Optional<Placed> at(Level level, BlockPos pos) {
        for (Placed zone : zones.values()) {
            if (zone.contains(level, pos)) {
                return Optional.of(zone);
            }
        }
        return Optional.empty();
    }

    /** Whether {@code pos} is inside any placed zone; false on a client level, where nothing is recorded. */
    public static boolean protects(Level level, BlockPos pos) {
        return level instanceof ServerLevel server && get(server.getServer()).at(level, pos).isPresent();
    }
}
