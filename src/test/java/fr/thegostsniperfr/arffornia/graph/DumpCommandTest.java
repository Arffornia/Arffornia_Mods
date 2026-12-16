package fr.thegostsniperfr.arffornia.graph;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DumpCommandTest {

    // A dedicated server reports its directory as ".", which normalizes to the empty path.
    private static final Path DEDICATED_SERVER_DIRECTORY = Path.of(".");

    @Test
    void acceptsTheDefaultFolderOnADedicatedServer() {
        Optional<Path> target = DumpCommand.resolveInside(DEDICATED_SERVER_DIRECTORY, "arffornia-dump");

        assertEquals(Optional.of(Path.of("arffornia-dump").toAbsolutePath().normalize()), target);
    }

    @Test
    void acceptsANestedFolderOnADedicatedServer() {
        Optional<Path> target = DumpCommand.resolveInside(DEDICATED_SERVER_DIRECTORY, "dumps/today");

        assertEquals(Optional.of(Path.of("dumps/today").toAbsolutePath().normalize()), target);
    }

    @Test
    void acceptsANestedFolderUnderAnAbsoluteServerDirectory() {
        Optional<Path> target = DumpCommand.resolveInside(Path.of("/srv/minecraft"), "dumps/today");

        assertEquals(Optional.of(Path.of("/srv/minecraft/dumps/today")), target);
    }

    @Test
    void refusesAFolderThatClimbsOutOfADedicatedServerDirectory() {
        Optional<Path> target = DumpCommand.resolveInside(DEDICATED_SERVER_DIRECTORY, "../elsewhere");

        assertTrue(target.isEmpty());
    }

    @Test
    void refusesAnAbsoluteFolderOutsideTheServerDirectory() {
        Optional<Path> target = DumpCommand.resolveInside(Path.of("/srv/minecraft"), "/tmp/dump");

        assertTrue(target.isEmpty());
    }

    @Test
    void refusesAnAbsoluteFolderOutsideADedicatedServerDirectory() {
        Optional<Path> target = DumpCommand.resolveInside(DEDICATED_SERVER_DIRECTORY, "/nonexistent-arffornia-root/dump");

        assertTrue(target.isEmpty());
    }
}
