package fr.thegostsniperfr.arffornia.gametest;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** GameTest ids come from {@link GameTestIds} only: a counter seeded per class once gave two features the same range. */
class GameTestIdsTest {
    private static final Path GAMETESTS = Path.of("src/main/java/fr/thegostsniperfr/arffornia/gametest");
    private static final Pattern SEEDED_COUNTER = Pattern.compile("new Atomic(Integer|Long)\\(\\s*[0-9_]*[1-9][0-9_]*L?\\s*\\)");

    @Test
    void noGameTestSeedsItsOwnIdCounter() throws IOException {
        List<String> offenders;
        try (Stream<Path> files = Files.list(GAMETESTS)) {
            offenders = files.filter(file -> !file.getFileName().toString().equals("GameTestIds.java"))
                    .filter(file -> {
                        try {
                            return SEEDED_COUNTER.matcher(Files.readString(file)).find();
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .map(file -> file.getFileName().toString())
                    .toList();
        }

        assertEquals(List.of(), offenders, "use GameTestIds.next() instead of a seeded counter");
    }
}
