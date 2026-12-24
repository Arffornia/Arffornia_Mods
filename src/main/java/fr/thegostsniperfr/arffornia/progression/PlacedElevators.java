package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where each progression (a team's) has a Space Elevator placed, so tutorials can tell that a team already has one
 * (spec 023 {@code team_has block}) and so a team cannot place a second one, with how far each is built. Saved with
 * the world.
 */
public final class PlacedElevators extends SavedData {
    private static final String NAME = Arffornia.MODID + "_placed_elevators";

    private record Entry(long progression, GlobalPos pos, int phase) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("progression").forGetter(Entry::progression),
                GlobalPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
                Codec.INT.optionalFieldOf("phase", 0).forGetter(Entry::phase)
        ).apply(instance, Entry::new));
    }

    private final Map<Long, Map<GlobalPos, Integer>> placed = new HashMap<>();

    public static PlacedElevators get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PlacedElevators::new, PlacedElevators::load, null), NAME);
    }

    private static PlacedElevators load(CompoundTag tag, HolderLookup.Provider registries) {
        PlacedElevators elevators = new PlacedElevators();
        Entry.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("elevators"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read placed Space Elevators: {}", error))
                .ifPresent(list -> list.forEach(e -> elevators.placed.computeIfAbsent(e.progression(), id -> new LinkedHashMap<>()).put(e.pos(), e.phase())));
        return elevators;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        List<Entry> entries = placed.entrySet().stream()
                .flatMap(e -> e.getValue().entrySet().stream().map(pos -> new Entry(e.getKey(), pos.getKey(), pos.getValue())))
                .toList();
        tag.put("elevators", Entry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, entries).getOrThrow());
        return tag;
    }

    public void add(long progressionId, GlobalPos pos) {
        if (progressionId != ModAttachments.NO_PROGRESSION
                && placed.computeIfAbsent(progressionId, id -> new LinkedHashMap<>()).putIfAbsent(pos, 0) == null) {
            setDirty();
        }
    }

    public void setPhase(GlobalPos pos, int phase) {
        for (Map<GlobalPos, Integer> positions : placed.values()) {
            if (positions.containsKey(pos)) {
                positions.put(pos, phase);
                setDirty();
            }
        }
    }

    public void remove(GlobalPos pos) {
        boolean changed = false;
        for (Map<GlobalPos, Integer> positions : placed.values()) {
            changed |= positions.remove(pos) != null;
        }
        if (changed) {
            placed.values().removeIf(Map::isEmpty);
            setDirty();
        }
    }

    public boolean has(long progressionId) {
        return !placed.getOrDefault(progressionId, Map.of()).isEmpty();
    }

    /** Whether another team's Elevator stands within {@code distance} blocks to the side, in a chunk that is not loaded. */
    public boolean isUnseenNear(ServerLevel level, BlockPos pos, int distance) {
        return placed.values().stream().flatMap(positions -> positions.keySet().stream()).filter(at -> at.dimension() == level.dimension()).map(GlobalPos::pos)
                .anyMatch(at -> Math.abs(at.getX() - pos.getX()) <= distance && Math.abs(at.getZ() - pos.getZ()) <= distance && !level.isLoaded(at));
    }

    /** Where the team's Elevator stands, the first one when an older world holds several. */
    public Optional<GlobalPos> first(long progressionId) {
        return placed.getOrDefault(progressionId, Map.of()).keySet().stream().findFirst();
    }

    /** How far the team's furthest built Elevator is, or -1 without one. */
    public int phaseOf(long progressionId) {
        return placed.getOrDefault(progressionId, Map.of()).values().stream().max(Comparator.naturalOrder()).orElse(-1);
    }
}
