package fr.thegostsniperfr.arffornia.crate;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Stage crate keys, saved with the world. {@code granted} holds every (progression, stage, player) ever granted and is
 * never emptied, so a re-sync or a restart cannot give twice. {@code pending} holds the stage numbers whose key a
 * player has not received yet. {@code rosters} remembers who plays each progression (its FTB party, else its players),
 * so a stage opened while nobody of the team is online still goes to the team as it is at that moment.
 * Server thread only.
 */
public final class StageKeyLedger extends SavedData {
    private static final String NAME = "arffornia_stage_keys";

    public record Roster(Optional<UUID> partyId, Set<UUID> players) {
    }

    private final Set<String> granted = new HashSet<>();
    private final Map<UUID, List<Integer>> pending = new HashMap<>();
    private final Map<Long, Roster> rosters = new HashMap<>();

    public static StageKeyLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(StageKeyLedger::new, StageKeyLedger::load, null), NAME);
    }

    /** @return false when this player already got the key of this stage of this progression */
    public boolean grant(long progressionId, int stage, UUID player) {
        if (!granted.add(progressionId + "|" + stage + "|" + player)) {
            return false;
        }
        pending.computeIfAbsent(player, ignored -> new ArrayList<>()).add(stage);
        setDirty();
        return true;
    }

    public List<Integer> pending(UUID player) {
        return List.copyOf(pending.getOrDefault(player, List.of()));
    }

    public List<Integer> takePending(UUID player) {
        List<Integer> stages = pending.remove(player);
        if (stages == null) {
            return List.of();
        }
        setDirty();
        return stages;
    }

    public Optional<Roster> roster(long progressionId) {
        return Optional.ofNullable(rosters.get(progressionId));
    }

    public void remember(long progressionId, Roster roster) {
        if (!roster.equals(rosters.put(progressionId, roster))) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag grantedList = new ListTag();
        granted.stream().sorted().forEach(key -> grantedList.add(StringTag.valueOf(key)));
        tag.put("granted", grantedList);
        CompoundTag pendingTag = new CompoundTag();
        pending.forEach((player, stages) -> pendingTag.putIntArray(player.toString(), stages.stream().mapToInt(Integer::intValue).toArray()));
        tag.put("pending", pendingTag);
        CompoundTag rostersTag = new CompoundTag();
        rosters.forEach((id, roster) -> {
            CompoundTag entry = new CompoundTag();
            roster.partyId().ifPresent(party -> entry.putUUID("party", party));
            ListTag players = new ListTag();
            roster.players().forEach(player -> players.add(NbtUtils.createUUID(player)));
            entry.put("players", players);
            rostersTag.put(Long.toString(id), entry);
        });
        tag.put("rosters", rostersTag);
        return tag;
    }

    public static StageKeyLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        StageKeyLedger ledger = new StageKeyLedger();
        tag.getList("granted", Tag.TAG_STRING).forEach(entry -> ledger.granted.add(entry.getAsString()));
        CompoundTag pendingTag = tag.getCompound("pending");
        for (String player : pendingTag.getAllKeys()) {
            List<Integer> stages = new ArrayList<>();
            for (int stage : pendingTag.getIntArray(player)) {
                stages.add(stage);
            }
            ledger.pending.put(UUID.fromString(player), stages);
        }
        CompoundTag rostersTag = tag.getCompound("rosters");
        for (String id : rostersTag.getAllKeys()) {
            CompoundTag entry = rostersTag.getCompound(id);
            Set<UUID> players = new HashSet<>();
            entry.getList("players", Tag.TAG_INT_ARRAY).forEach(player -> players.add(NbtUtils.loadUUID(player)));
            Optional<UUID> party = entry.hasUUID("party") ? Optional.of(entry.getUUID("party")) : Optional.empty();
            ledger.rosters.put(Long.parseLong(id), new Roster(party, Set.copyOf(players)));
        }
        return ledger;
    }
}
