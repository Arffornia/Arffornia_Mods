package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The player's paths as the website last answered, so their quests still count while it is silent.
 *
 * @param nextSwitchAt epoch millis before which the website refuses another path, 0 when it accepts one
 * @param reported     what the website acknowledged: finished quests by key, and {@link QuestOutbox#TOUR}
 */
public record PathState(Optional<String> active, long nextSwitchAt, Map<String, Standing> standings, Set<String> reported) {
    public static final PathState EMPTY = new PathState(Optional.empty(), 0, Map.of(), Set.of());

    /** @param nextLevelXp 0 at the last level */
    public record Standing(int xp, int level, int nextLevelXp, Map<String, String> levelName) {
        static final Codec<Standing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("xp").forGetter(Standing::xp),
                Codec.INT.fieldOf("level").forGetter(Standing::level),
                Codec.INT.optionalFieldOf("next_level_xp", 0).forGetter(Standing::nextLevelXp),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("level_name", Map.of()).forGetter(Standing::levelName)
        ).apply(instance, Standing::new));
    }

    public static final Codec<PathState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("active").forGetter(PathState::active),
            Codec.LONG.optionalFieldOf("next_switch_at", 0L).forGetter(PathState::nextSwitchAt),
            Codec.unboundedMap(Codec.STRING, Standing.CODEC).optionalFieldOf("standings", Map.of()).forGetter(PathState::standings),
            Codec.STRING.listOf().xmap(Set::copyOf, java.util.List::copyOf).optionalFieldOf("reported", Set.of()).forGetter(PathState::reported)
    ).apply(instance, PathState::new));

    /** Reads {@code GET /api/players/{uuid}/paths} and the answers built on it; throws when it is something else. */
    static PathState parse(JsonObject json) {
        if (!json.has("active_path")) {
            throw new IllegalArgumentException("no active_path");
        }
        Map<String, Standing> standings = new HashMap<>();
        for (JsonElement element : json.getAsJsonArray("paths")) {
            JsonObject path = element.getAsJsonObject();
            if (isSet(path, "level")) {
                Map<String, String> name = new HashMap<>();
                if (isSet(path, "level_name")) {
                    path.getAsJsonObject("level_name").entrySet().forEach(entry -> name.put(entry.getKey(), entry.getValue().getAsString()));
                }
                standings.put(path.get("path").getAsString(), new Standing(path.get("xp").getAsInt(), path.get("level").getAsInt(),
                        isSet(path, "next_level_xp") ? path.get("next_level_xp").getAsInt() : 0, Map.copyOf(name)));
            }
        }
        return new PathState(isSet(json, "active_path") ? Optional.of(json.get("active_path").getAsString()) : Optional.empty(),
                isSet(json, "next_switch_at") ? OffsetDateTime.parse(json.get("next_switch_at").getAsString()).toInstant().toEpochMilli() : 0,
                Map.copyOf(standings), Set.of());
    }

    private static boolean isSet(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull();
    }

    public boolean isActive(String path) {
        return active.filter(path::equals).isPresent();
    }

    public int levelOf(String path) {
        return standings.containsKey(path) ? standings.get(path).level() : 0;
    }

    /** A path reached a level it did not have: the website queued its kit. */
    boolean gainedLevelOver(PathState before) {
        return standings.keySet().stream().anyMatch(path -> levelOf(path) > before.levelOf(path));
    }

    PathState withActive(String path) {
        return new PathState(Optional.of(path), nextSwitchAt, standings, reported);
    }

    PathState withReported(Set<String> keys) {
        return new PathState(active, nextSwitchAt, standings, Set.copyOf(keys));
    }

    PathState withReported(String key) {
        Set<String> keys = new HashSet<>(reported);
        keys.add(key);
        return withReported(keys);
    }
}
