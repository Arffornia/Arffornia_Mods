package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Spec 023 key check: the tutorial keys' defaults are free in the pack (snapshot from {@code tools/keys/pack_keys.py}). */
class TutorialKeyDefaultsTest {
    private static final Path SNAPSHOT = Path.of("src/test/resources/keys/pack-keys.txt");

    @ParameterizedTest
    @ValueSource(strings = {TutorialKeyDefaults.MENU, TutorialKeyDefaults.HINT})
    void tutorialKeyDefault_isNotBoundByAnotherModOfThePack(String key) throws IOException {
        List<String> clashes = Files.readAllLines(SNAPSHOT).stream()
                .filter(line -> !line.startsWith("key.arffornia."))
                .filter(line -> line.endsWith(" " + key + " " + TutorialKeyDefaults.MODIFIER))
                .toList();

        assertEquals(List.of(), clashes);
    }
}
