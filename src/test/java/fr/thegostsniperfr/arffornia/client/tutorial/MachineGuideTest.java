package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The order a newcomer is shown a machine's slots in. */
class MachineGuideTest {
    @Test
    void theFireComesFirstWhileThePlayerStillHoldsFuel() {
        assertEquals(MachineGuide.Stage.FUEL, MachineGuide.stage(true, true, false));
    }

    @Test
    void thenTheIngredientsTheyStillHold() {
        assertEquals(MachineGuide.Stage.INPUT, MachineGuide.stage(false, true, false));
    }

    @Test
    void thenTheMachineWorksAlone() {
        assertEquals(MachineGuide.Stage.WORKING, MachineGuide.stage(false, false, false));
    }

    @Test
    void theResultIsShownAsSoonAsThereIsOne() {
        assertEquals(MachineGuide.Stage.OUTPUT, MachineGuide.stage(true, true, true));
    }
}
