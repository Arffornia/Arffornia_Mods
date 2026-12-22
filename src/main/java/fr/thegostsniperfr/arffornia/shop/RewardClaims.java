package fr.thegostsniperfr.arffornia.shop;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Claims started but not yet delivered, by reward id, with the key each one is claimed with. An attachment of the
 * player, so it is saved in the same file as their inventory: one write both gives the items and closes the claim, and
 * a crash can never keep one without the other. A claim left open is claimed again with the same key; the website
 * answers with a replay.
 *
 * @param legacyImported whether the open claims of {@link RewardClaimLedger} were taken over; saved with them, so an
 *                       old claim is never opened twice
 */
public record RewardClaims(Map<Long, String> open, boolean legacyImported) {
    public static final RewardClaims NONE = new RewardClaims(Map.of(), false);

    public static final Codec<RewardClaims> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING.xmap(Long::valueOf, String::valueOf), Codec.STRING).fieldOf("open").forGetter(RewardClaims::open),
            Codec.BOOL.optionalFieldOf("legacy_imported", false).forGetter(RewardClaims::legacyImported)
    ).apply(instance, RewardClaims::new));

    public RewardClaims {
        open = Collections.unmodifiableMap(new TreeMap<>(open));
    }

    /** Opens a claim, with a new key, for each reward that has none yet. */
    public RewardClaims opening(Collection<Long> rewardIds) {
        Map<Long, String> all = new TreeMap<>(open);
        rewardIds.forEach(id -> all.computeIfAbsent(id, ignored -> UUID.randomUUID().toString()));
        return new RewardClaims(all, legacyImported);
    }

    public RewardClaims closing(long rewardId) {
        Map<Long, String> rest = new TreeMap<>(open);
        rest.remove(rewardId);
        return new RewardClaims(rest, legacyImported);
    }

    public RewardClaims importing(Collection<RewardClaimLedger.Entry> legacy) {
        Map<Long, String> all = new TreeMap<>(open);
        legacy.forEach(entry -> all.putIfAbsent(entry.rewardId(), entry.key()));
        return new RewardClaims(all, true);
    }
}
