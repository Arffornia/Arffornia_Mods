package fr.thegostsniperfr.arffornia.tutorial;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FriendRequestsTest {
    private static final long NOW = 1_000_000;
    private final FriendRequests requests = new FriendRequests();
    private final UUID asker = UUID.randomUUID();
    private final UUID friend = UUID.randomUUID();

    @Test
    void theSameFriendCanBeAskedAgainOnlyAfterAMinute() {
        assertTrue(requests.ask(asker, friend, NOW));

        assertFalse(requests.ask(asker, friend, NOW + 59_999));
        assertTrue(requests.ask(asker, friend, NOW + 60_000));
    }

    @Test
    void anotherFriendCanBeAskedAtOnce() {
        requests.ask(asker, friend, NOW);

        assertTrue(requests.ask(asker, UUID.randomUUID(), NOW));
    }

    @Test
    void aRefusalLastsFiveMinutes() {
        requests.ask(asker, friend, NOW);
        requests.answer(asker, friend, false, NOW);

        assertFalse(requests.ask(asker, friend, NOW + 299_999));
        assertTrue(requests.ask(asker, friend, NOW + 300_000));
    }

    @Test
    void aNewLoginDoesNotShortenTheWait() {
        requests.ask(asker, friend, NOW);

        requests.forget(asker);

        assertFalse(requests.ask(asker, friend, NOW + 1));
    }

    @Test
    void aRequestIsAnsweredOnceAndWithinTwoMinutes() {
        requests.ask(asker, friend, NOW);
        assertTrue(requests.answer(asker, friend, true, NOW + 1));
        assertFalse(requests.answer(asker, friend, true, NOW + 2));

        requests.ask(asker, friend, NOW + 60_000);
        assertFalse(requests.answer(asker, friend, true, NOW + 180_000));
    }

    @Test
    void aTeleportOfferLastsTwoMinutes() {
        requests.offerTeleport(asker, friend, NOW);

        assertFalse(requests.useTeleport(asker, friend, NOW + 120_000));
    }

    @Test
    void aTeleportOfferWorksOnce() {
        requests.offerTeleport(asker, friend, NOW);

        assertTrue(requests.useTeleport(asker, friend, NOW + 119_999));
        assertFalse(requests.useTeleport(asker, friend, NOW + 119_999));
    }

    @Test
    void aTeleportThatWaitsForATutorialDoesNotExpireAndEndsWhenEitherLeaves() {
        requests.offerTeleport(asker, friend, NOW);
        requests.offerTeleportLater(asker, friend);

        assertFalse(requests.useTeleport(asker, friend, NOW + 1));
        assertEquals(Map.of(asker, friend), requests.waitingFor(friend));

        requests.forget(friend);

        assertTrue(requests.waitingFor(asker).isEmpty());
    }
}
