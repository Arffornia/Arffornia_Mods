package fr.thegostsniperfr.arffornia.achievement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The player attachment {@code arffornia:achievements} (spec 024 State): a copy of the website record so finished
 * achievements are skipped and unlocks work while the website is down.
 *
 * @param unlocked  {@code id#level} to the unlock time in epoch millis
 * @param progress  counter values by achievement id
 * @param positions block positions already counted, for {@code distinct_positions} counters
 * @param seen      {@code id#level} already toasted, so a web notice is toasted once
 */
public record AchievementState(Map<String, Long> unlocked, Map<String, Long> progress, Map<String, List<String>> positions, Set<String> seen) {
    public static final AchievementState EMPTY = new AchievementState(Map.of(), Map.of(), Map.of(), Set.of());

    /** A counter keeps at most this many distinct positions; a loop that needs more is a loop. */
    public static final int MAX_POSITIONS = 4096;

    public static final Codec<AchievementState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("unlocked", Map.of()).forGetter(AchievementState::unlocked),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("progress", Map.of()).forGetter(AchievementState::progress),
            Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("positions", Map.of()).forGetter(AchievementState::positions),
            Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf).optionalFieldOf("seen", Set.of()).forGetter(AchievementState::seen)
    ).apply(instance, AchievementState::new));

    public static String key(String id, int level) {
        return id + "#" + level;
    }

    public boolean has(String id, int level) {
        return unlocked.containsKey(key(id, level));
    }

    public Set<Integer> levelsOf(String id) {
        String prefix = id + "#";
        return unlocked.keySet().stream().filter(k -> k.startsWith(prefix)).map(k -> Integer.parseInt(k.substring(prefix.length())))
                .collect(Collectors.toUnmodifiableSet());
    }

    public long progressOf(String id) {
        return progress.getOrDefault(id, 0L);
    }

    public AchievementState withUnlock(String id, int level, long at) {
        Map<String, Long> next = new HashMap<>(unlocked);
        next.putIfAbsent(key(id, level), at);
        Set<String> seenNext = new HashSet<>(seen);
        seenNext.add(key(id, level));
        return new AchievementState(Map.copyOf(next), progress, positions, Set.copyOf(seenNext));
    }

    public AchievementState withProgress(String id, long value) {
        Map<String, Long> next = new HashMap<>(progress);
        next.put(id, value);
        return new AchievementState(unlocked, Map.copyOf(next), positions, seen);
    }

    /** Adds a position; false (and no change wanted) when it was already counted or the cap is reached. */
    public boolean hasPosition(String id, String position) {
        List<String> counted = positions.getOrDefault(id, List.of());
        return counted.contains(position) || counted.size() >= MAX_POSITIONS;
    }

    public AchievementState withPosition(String id, String position) {
        Map<String, List<String>> next = new HashMap<>(positions);
        List<String> counted = new java.util.ArrayList<>(next.getOrDefault(id, List.of()));
        counted.add(position);
        next.put(id, List.copyOf(counted));
        return new AchievementState(unlocked, progress, Map.copyOf(next), seen);
    }

    public AchievementState withSeen(String id, int level) {
        Set<String> next = new HashSet<>(seen);
        next.add(key(id, level));
        return new AchievementState(unlocked, progress, positions, Set.copyOf(next));
    }

    /**
     * The website record wins for unlocks (a revoked level leaves), except those still waiting in the outbox; local
     * progress is kept when higher (it is sent at most once a minute).
     */
    public AchievementState mergedWithRecord(Map<String, Long> recordUnlocks, Map<String, Long> recordProgress, Set<String> pending) {
        Map<String, Long> unlockedNext = new HashMap<>(recordUnlocks);
        unlocked.forEach((key, at) -> {
            if (pending.contains(key)) {
                unlockedNext.putIfAbsent(key, at);
            }
        });
        Map<String, Long> progressNext = new HashMap<>(progress);
        recordProgress.forEach((id, value) -> progressNext.merge(id, value, Math::max));
        return new AchievementState(Map.copyOf(unlockedNext), Map.copyOf(progressNext), positions, seen);
    }
}
