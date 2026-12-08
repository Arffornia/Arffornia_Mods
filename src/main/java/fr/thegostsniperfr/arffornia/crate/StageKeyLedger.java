package fr.thegostsniperfr.arffornia.crate;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Stage crate keys, saved with the world. {@code granted} holds every (player, stage) ever granted and is never
 * emptied: a player gets one key per stage number for life, whatever team they were in, so a re-sync, a restart or a
 * team change cannot give twice. {@code pending} holds the keys not handed over yet. {@code deferred} holds stages a
 * progression opened while none of its players was online; they are granted to the team of the first one to log in.
 * Server thread only.
 */
public final class StageKeyLedger extends SavedData {
    private static final String NAME = "arffornia_stage_keys";

    private final Set<String> granted = new HashSet<>();
    private final Map<UUID, SortedSet<Integer>> pending = new HashMap<>();
    private final Map<Long, SortedSet<Integer>> deferred = new HashMap<>();

    public static StageKeyLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(StageKeyLedger::new, StageKeyLedger::load, null), NAME);
    }

    /** @return false when this player already got the key of this stage */
    public boolean grant(UUID player, int stage) {
        if (!granted.add(grantKey(player, stage))) {
            return false;
        }
        pending.computeIfAbsent(player, ignored -> new TreeSet<>()).add(stage);
        setDirty();
        return true;
    }

    public SortedSet<Integer> pending(UUID player) {
        return new TreeSet<>(pending.getOrDefault(player, new TreeSet<>()));
    }

    public SortedSet<Integer> takePending(UUID player) {
        SortedSet<Integer> stages = pending.remove(player);
        if (stages == null) {
            return new TreeSet<>();
        }
        setDirty();
        return stages;
    }

    public void defer(long progressionId, int stage) {
        if (deferred.computeIfAbsent(progressionId, ignored -> new TreeSet<>()).add(stage)) {
            setDirty();
        }
    }

    public SortedSet<Integer> takeDeferred(long progressionId) {
        SortedSet<Integer> stages = deferred.remove(progressionId);
        if (stages == null) {
            return new TreeSet<>();
        }
        setDirty();
        return stages;
    }

    private static String grantKey(UUID player, int stage) {
        return player + "|" + stage;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag grantedList = new ListTag();
        granted.stream().sorted().forEach(key -> grantedList.add(StringTag.valueOf(key)));
        tag.put("granted", grantedList);
        CompoundTag pendingTag = new CompoundTag();
        pending.forEach((player, stages) -> pendingTag.putIntArray(player.toString(), stages.stream().mapToInt(Integer::intValue).toArray()));
        tag.put("pending", pendingTag);
        CompoundTag deferredTag = new CompoundTag();
        deferred.forEach((id, stages) -> deferredTag.putIntArray(Long.toString(id), stages.stream().mapToInt(Integer::intValue).toArray()));
        tag.put("deferred", deferredTag);
        return tag;
    }

    public static StageKeyLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        StageKeyLedger ledger = new StageKeyLedger();
        tag.getList("granted", Tag.TAG_STRING).forEach(entry -> ledger.granted.add(entry.getAsString()));
        CompoundTag pendingTag = tag.getCompound("pending");
        for (String player : pendingTag.getAllKeys()) {
            ledger.pending.put(UUID.fromString(player), stages(pendingTag.get(player)));
        }
        CompoundTag deferredTag = tag.getCompound("deferred");
        for (String id : deferredTag.getAllKeys()) {
            ledger.deferred.put(Long.parseLong(id), stages(deferredTag.get(id)));
        }
        return ledger;
    }

    private static SortedSet<Integer> stages(Tag tag) {
        SortedSet<Integer> stages = new TreeSet<>();
        if (tag instanceof IntArrayTag array) {
            for (int stage : array.getAsIntArray()) {
                stages.add(stage);
            }
        }
        return stages;
    }
}
