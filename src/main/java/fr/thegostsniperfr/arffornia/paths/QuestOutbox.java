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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Finished quests and tours the website has not acknowledged, saved with the world. The player file remembers what was
 * finished and what was acknowledged, so a join puts back an entry a crash lost ({@link Quests#onJoin}).
 */
public final class QuestOutbox extends SavedData {
    /** Stands for the end of the tour among the quest keys. */
    public static final String TOUR = "tour";
    private static final String NAME = Arffornia.MODID + "_quest_outbox";

    /** @param held the website said the quest's path is not the player's: it waits until they are back on it */
    public record Entry(UUID player, String quest, String path, long finishedAt, boolean held) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Entry::player),
                Codec.STRING.fieldOf("quest").forGetter(Entry::quest),
                Codec.STRING.optionalFieldOf("path", "").forGetter(Entry::path),
                Codec.LONG.fieldOf("finished_at").forGetter(Entry::finishedAt),
                Codec.BOOL.optionalFieldOf("held", false).forGetter(Entry::held)
        ).apply(instance, Entry::new));

        public boolean isTour() {
            return TOUR.equals(quest);
        }

        /** The same for every attempt, so an answer lost on the way never counts twice. */
        public String idempotencyKey() {
            return "quest:" + UUID.nameUUIDFromBytes((player + "|" + quest).getBytes(StandardCharsets.UTF_8));
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public static QuestOutbox get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(QuestOutbox::new, QuestOutbox::load, null), NAME);
    }

    public static QuestOutbox load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestOutbox outbox = new QuestOutbox();
        Entry.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("entries"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read finished quests: {}", error))
                .ifPresent(outbox.entries::addAll);
        return outbox;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("entries", Entry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, entries).getOrThrow());
        return tag;
    }

    public void add(UUID player, String quest, String path, long finishedAt) {
        if (find(player, quest).isEmpty()) {
            entries.add(new Entry(player, quest, path, finishedAt, false));
            setDirty();
        }
    }

    public List<Entry> of(UUID player) {
        return entries.stream().filter(entry -> entry.player().equals(player)).toList();
    }

    Optional<Entry> next(UUID player) {
        return entries.stream().filter(entry -> entry.player().equals(player) && !entry.held()).findFirst();
    }

    /** Who has something to send, the longest waiting first. */
    Set<UUID> senders() {
        Set<UUID> senders = new LinkedHashSet<>();
        entries.stream().filter(entry -> !entry.held()).forEach(entry -> senders.add(entry.player()));
        return senders;
    }

    /** @return false when the entry was forgotten while it was on its way */
    boolean settle(Entry entry) {
        return removeIf(same(entry));
    }

    void hold(Entry entry) {
        if (removeIf(same(entry))) {
            entries.add(new Entry(entry.player(), entry.quest(), entry.path(), entry.finishedAt(), true));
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
                entries.set(entries.indexOf(entry), new Entry(player, entry.quest(), path, entry.finishedAt(), false));
                setDirty();
            }
        }
    }

    public void forget(UUID player) {
        removeIf(entry -> entry.player().equals(player));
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
