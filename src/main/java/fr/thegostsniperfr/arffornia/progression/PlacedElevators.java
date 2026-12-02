package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where each progression (a team's) has a Space Elevator placed, so tutorials can tell that a team already has one
 * (spec 023 {@code team_has block}: one Space Elevator per team is enough). Saved with the world.
 */
public final class PlacedElevators extends SavedData {
    private static final String NAME = Arffornia.MODID + "_placed_elevators";

    private record Entry(long progression, GlobalPos pos) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("progression").forGetter(Entry::progression),
                GlobalPos.CODEC.fieldOf("pos").forGetter(Entry::pos)
        ).apply(instance, Entry::new));
    }

    private final Map<Long, Set<GlobalPos>> placed = new HashMap<>();

    public static PlacedElevators get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PlacedElevators::new, PlacedElevators::load, null), NAME);
    }

    private static PlacedElevators load(CompoundTag tag, HolderLookup.Provider registries) {
        PlacedElevators elevators = new PlacedElevators();
        Entry.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("elevators"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read placed Space Elevators: {}", error))
                .ifPresent(list -> list.forEach(e -> elevators.placed.computeIfAbsent(e.progression(), id -> new HashSet<>()).add(e.pos())));
        return elevators;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        List<Entry> entries = placed.entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(pos -> new Entry(e.getKey(), pos)))
                .toList();
        tag.put("elevators", Entry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, entries).getOrThrow());
        return tag;
    }

    public void add(long progressionId, GlobalPos pos) {
        if (progressionId != ModAttachments.NO_PROGRESSION && placed.computeIfAbsent(progressionId, id -> new HashSet<>()).add(pos)) {
            setDirty();
        }
    }

    public void remove(GlobalPos pos) {
        boolean changed = false;
        for (Set<GlobalPos> positions : placed.values()) {
            changed |= positions.remove(pos);
        }
        if (changed) {
            placed.values().removeIf(Set::isEmpty);
            setDirty();
        }
    }

    public boolean has(long progressionId) {
        return !placed.getOrDefault(progressionId, Set.of()).isEmpty();
    }
}
