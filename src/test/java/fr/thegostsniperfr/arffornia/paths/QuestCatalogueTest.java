package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestCatalogueTest {
    @TempDir
    Path dir;

    private static String quest(int target, String criteria) {
        return """
                {"key": "arffornia:grower/test", "path": "grower", "xp": 50, "arffs": 30, "name": {"en": "Test", "fr": "Essai"},
                 "description": {"en": "Do it."}, "target": %d, "criteria": %s}""".formatted(target, criteria);
    }

    private static QuestDef read(String json) {
        return QuestDef.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    /** The answer of the website with the content of Arffornia_Website#317. */
    @Test
    void readsEveryQuestTheWebsitePublishes() throws IOException {
        String answer = Files.readString(Path.of("src/test/resources/paths/quests-answer.json"));

        assertEquals(107, QuestCatalogue.parse(answer).quests().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"trigger\": \"market_delivered\", \"count\": true}",
            "{\"trigger\": \"item_obtained\", \"tag\": \"c:crops\", \"count\": true}",
            "{\"trigger\": \"item_obtained\", \"item\": 3, \"count\": true}",
            "{\"trigger\": \"item_obtained\", \"count\": \"item\"}",
            "{\"trigger\": \"item_obtained\", \"count\": true, \"distinct_positions\": true}",
            "{\"trigger\": \"item_obtained\", \"count\": true, \"conditions\": [{\"type\": \"distance_from_home\", \"min\": 200}]}",
            "{\"trigger\": \"item_obtained\", \"count\": true, \"conditions\": [{\"type\": \"stage_at_least\", \"n\": \"two\"}]}",
            "{\"trigger\": \"item_obtained\", \"count\": true, \"conditions\": [{\"type\": \"any\", \"conditions\": [{\"type\": \"in_team\"}, {\"type\": \"moon\"}]}]}",
            "{\"trigger\": \"item_obtained\", \"count\": true, \"conditions\": {\"type\": \"in_team\"}}",
            "{\"trigger\": \"stat_reached\", \"stat\": \"minecraft:custom:minecraft.jump\", \"count\": true}",
            "{\"trigger\": \"item_obtained\", \"item\": \"minecraft:wheat\"}"})
    void refusesAQuestItWouldFollowWrongly(String criteria) {
        assertThrows(IllegalArgumentException.class, () -> read(quest(5, criteria)));
    }

    @Test
    void refusesMoreDistinctPlacesThanTheGameRemembers() {
        String criteria = "{\"trigger\": \"place_block\", \"count\": true, \"distinct_positions\": true}";

        assertThrows(IllegalArgumentException.class, () -> read(quest(4097, criteria)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"trigger\": \"biomes_explored\"}",
            "{\"trigger\": \"stage_opened\", \"min_stage\": 2, \"count\": true}",
            "{\"trigger\": \"place_block\", \"block\": \"minecraft:oak_sapling\", \"count\": true, \"distinct_positions\": true}"})
    void readsTheShapesTheAchievementsUse(String criteria) {
        assertDoesNotThrow(() -> read(quest(5, criteria)));
    }

    @Test
    void showsEnglishWhenThePlayersLanguageIsMissing() {
        QuestDef quest = read(quest(1, "{\"trigger\": \"team_joined\"}"));

        assertEquals("Essai: Do it.", quest.nameIn("fr_fr") + ": " + quest.descriptionIn("fr_fr"));
    }

    @Test
    void startsEmptyWhenTheCacheOnDiskIsDamaged() throws IOException {
        Path file = dir.resolve("quests.json");
        Files.writeString(file, "{\"version\": \"a\", \"que");

        assertEquals(QuestCatalogue.EMPTY, QuestCatalogue.readCache(file));
    }
}
