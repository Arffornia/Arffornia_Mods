package fr.thegostsniperfr.arffornia.achievement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Unlocks and counter values the website has not acknowledged (spec 024, ADR 0012 outbox), saved with the world so
 * an outage or a restart loses none. The unlock API is idempotent per player, achievement and level.
 */
public final class AchievementOutbox extends SavedData {
    private static final String NAME = Arffornia.MODID + "_achievement_outbox";

    private static final Codec<AchievementsClient.Unlock> UNLOCK_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(AchievementsClient.Unlock::player),
            Codec.STRING.fieldOf("id").forGetter(AchievementsClient.Unlock::achievementId),
            Codec.INT.fieldOf("level").forGetter(AchievementsClient.Unlock::level),
            Codec.LONG.fieldOf("at").forGetter(AchievementsClient.Unlock::occurredAt),
            Codec.STRING.optionalFieldOf("team").forGetter(AchievementsClient.Unlock::teamId),
            Codec.BOOL.optionalFieldOf("toasted", true).forGetter(AchievementsClient.Unlock::toasted)
    ).apply(instance, AchievementsClient.Unlock::new));

    private final List<AchievementsClient.Unlock> unlocks = new ArrayList<>();
    /** {@code player|id} to the latest value; only the last one matters. */
    private final Map<String, Long> progress = new HashMap<>();

    public static AchievementOutbox get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(AchievementOutbox::new, AchievementOutbox::load, null), NAME);
    }

    private static AchievementOutbox load(CompoundTag tag, HolderLookup.Provider registries) {
        AchievementOutbox outbox = new AchievementOutbox();
        UNLOCK_CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("unlocks"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read pending achievement unlocks: {}", error))
                .ifPresent(outbox.unlocks::addAll);
        Codec.unboundedMap(Codec.STRING, Codec.LONG).parse(NbtOps.INSTANCE, tag.get("progress"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read pending achievement progress: {}", error))
                .ifPresent(outbox.progress::putAll);
        return outbox;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("unlocks", UNLOCK_CODEC.listOf().encodeStart(NbtOps.INSTANCE, unlocks).getOrThrow());
        tag.put("progress", Codec.unboundedMap(Codec.STRING, Codec.LONG).encodeStart(NbtOps.INSTANCE, progress).getOrThrow());
        return tag;
    }

    public void addUnlock(UUID player, String achievementId, int level, long at, Optional<String> teamId, boolean toasted) {
        unlocks.add(new AchievementsClient.Unlock(player, achievementId, level, at, teamId, toasted));
        setDirty();
    }

    public void setProgress(UUID player, String achievementId, long value) {
        progress.put(player + "|" + achievementId, value);
        setDirty();
    }

    public List<AchievementsClient.Unlock> oldestUnlocks(int limit) {
        return unlocks.stream().limit(limit).toList();
    }

    public List<AchievementsClient.Progress> progressBatch(int limit) {
        return progress.entrySet().stream().limit(limit).map(e -> {
            String[] parts = e.getKey().split("\\|", 2);
            return new AchievementsClient.Progress(UUID.fromString(parts[0]), parts[1], e.getValue());
        }).toList();
    }

    public int pendingUnlocks() {
        return unlocks.size();
    }

    /** Drops the unlocks the website settled (recorded, duplicate or refused for good). */
    public void settle(List<AchievementsClient.UnlockResult> results) {
        boolean changed = unlocks.removeIf(u -> results.stream().anyMatch(r -> r.settled() && r.player().equals(u.player())
                && r.achievementId().equals(u.achievementId()) && r.level() == u.level()));
        if (changed) {
            setDirty();
        }
    }

    /** Drops progress values that were sent, unless a newer value arrived meanwhile. */
    public void progressSent(List<AchievementsClient.Progress> sent) {
        for (AchievementsClient.Progress p : sent) {
            progress.remove(p.player() + "|" + p.achievementId(), p.value());
        }
        setDirty();
    }
}
