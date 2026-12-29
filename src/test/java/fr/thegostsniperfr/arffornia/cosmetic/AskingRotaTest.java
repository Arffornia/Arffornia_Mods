package fr.thegostsniperfr.arffornia.cosmetic;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AskingRotaTest {
    private static final UUID MILA = new UUID(0, 1), BASILE = new UUID(0, 2), LOU = new UUID(0, 3);
    private static final int INTERVAL = 100;

    private final AskingRota rota = new AskingRota();

    @Test
    void asksFirstForWhoHasWaitedLongestWhateverTheListOrder() {
        rota.asked(MILA, 30, INTERVAL);
        rota.asked(BASILE, 20, INTERVAL);
        rota.asked(LOU, 10, INTERVAL);

        assertEquals(List.of(LOU, BASILE), rota.next(List.of(MILA, BASILE, LOU), 200, 2));
    }

    @Test
    void asksAtOnceForANewcomerThenOncePerInterval() {
        assertEquals(List.of(MILA), rota.next(List.of(MILA), 0, 2));

        rota.asked(MILA, 0, INTERVAL);

        assertEquals(List.of(), rota.next(List.of(MILA), INTERVAL - 1, 2));
        assertEquals(List.of(MILA), rota.next(List.of(MILA), INTERVAL, 2));
    }

    @Test
    void waitsLongerAfterEachQuestionLeftWithoutAnAnswer() {
        rota.unanswered(MILA, 0, INTERVAL);
        rota.unanswered(MILA, 0, INTERVAL);
        rota.unanswered(MILA, 0, INTERVAL);

        assertEquals(List.of(), rota.next(List.of(MILA), 3 * INTERVAL - 1, 2));
        assertEquals(List.of(MILA), rota.next(List.of(MILA), 3 * INTERVAL, 2));
    }

    @Test
    void neverWaitsLongerThanTheLongestWait() {
        for (int i = 0; i < 50; i++) {
            rota.unanswered(MILA, 0, INTERVAL);
        }

        assertEquals(List.of(), rota.next(List.of(MILA), 10 * INTERVAL - 1, 2));
        assertEquals(List.of(MILA), rota.next(List.of(MILA), 10 * INTERVAL, 2));
    }

    @Test
    void anAnswerBringsBackTheShortWait() {
        rota.unanswered(MILA, 0, INTERVAL);
        rota.unanswered(MILA, 0, INTERVAL);
        rota.answered(MILA);
        rota.unanswered(MILA, 0, INTERVAL);

        assertEquals(List.of(MILA), rota.next(List.of(MILA), INTERVAL, 2));
    }

    @Test
    void aNewcomerLeftOutKeepsTheirPlace() {
        rota.asked(BASILE, 0, INTERVAL);
        rota.next(List.of(MILA), 50, 0);

        assertEquals(List.of(MILA), rota.next(List.of(BASILE, MILA), INTERVAL, 1));
    }

    @Test
    void whoLeftComesBackAsANewcomer() {
        rota.unanswered(MILA, 0, INTERVAL);
        rota.unanswered(MILA, 0, INTERVAL);
        rota.forget(MILA);

        assertEquals(List.of(MILA), rota.next(List.of(MILA), 1, 2));
        rota.unanswered(MILA, 1, INTERVAL);
        assertEquals(List.of(MILA), rota.next(List.of(MILA), 1 + INTERVAL, 2));
    }
}
