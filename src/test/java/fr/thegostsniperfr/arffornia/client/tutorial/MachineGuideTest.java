package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The order a newcomer is shown a machine's slots in. */
class MachineGuideTest {
    @Test
    void theFireComesFirstWhileTheMachineHasNone() {
        assertEquals(MachineGuide.Stage.FUEL, MachineGuide.stage(false, false, true));
    }

    @Test
    void thenTheIngredientsUntilTheMachineStarts() {
        assertEquals(MachineGuide.Stage.INPUT, MachineGuide.stage(false, false, false));
    }

    @Test
    void theMachineIsSaidToWorkOnlyWhileItRuns() {
        assertEquals(MachineGuide.Stage.WORKING, MachineGuide.stage(false, true, true));
    }

    @Test
    void theResultIsShownAsSoonAsThereIsOne() {
        assertEquals(MachineGuide.Stage.OUTPUT, MachineGuide.stage(true, true, true));
    }
}
