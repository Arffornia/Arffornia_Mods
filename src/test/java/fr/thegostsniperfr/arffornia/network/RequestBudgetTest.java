package fr.thegostsniperfr.arffornia.network;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestBudgetTest {
    private static final long NOW = 1_000_000;
    private final RequestBudget budget = new RequestBudget(3, 3000);
    private final UUID player = UUID.randomUUID();

    @Test
    void aMinuteOfConstantRequestsLetsOnePassEveryThreeSeconds() {
        int passed = 0;
        for (long at = 0; at < 60_000; at += 500) {
            passed += budget.take(player, NOW + at) ? 1 : 0;
        }

        assertEquals(22, passed);
    }

    @Test
    void aFourthRequestInARowWaits() {
        assertTrue(budget.take(player, NOW) && budget.take(player, NOW) && budget.take(player, NOW));

        assertFalse(budget.take(player, NOW + 2999));
        assertTrue(budget.take(player, NOW + 3000));
    }

    @Test
    void aPlayerDoesNotUseTheBudgetOfAnother() {
        for (int i = 0; i < 5; i++) {
            budget.take(player, NOW);
        }

        assertTrue(budget.take(UUID.randomUUID(), NOW));
    }
}
