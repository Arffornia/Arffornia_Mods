package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.keys.PackKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Spec 023 key check: the tutorial keys' defaults are free in the pack (snapshot from {@code tools/keys/dump.sh}). */
class TutorialKeyDefaultsTest {
    private static final Path SNAPSHOT = Path.of("src/test/resources/keys/pack-keys.txt");

    @ParameterizedTest
    @ValueSource(strings = {TutorialKeyDefaults.MENU, TutorialKeyDefaults.HINT})
    void tutorialKeyDefault_isNotBoundByAnotherModOfThePack(String key) throws IOException {
        List<String> clashes = PackKeys.parseSnapshot(Files.readAllLines(SNAPSHOT)).stream()
                .filter(binding -> !binding.name().startsWith("key.arffornia."))
                .filter(binding -> binding.key().equals(key) && binding.modifier().equals(TutorialKeyDefaults.MODIFIER))
                .map(PackKeys.Binding::name)
                .toList();

        assertEquals(List.of(), clashes);
    }

    /** "What now?" takes one key: a newcomer should not need two hands to ask for help. */
    @Test
    void helpKeyDefault_isAloneOnItsKeyInThePack() throws IOException {
        List<String> clashes = PackKeys.parseSnapshot(Files.readAllLines(SNAPSHOT)).stream()
                .filter(binding -> binding.key().equals(TutorialKeyDefaults.HELP) && !binding.name().equals("key.arffornia.help"))
                .map(PackKeys.Binding::name)
                .toList();

        assertEquals(List.of(), clashes);
    }
}
