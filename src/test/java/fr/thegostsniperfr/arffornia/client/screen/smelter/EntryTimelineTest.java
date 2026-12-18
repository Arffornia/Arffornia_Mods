package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.config.ClientConfig.MachineEntry;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntryTimelineTest {
    private static final EntryTimeline.Start FAR_LEFT = new EntryTimeline.Start(-300, 80, 0.3F, 40, -10);

    @ParameterizedTest
    @EnumSource(MachineEntry.class)
    void everyArrivalLastsUnderEightTenthsOfASecond(MachineEntry entry) {
        assertTrue(EntryTimeline.seconds(entry) <= 0.8F);
    }

    @ParameterizedTest
    @EnumSource(MachineEntry.class)
    void everyArrivalEndsOnTheSettledScreen(MachineEntry entry) {
        assertSame(EntryTimeline.SETTLED, EntryTimeline.at(entry, 1, FAR_LEFT));
    }

    @ParameterizedTest
    @EnumSource(MachineEntry.class)
    void justBeforeTheEndTheScreenIsAlmostSettled(MachineEntry entry) {
        EntryTimeline.Frame frame = EntryTimeline.at(entry, 0.999F, FAR_LEFT);

        assertEquals(1, frame.modelScale(), 0.02);
        assertEquals(0, frame.modelDx(), 1);
        assertEquals(1, frame.chrome(), 0.01);
        assertEquals(1, frame.light(), 0.01);
        assertEquals(0, frame.glow(), 0.01);
        assertEquals(0, EntryTimeline.inventoryRowOut(entry, 0.999F, 3), 0.01);
    }

    @Test
    void theFlyInStartsWhereTheBlockWasInTheWorld() {
        EntryTimeline.Frame frame = EntryTimeline.at(MachineEntry.FLY_IN, 0, FAR_LEFT);

        assertEquals(-300, frame.modelDx(), 0.01);
        assertEquals(0.3F, frame.modelScale(), 0.01);
        assertEquals(40, frame.yaw(), 0.01);
        assertEquals(0, frame.chrome(), 0.01);
    }

    @Test
    void theIgnitionStartsColdAndDarkThenSparksAtTheCatch() {
        EntryTimeline.Frame before = EntryTimeline.at(MachineEntry.IGNITION, 0.05F, EntryTimeline.Start.SETTLED);
        EntryTimeline.Frame after = EntryTimeline.at(MachineEntry.IGNITION, 0.3F, EntryTimeline.Start.SETTLED);

        assertTrue(before.light() < 0.3F && before.flame() == 0 && before.sparkAge() < 0);
        assertTrue(after.glow() > 0.5F && after.sparkAge() > 0 && after.flame() > 0);
    }

    @Test
    void theAssemblyBringsTheInventoryUpRowByRow() {
        float t = 0.5F;

        float top = EntryTimeline.inventoryRowOut(MachineEntry.ASSEMBLY, t, 0);
        float hotbar = EntryTimeline.inventoryRowOut(MachineEntry.ASSEMBLY, t, 3);

        assertTrue(top < hotbar);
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
