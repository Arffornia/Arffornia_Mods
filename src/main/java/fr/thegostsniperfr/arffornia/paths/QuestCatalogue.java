package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The quests this mod can follow, from the last good answer of {@code GET /api/paths/quests}, kept on disk so an outage
 * of the website stops no quest. The disk holds the answer as it came: a newer mod may read a quest this one skips.
 */
public record QuestCatalogue(@Nullable String version, List<QuestDef> quests) {
    public static final QuestCatalogue EMPTY = new QuestCatalogue(null, List.of());

    /** Skips and logs a quest this mod cannot read; throws when the answer itself is not a catalogue. */
    public static QuestCatalogue parse(String json) {
        JsonObject body = JsonParser.parseString(json).getAsJsonObject();
        List<QuestDef> quests = new ArrayList<>();
        for (JsonElement element : body.getAsJsonArray("quests")) {
            try {
                quests.add(QuestDef.parse(element.getAsJsonObject()));
            } catch (RuntimeException e) {
                Arffornia.LOGGER.warn("Quests: hiding {}: {}", keyOf(element), e.getMessage());
            }
        }
        return new QuestCatalogue(body.get("version").getAsString(), List.copyOf(quests));
    }

    private static String keyOf(JsonElement element) {
        return element.isJsonObject() && element.getAsJsonObject().has("key") ? element.getAsJsonObject().get("key").toString() : "a quest without a key";
    }

    public static QuestCatalogue readCache(Path file) {
        if (!Files.isRegularFile(file)) {
            return EMPTY;
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            Arffornia.LOGGER.error("Could not read the quest cache {}: {}", file, e.getMessage());
            return EMPTY;
        }
    }

    public Map<String, List<QuestDef>> byTrigger() {
        return quests.stream().collect(Collectors.groupingBy(QuestDef::trigger));
    }

    public List<QuestDef> of(String path) {
        return quests.stream().filter(quest -> quest.path().equals(path)).toList();
    }
}
