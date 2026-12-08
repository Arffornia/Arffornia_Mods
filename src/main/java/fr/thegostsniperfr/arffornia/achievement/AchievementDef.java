package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * One catalogue entry of spec 024, as the website serves it. An achievement without levels is one level 1.
 *
 * @param criteria the whole {@code criteria} object: {@code trigger}, its arguments, {@code count}, {@code conditions}
 */
public record AchievementDef(String id, String category, String source, String status, Map<String, String> name,
                             Map<String, String> description, Map<String, String> hint, String iconItem, String visibility,
                             String scope, JsonObject criteria, List<Level> levels, @Nullable Instant from,
                             @Nullable Instant until, boolean showToast, Map<Integer, Double> rarity) {

    public record Level(int level, Tier tier, long target, String announce) {
    }

    public static final String GAME = "game";
    public static final String PUBLISHED = "published";

    public String trigger() {
        return criteria.has("trigger") ? criteria.get("trigger").getAsString() : "";
    }

    /** {@code count: true} counts each firing; {@code count: "<field>"} sums that field of the event. */
    public boolean isCounter() {
        JsonElement count = criteria.get("count");
        return count != null && count.isJsonPrimitive() && (count.getAsJsonPrimitive().isString() || count.getAsBoolean());
    }

    public Optional<String> countField() {
        JsonElement count = criteria.get("count");
        return count != null && count.isJsonPrimitive() && count.getAsJsonPrimitive().isString() ? Optional.of(count.getAsString()) : Optional.empty();
    }

    public boolean distinctPositions() {
        return criteria.has("distinct_positions") && criteria.get("distinct_positions").getAsBoolean();
    }

    public JsonArray conditions() {
        return criteria.has("conditions") && criteria.get("conditions").isJsonArray() ? criteria.getAsJsonArray("conditions") : new JsonArray();
    }

    public boolean isPublished() {
        return PUBLISHED.equals(status);
    }

    public boolean isSecret() {
        return "secret".equals(visibility);
    }

    public boolean isHidden() {
        return !"visible".equals(visibility);
    }

    public boolean isTeam() {
        return "team".equals(scope);
    }

    public boolean hasLevels() {
        return levels.size() > 1;
    }

    public Optional<Level> level(int level) {
        return levels.stream().filter(l -> l.level() == level).findFirst();
    }

    public boolean inWindow(Instant at) {
        return (from == null || !at.isBefore(from)) && (until == null || !at.isAfter(until));
    }

    /** Text in {@code language} (a Minecraft locale such as {@code fr_fr} or {@code fr}), else English, else any. */
    public static String text(Map<String, String> text, @Nullable String language) {
        String preferred = language == null ? "" : language.toLowerCase(Locale.ROOT).split("_", 2)[0];
        for (String candidate : new String[] {preferred, "en"}) {
            String value = text.get(candidate);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return text.values().stream().filter(v -> v != null && !v.isBlank()).findFirst().orElse("");
    }

    /** The name, with the level's roman numeral for a series. */
    public String nameIn(@Nullable String language, int level) {
        String text = text(name, language);
        return hasLevels() ? text + " " + roman(level) : text;
    }

    /** The description with {@code %target%} replaced by the level's target. */
    public String descriptionIn(@Nullable String language, int level) {
        long target = level(level).or(() -> levels.stream().findFirst()).map(Level::target).orElse(1L);
        return text(description, language).replace("%target%", String.format(Locale.ROOT, "%,d", target).replace(',', '\u00a0'));
    }

    public static String roman(int number) {
        String[] numerals = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return number > 0 && number < numerals.length ? numerals[number] : Integer.toString(number);
    }

    /** Parses one entry of {@code GET /api/achievements/catalogue}; throws on a malformed one. */
    public static AchievementDef parse(JsonObject json) {
        String announce = string(json, "announce", "team");
        List<Level> levels = new ArrayList<>();
        if (json.has("levels") && json.get("levels").isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray("levels")) {
                JsonObject level = element.getAsJsonObject();
                levels.add(new Level(level.get("level").getAsInt(), Tier.of(string(level, "tier", "bronze")),
                        level.get("target").getAsLong(), string(level, "announce", announce)));
            }
        } else {
            levels.add(new Level(1, Tier.of(string(json, "tier", "bronze")), json.has("target") ? json.get("target").getAsLong() : 1, announce));
        }
        if (levels.isEmpty()) {
            throw new IllegalArgumentException("no level");
        }
        levels.sort(Comparator.comparingInt(Level::level));

        Instant from = null;
        Instant until = null;
        if (json.has("available") && json.get("available").isJsonObject()) {
            JsonObject available = json.getAsJsonObject("available");
            from = OffsetDateTime.parse(available.get("from").getAsString()).toInstant();
            until = OffsetDateTime.parse(available.get("until").getAsString()).toInstant();
        }

        Map<Integer, Double> rarity = new LinkedHashMap<>();
        if (json.has("rarity") && json.get("rarity").isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray("rarity")) {
                JsonObject entry = element.getAsJsonObject();
                if (entry.has("share") && !entry.get("share").isJsonNull()) {
                    rarity.put(entry.get("level").getAsInt(), entry.get("share").getAsDouble());
                }
            }
        }

        JsonObject icon = json.has("icon") && json.get("icon").isJsonObject() ? json.getAsJsonObject("icon") : new JsonObject();
        return new AchievementDef(
                json.get("id").getAsString(),
                string(json, "category", "fun"),
                string(json, "source", GAME),
                string(json, "status", PUBLISHED),
                texts(json, "name"),
                texts(json, "description"),
                texts(json, "hint"),
                string(icon, "item", "minecraft:barrier"),
                string(json, "visibility", "visible"),
                string(json, "scope", "player"),
                json.has("criteria") && json.get("criteria").isJsonObject() ? json.getAsJsonObject("criteria") : new JsonObject(),
                List.copyOf(levels),
                from,
                until,
                !json.has("show_toast") || json.get("show_toast").getAsBoolean(),
                Map.copyOf(rarity));
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement value = json.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsString();
    }

    private static Map<String, String> texts(JsonObject json, String key) {
        Map<String, String> texts = new LinkedHashMap<>();
        if (json.has(key) && json.get(key).isJsonObject()) {
            json.getAsJsonObject(key).entrySet().forEach(e -> texts.put(e.getKey(), e.getValue().getAsString()));
        }
        return Map.copyOf(texts);
    }
}
