package fr.thegostsniperfr.arffornia.achievement;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The published achievements (spec 024 Catalogue), as last served by {@code GET /api/achievements/catalogue}. Kept on
 * disk so a restart during an outage still evaluates them; the mod ships the starting catalogue for a first boot
 * without the website ({@code version 0}).
 */
public record AchievementCatalogue(int version, List<AchievementDef> achievements, Map<String, Integer> points) {
    public static final AchievementCatalogue EMPTY = new AchievementCatalogue(-1, List.of(), Map.of());
    private static final String BUNDLED = "/assets/arffornia/achievements/catalogue.json";

    /** Published game achievements by trigger. */
    public Map<String, List<AchievementDef>> listeners() {
        return achievements.stream().filter(a -> a.isPublished() && AchievementDef.GAME.equals(a.source()))
                .collect(Collectors.groupingBy(AchievementDef::trigger));
    }

    public Optional<AchievementDef> find(String id) {
        return achievements.stream().filter(a -> a.id().equals(id)).findFirst();
    }

    public Map<String, AchievementDef> byId() {
        return achievements.stream().collect(Collectors.toUnmodifiableMap(AchievementDef::id, Function.identity(), (a, b) -> a));
    }

    public int pointsOf(Tier tier) {
        return points.getOrDefault(tier.id(), tier.points());
    }

    /** Parses the API answer or the disk cache; a malformed entry is skipped with a log line, not the whole file. */
    public static AchievementCatalogue parse(String json) {
        JsonObject body = JsonParser.parseString(json).getAsJsonObject();
        List<AchievementDef> defs = new ArrayList<>();
        for (JsonElement element : body.getAsJsonArray("achievements")) {
            try {
                defs.add(AchievementDef.parse(element.getAsJsonObject()));
            } catch (RuntimeException e) {
                Arffornia.LOGGER.error("Skipping a malformed achievement {}: {}", element, e.getMessage());
            }
        }
        Map<String, Integer> points = new java.util.HashMap<>();
        if (body.has("points") && body.get("points").isJsonObject()) {
            body.getAsJsonObject("points").entrySet().forEach(e -> points.put(e.getKey(), e.getValue().getAsInt()));
        }
        int version = body.has("version") ? body.get("version").getAsInt() : 0;
        return new AchievementCatalogue(version, List.copyOf(defs), Map.copyOf(points));
    }

    public static Optional<AchievementCatalogue> readCache(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(parse(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException e) {
            Arffornia.LOGGER.error("Could not read the achievement catalogue cache {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }

    public static void writeCache(Path file, String json) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Arffornia.LOGGER.error("Could not write the achievement catalogue cache {}: {}", file, e.getMessage());
        }
    }

    /** The starting catalogue shipped in the jar, a copy of Arffornia_Website resources/achievements/catalogue.json. */
    public static AchievementCatalogue bundled() {
        try (@Nullable InputStream in = AchievementCatalogue.class.getResourceAsStream(BUNDLED)) {
            if (in == null) {
                return EMPTY;
            }
            JsonObject file = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            file.addProperty("version", 0);
            return parse(file.toString());
        } catch (IOException | RuntimeException e) {
            Arffornia.LOGGER.error("Could not read the bundled achievement catalogue: {}", e.getMessage());
            return EMPTY;
        }
    }
}
