package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SplashPoolTest {
    @Test
    void readsTheNumberedLinesUntilTheFirstGap() {
        var keys = Map.of(SplashPool.PREFIX + 1, "a", SplashPool.PREFIX + 2, "b", SplashPool.PREFIX + 4, "d");

        assertEquals(List.of("a", "b"), SplashPool.lines(keys::get));
    }

    @Test
    void neverPicksTheTagline() {
        var pool = List.of("Your pace, your factory.", "Progression that keeps every mod worth playing.");

        for (int roll = -3; roll < 6; roll++) {
            assertEquals("Your pace, your factory.", SplashPool.pick(pool, "Progression that keeps every mod worth playing.", roll));
        }
    }

    @Test
    void picksNothingWhenOnlyTheTaglineIsLeft() {
        assertEquals("", SplashPool.pick(List.of("Tagline."), "Tagline.", 7));
    }

    @ParameterizedTest
    @ValueSource(strings = { "en_us", "fr_fr" })
    void shipsFifteenToTwentyLinesPerLanguageWithoutTheTagline(String language) throws IOException {
        JsonObject lang = readLang(language);
        String tagline = lang.get("gui.arffornia.title.tagline").getAsString();

        List<String> pool = SplashPool.lines(key -> lang.has(key) ? lang.get(key).getAsString() : null);

        assertEquals(true, pool.size() >= 15 && pool.size() <= 20, () -> language + " has " + pool.size());
        pool.forEach(line -> assertNotEquals(tagline, line, language));
    }

    @Test
    void readsTheSeasonFromTheBuild() {
        assertEquals(true, TitleBrand.SEASON.matches("\\d+"), TitleBrand.SEASON);
    }

    private static JsonObject readLang(String language) throws IOException {
        try (var in = SplashPoolTest.class.getResourceAsStream("/assets/arffornia/lang/" + language + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
