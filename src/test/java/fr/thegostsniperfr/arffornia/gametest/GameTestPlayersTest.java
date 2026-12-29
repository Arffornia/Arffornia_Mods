package fr.thegostsniperfr.arffornia.gametest;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Test players leave through {@code GameTestPlayers.leave}: only removed from the list, they stay in memory and keep getting lessons and retries. */
class GameTestPlayersTest {
    private static final Path GAMETESTS = Path.of("src/main/java/fr/thegostsniperfr/arffornia/gametest");

    @Test
    void everyTestPlayerLeavesAsTheGameDisconnectsThem() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.list(GAMETESTS)) {
            for (Path file : files.toList()) {
                if (!file.endsWith("GameTestPlayers.java") && Files.readString(file).contains("getPlayerList().remove(")) {
                    offenders.add(file.getFileName().toString());
                }
            }
        }

        assertEquals(List.of(), offenders, "use GameTestPlayers.leave(player)");
    }
}
