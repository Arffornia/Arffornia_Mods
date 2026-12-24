package fr.thegostsniperfr.arffornia.paths;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Finished quests, tours and contract shares the website has not acknowledged, saved with the world. The player file
 * remembers which quests were finished and acknowledged, so a join puts back an entry a crash lost
 * ({@link Quests#onJoin}). A share has no such copy: the count it came from is kept here, in the same file.
 */
public final class QuestOutbox extends SavedData {
    /** Stands for the end of the tour among the quest keys. */
    public static final String TOUR = "tour";
    private static final String NAME = Arffornia.MODID + "_quest_outbox";
    private static final Codec<Map<UUID, Tally>> TALLIES = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Tally.CODEC);

    /**
     * @param quest    the quest's key; for a contract share, the UUID the website knows it by
     * @param held     the website said the quest's path is not the player's: it waits until they are back on it
     * @param contract the contract a share was made for, empty for a quest
     */
    public record Entry(UUID player, String quest, String path, long finishedAt, boolean held, Optional<Long> contract) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Entry::player),
                Codec.STRING.fieldOf("quest").forGetter(Entry::quest),
                Codec.STRING.optionalFieldOf("path", "").forGetter(Entry::path),
                Codec.LONG.fieldOf("finished_at").forGetter(Entry::finishedAt),
                Codec.BOOL.optionalFieldOf("held", false).forGetter(Entry::held),
                Codec.LONG.optionalFieldOf("contract").forGetter(Entry::contract)
        ).apply(instance, Entry::new));

        public boolean isShare() {
            return contract.isPresent();
        }

        private Entry withHeld(boolean held) {
            return new Entry(player, quest, path, finishedAt, held, contract);
        }

        public boolean isTour() {
            return TOUR.equals(quest);
        }

        /** The same for every attempt, so an answer lost on the way never counts twice. */
        public String idempotencyKey() {
            return "quest:" + UUID.nameUUIDFromBytes((player + "|" + quest).getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Where a player stands on the current contract.
     *
     * @param count  what they did toward their next share
     * @param shares the shares the website counted for them
     * @param full   the website said that no other share of theirs can count
     */
    public record Tally(long count, int shares, boolean full) {
        public static final Tally NONE = new Tally(0, 0, false);
        private static final Codec<Tally> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("count").forGetter(Tally::count),
                Codec.INT.optionalFieldOf("shares", 0).forGetter(Tally::shares),
                Codec.BOOL.optionalFieldOf("full", false).forGetter(Tally::full)
        ).apply(instance, Tally::new));
    }

    private final List<Entry> entries = new ArrayList<>();
    /** Players reset while away: their file still has the old quests. */
    private final Set<UUID> resets = new HashSet<>();
    private long contract;
    private final Map<UUID, Tally> tallies = new HashMap<>();

    public static QuestOutbox get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(QuestOutbox::new, QuestOutbox::load, null), NAME);
    }

    public static QuestOutbox load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestOutbox outbox = new QuestOutbox();
        Entry.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("entries"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read finished quests: {}", error))
                .ifPresent(outbox.entries::addAll);
        if (tag.contains("resets")) {
            UUIDUtil.STRING_CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("resets"))
                    .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read the players to reset: {}", error))
                    .ifPresent(outbox.resets::addAll);
        }
        outbox.contract = tag.getLong("contract");
        if (tag.contains("tallies")) {
            TALLIES.parse(NbtOps.INSTANCE, tag.get("tallies"))
                    .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read the contract counts: {}", error))
                    .ifPresent(outbox.tallies::putAll);
        }
        return outbox;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("entries", Entry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, entries).getOrThrow());
        tag.put("resets", UUIDUtil.STRING_CODEC.listOf().encodeStart(NbtOps.INSTANCE, List.copyOf(resets)).getOrThrow());
        tag.putLong("contract", contract);
        tag.put("tallies", TALLIES.encodeStart(NbtOps.INSTANCE, tallies).getOrThrow());
        return tag;
    }

    public void add(UUID player, String quest, String path, long finishedAt) {
        if (find(player, quest).isEmpty()) {
            entries.add(new Entry(player, quest, path, finishedAt, false, Optional.empty()));
            setDirty();
        }
    }

    public List<Entry> of(UUID player) {
        return entries.stream().filter(entry -> entry.player().equals(player)).toList();
    }

    Optional<Entry> next(UUID player, boolean withShares) {
        return entries.stream().filter(entry -> entry.player().equals(player) && !entry.held() && (withShares || !entry.isShare())).findFirst();
    }

    /** Who has something to send, the longest waiting first. */
    public Set<UUID> senders() {
        Set<UUID> senders = new LinkedHashSet<>();
        entries.stream().filter(entry -> !entry.held()).forEach(entry -> senders.add(entry.player()));
        return senders;
    }

    /** @return false when the entry was forgotten while it was on its way */
    public boolean settle(Entry entry) {
        return removeIf(same(entry));
    }

    void hold(Entry entry) {
        if (removeIf(same(entry))) {
            entries.add(entry.withHeld(true));
        }
    }

    /** Behind the others, so one refused forever never holds them up. */
    void retryLater(Entry entry) {
        if (removeIf(same(entry))) {
            entries.add(entry);
        }
    }

    /** The player is on this path: what waited for it can go. */
    void release(UUID player, String path) {
        for (Entry entry : of(player)) {
            if (entry.held() && entry.path().equals(path)) {
                entries.set(entries.indexOf(entry), entry.withHeld(false));
                setDirty();
            }
        }
    }

    /** Their paths start over; what they did for the contract stays. */
    public void forget(UUID player) {
        removeIf(entry -> entry.player().equals(player) && !entry.isShare());
    }

    // ------------------------------------------------------------------ the contract of the week

    /** Another contract than the last one starts everyone from zero; shares already finished stay, for the one they were made for. */
    public void startContract(long id) {
        if (contract != id) {
            contract = id;
            tallies.clear();
            setDirty();
        }
    }

    public Tally tally(UUID player) {
        return tallies.getOrDefault(player, Tally.NONE);
    }

    public void setTally(UUID player, Tally tally) {
        tallies.put(player, tally);
        setDirty();
    }

    /** A share for the current contract, under a number the website counts once. */
    public void addShare(UUID player, long finishedAt) {
        entries.add(new Entry(player, UUID.randomUUID().toString(), "", finishedAt, false, Optional.of(contract)));
        setDirty();
    }

    /** The website remembers its first answer to a number: a share it could not take then needs a new one. */
    public void renumber(Entry entry) {
        if (removeIf(same(entry))) {
            entries.add(new Entry(entry.player(), UUID.randomUUID().toString(), "", entry.finishedAt(), false, entry.contract()));
        }
    }

    public boolean hasShare(UUID player) {
        return entries.stream().anyMatch(entry -> entry.isShare() && entry.player().equals(player));
    }

    void resetAtJoin(UUID player) {
        resets.add(player);
        setDirty();
    }

    /** @return whether the player was reset while away */
    boolean takeReset(UUID player) {
        boolean reset = resets.remove(player);
        if (reset) {
            setDirty();
        }
        return reset;
    }

    private Optional<Entry> find(UUID player, String quest) {
        return entries.stream().filter(entry -> entry.player().equals(player) && entry.quest().equals(quest)).findFirst();
    }

    private static Predicate<Entry> same(Entry entry) {
        return other -> other.player().equals(entry.player()) && other.quest().equals(entry.quest());
    }

    private boolean removeIf(Predicate<Entry> gone) {
        boolean removed = entries.removeIf(gone);
        if (removed) {
            setDirty();
        }
        return removed;
    }
}
