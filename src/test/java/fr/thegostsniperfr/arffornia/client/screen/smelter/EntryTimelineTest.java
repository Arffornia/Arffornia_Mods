package fr.thegostsniperfr.arffornia.client.screen.smelter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntryTimelineTest {
    @Test
    void theArrivalLastsUnderNineTenthsOfASecond() {
        assertTrue(EntryTimeline.SECONDS <= 0.9F);
    }

    @Test
    void theArrivalEndsOnTheSettledScreen() {
        assertSame(EntryTimeline.SETTLED, EntryTimeline.at(1));
    }

    @Test
    void theFirstFrameIsThePlayersOwnViewOfTheBlock() {
        EntryTimeline.Frame frame = EntryTimeline.at(0);

        assertEquals(0, frame.travel());
        assertEquals(1, frame.shell());
        assertEquals(1, frame.worldLight());
        assertEquals(0, frame.dim());
        assertEquals(0, frame.chrome());
        assertTrue(frame.sparkAge() < 0);
    }

    @Test
    void justBeforeTheEndTheScreenIsAlmostSettled() {
        EntryTimeline.Frame frame = EntryTimeline.at(0.999F);

        assertEquals(1, frame.travel(), 0.001);
        assertEquals(0, frame.shell(), 0.001);
        assertEquals(1, frame.chrome(), 0.01);
        assertEquals(1, frame.flame(), 0.01);
        assertEquals(0, frame.glow(), 0.01);
    }

    @Test
    void theFireSurgesWithSparksOnceTheFrontWallHasHalfMelted() {
        EntryTimeline.Frame before = EntryTimeline.at(0.2F);
        EntryTimeline.Frame after = EntryTimeline.at(0.5F);

        assertTrue(before.sparkAge() < 0 && before.shell() > 0.5F);
        assertTrue(after.sparkAge() > 0 && after.flame() > 1.3F && after.shell() == 0);
    }

    @Test
    void sparksAreTheSameOnEveryRunAndBurnOut() {
        float[] first = new float[3];
        float[] second = new float[3];

        EntryTimeline.spark(7, 0.1F, first);
        EntryTimeline.spark(7, 0.1F, second);
        float[] late = new float[3];
        EntryTimeline.spark(7, 2, late);

        assertEquals(first[0], second[0]);
        assertEquals(0, late[2]);
    }
}
