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

    /** An unlock the website kept refusing this long (a pause never lifted, an account never made) is dropped. */
    static final long MAX_AGE_MS = 14L * 24 * 3600 * 1000;

    /**
     * Drops the unlocks the website settled (recorded, duplicate or refused for good) and moves the ones it will want
     * again to the back, so a few stuck entries never hold up the rest. Entries older than {@link #MAX_AGE_MS} go.
     */
    public void settle(List<AchievementsClient.UnlockResult> results, long now) {
        List<AchievementsClient.Unlock> retry = new ArrayList<>();
        unlocks.removeIf(u -> {
            for (AchievementsClient.UnlockResult r : results) {
                if (r.player().equals(u.player()) && r.achievementId().equals(u.achievementId()) && r.level() == u.level()) {
                    if (!r.settled() && now - u.occurredAt() < MAX_AGE_MS) {
                        retry.add(u);
                    } else if (!r.settled()) {
                        Arffornia.LOGGER.warn("Achievements: dropping {} level {} for {} after two weeks of {}", u.achievementId(), u.level(), u.player(), r.reason());
                    }
                    return true;
                }
            }
            return false;
        });
        retry.sort(java.util.Comparator.comparingInt(AchievementsClient.Unlock::level));
        unlocks.addAll(retry);
        setDirty();
    }

    /** Keys {@code id#level} of a player's unlocks the website has not settled yet. */
    public java.util.Set<String> pendingKeys(UUID player) {
        return unlocks.stream().filter(u -> u.player().equals(player)).map(u -> AchievementState.key(u.achievementId(), u.level()))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /** Drops progress values that were sent, unless a newer value arrived meanwhile. */
    public void progressSent(List<AchievementsClient.Progress> sent) {
        for (AchievementsClient.Progress p : sent) {
            progress.remove(p.player() + "|" + p.achievementId(), p.value());
        }
        setDirty();
    }
}
