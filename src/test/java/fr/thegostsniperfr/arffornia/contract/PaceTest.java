package fr.thegostsniperfr.arffornia.contract;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaceTest {
    private final Pace pace = new Pace();

    @Test
    void waitsTwiceAsLongAfterEachFailureUpToFiveMinutes() {
        pace.failed(0, 0, "down");
        assertTrue(pace.rests(4_999) && !pace.rests(5_000));

        pace.failed(0, 0, "down");
        assertTrue(pace.rests(9_999) && !pace.rests(10_000));

        for (int i = 0; i < 20; i++) {
            pace.failed(0, 0, "down");
        }
        assertTrue(pace.rests(299_999) && !pace.rests(300_000));
    }

    @Test
    void waitsAsLongAsTheWebsiteAsks() {
        pace.failed(0, 60_000, "busy");

        assertTrue(pace.rests(59_999) && !pace.rests(60_000));
    }

    @Test
    void startsOverOnceTheWebsiteAnswers() {
        pace.failed(0, 0, "down");
        pace.failed(0, 0, "down");

        pace.answered();

        assertFalse(pace.rests(1));
    }

    @Test
    void saysTheSameTroubleOnce() {
        assertTrue(pace.failed(0, 0, "down"));

        assertFalse(pace.failed(0, 0, "down"));
        assertTrue(pace.failed(0, 0, "status 503"));
    }
}
