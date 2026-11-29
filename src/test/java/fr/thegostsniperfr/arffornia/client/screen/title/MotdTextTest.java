package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MotdTextTest {
    private static Component proxyMotd(String english, String french) {
        return Component.translatableWithFallback(MotdText.PICK_KEY, "%1$s", Component.literal(english), Component.literal(french));
    }

    @Test
    void usesTheSecondLineWithoutColourCodes() {
        assertEquals(Optional.of("Your factory is not big enough. Yet."),
                MotdText.splash("§6§lArffornia §7| Modded\n§eYour factory is not big enough. Yet."));
    }

    @Test
    void fallsBackToTheOnlyLine() {
        assertEquals(Optional.of("Arffornia"), MotdText.splash("§6Arffornia"));
    }

    @Test
    void hasNothingForABlankMotd() {
        assertEquals(Optional.empty(), MotdText.splash("  \n "));
    }

    @Test
    void splitsTheProxyMotdByLanguage() {
        Component motd = proxyMotd("Arffornia » Merry Christmas\nSanta switched to hoppers this year.",
                "Arffornia » Joyeux Noël\nLe père Noël est passé aux entonnoirs.");

        assertEquals(Map.of("en", "Santa switched to hoppers this year.", "fr", "Le père Noël est passé aux entonnoirs."),
                MotdText.splashes(motd));
    }

    @Test
    void givesAPlainMotdToEveryLanguage() {
        assertEquals(Map.of("en", "Hello", "fr", "Hello"), MotdText.splashes(Component.literal("Arffornia\nHello")));
    }

    @ParameterizedTest
    @CsvSource({ "%1$s, en", "%2$s, fr", "arffornia.motd.pick, en", "%9$s, en" })
    void readsTheLanguageFromThePickTranslation(String template, String language) {
        assertEquals(language, MotdText.language(template));
    }

    @ParameterizedTest
    @CsvSource({ "en_us, en", "fr_fr, fr" })
    void langFilesPickTheArgumentTheProxySendsForTheirLanguage(String file, String language) throws IOException {
        try (var in = MotdTextTest.class.getResourceAsStream("/assets/arffornia/lang/" + file + ".json")) {
            String template = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().get(MotdText.PICK_KEY).getAsString();

            assertEquals(language, MotdText.language(template));
        }
    }
}
