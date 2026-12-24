package fr.thegostsniperfr.arffornia.client.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ErrorLinesTest {
    private static final String ERROR = "[24Dec2026 21:00:01.123] [Render thread/ERROR] [arffornia/]: boom";

    @Test
    void keepsAnErrorWithItsExceptionButNotItsStack() {
        List<String> log = List.of("[24Dec2026 21:00:00.000] [main/INFO] [x/]: ready", ERROR, "java.lang.IllegalStateException: no recipe",
                "\tat a.b.C.d(C.java:1)", "Caused by: java.io.IOException: closed");

        assertEquals(List.of(ERROR, "java.lang.IllegalStateException: no recipe", "Caused by: java.io.IOException: closed"), ErrorLines.last(log));
    }

    @Test
    void neverKeepsChatOrOtherLevels() {
        assertEquals(List.of(), ErrorLines.last(List.of("[24Dec2026 21:00:00.000] [Render thread/INFO] [x/]: [CHAT] <Steve> [a/ERROR] secret",
                "java.lang.Error: not under an error line")));
    }

    @Test
    void keepsTheLastTwentyLines() {
        List<String> found = ErrorLines.last(IntStream.range(0, 30).mapToObj(i -> ERROR + i).toList());

        assertEquals(20, found.size());
        assertEquals(ERROR + 29, found.getLast());
    }

    @Test
    void readsTheEndOfALongLog(@TempDir Path dir) throws Exception {
        Path log = Files.writeString(dir.resolve("latest.log"), "x".repeat(600_000) + "\n" + ERROR + "\n");

        assertEquals(List.of(ERROR), ErrorLines.read(log));
    }

    @Test
    void aHugeLineCostsLittleAndIsCut() {
        List<String> found = assertTimeoutPreemptively(Duration.ofSeconds(1), () -> ErrorLines.last(List.of(ERROR + "a".repeat(200_000), "a.".repeat(100_000))));

        assertEquals(List.of(300), found.stream().map(String::length).toList());
    }

    @Test
    void aMissingLogGivesNoLine(@TempDir Path dir) {
        assertEquals(List.of(), ErrorLines.read(dir.resolve("latest.log")));
    }
}
