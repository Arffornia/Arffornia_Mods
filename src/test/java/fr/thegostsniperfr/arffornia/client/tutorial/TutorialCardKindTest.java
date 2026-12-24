package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCardScreen.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialCardKindTest {
    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTeamRequestReplacesNoOtherCard(Kind open) {
        assertFalse(Kind.FRIEND_REQUEST.mayReplace(open));
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = "ROOM_READY", mode = EnumSource.Mode.EXCLUDE)
    void theCardOfAReadyRoomStaysUntilItIsAnswered(Kind next) {
        assertFalse(next.mayReplace(Kind.ROOM_READY));
    }

    @Test
    void aReadyRoomShowsOverAnyOtherCard() {
        assertTrue(Kind.ROOM_READY.mayReplace(Kind.RESUME));
    }

    @Test
    void enterDoesNotAcceptATeamRequest() {
        assertFalse(Kind.FRIEND_REQUEST.isAcceptedByEnter());
        assertTrue(Kind.ROOM_READY.isAcceptedByEnter());
    }
}
