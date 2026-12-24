package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceElevatorTabTest {
    @Test
    void opensOnTheTargetedGoalAsSoonAsTheQuayTakesIt() {
        assertFalse(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.DELIVERY_PHASE, true));
    }

    @Test
    void opensOnTheBuildWhileThereIsNoGoalOrNoQuay() {
        assertTrue(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.DELIVERY_PHASE, false));
        assertTrue(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.KIT, true));
    }

    @Test
    void opensOnTheGoalsOnceTheSiteStands() {
        assertFalse(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.LAST, false));
    }
}
