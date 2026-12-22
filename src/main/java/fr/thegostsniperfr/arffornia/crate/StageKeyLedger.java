package fr.thegostsniperfr.arffornia.crate;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Stage crate keys, saved with the world. {@code granted} holds every (progression, stage, player) ever granted and is
 * never emptied. What a player received is in their own file, with the keys, so a crash can neither lose a key nor give it
 * twice. {@code rosters} remembers who plays each progression (its FTB party, else its players),
 * so a stage opened while nobody of the team is online still goes to the team as it is at that moment.
 * Server thread only.
 */
public final class StageKeyLedger extends SavedData {
    private static final String NAME = "arffornia_stage_keys";

    public record Roster(Optional<UUID> partyId, Set<UUID> players) {
    }

    /** A granted key: {@code id} is "progression|stage". */
    public record Owed(String id, int stage) {
        private static Owed of(String entry) {
            String id = entry.substring(0, entry.lastIndexOf('|'));
            return new Owed(id, Integer.parseInt(id.substring(id.indexOf('|') + 1)));
        }
    }

    private final Set<String> granted = new HashSet<>();
    private final Set<String> givenByEarlierVersions = new HashSet<>();
    private final Map<Long, Roster> rosters = new HashMap<>();

    public static StageKeyLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(StageKeyLedger::new, StageKeyLedger::load, null), NAME);
    }

    /** @return false when this player already got the key of this stage of this progression */
    public boolean grant(long progressionId, int stage, UUID player) {
        if (!granted.add(progressionId + "|" + stage + "|" + player)) {
            return false;
        }
        setDirty();
        return true;
    }

    /** The keys granted to this player that are neither in {@code received}, from their file, nor given by an earlier version. */
    public List<Owed> owed(UUID player, Set<String> received) {
        return granted.stream().filter(entry -> entry.endsWith("|" + player) && !givenByEarlierVersions.contains(entry))
                .map(Owed::of).filter(owed -> !received.contains(owed.id())).sorted(Comparator.comparingInt(Owed::stage)).toList();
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
        ListTag givenList = new ListTag();
        givenByEarlierVersions.stream().sorted().forEach(key -> givenList.add(StringTag.valueOf(key)));
        tag.put("given_by_earlier_versions", givenList);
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
        if (tag.contains("pending")) {
            ledger.importPending(tag.getCompound("pending"));
        }
        tag.getList("given_by_earlier_versions", Tag.TAG_STRING).forEach(entry -> ledger.givenByEarlierVersions.add(entry.getAsString()));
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

    /** Earlier versions listed the stages still to give, without their progression: any grant of that stage will do. */
    private void importPending(CompoundTag pending) {
        givenByEarlierVersions.addAll(granted);
        for (String player : pending.getAllKeys()) {
            for (int stage : pending.getIntArray(player)) {
                givenByEarlierVersions.stream().filter(entry -> entry.endsWith("|" + stage + "|" + player)).findFirst()
                        .ifPresent(givenByEarlierVersions::remove);
            }
        }
    }
}
