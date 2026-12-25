package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import org.junit.jupiter.api.Test;

import java.util.List;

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

    @Test
    void sendsToTheModuleWhenItIsAllThatIsLeft() {
        assertTrue(SpaceElevatorScreen.isOnlyModuleLeft(false, module(7, 12)));
    }

    @Test
    void keepsTheGoalListWhileAGoalCanBeChosen() {
        assertFalse(SpaceElevatorScreen.isOnlyModuleLeft(true, module(6, 12)));
    }

    @Test
    void doesNotSendToAModuleThatIsDeliveredOrUnknown() {
        assertFalse(SpaceElevatorScreen.isOnlyModuleLeft(false, module(7, 16)));
        assertFalse(SpaceElevatorScreen.isOnlyModuleLeft(false, null));
    }

    private static StageModule module(int done, int delivered) {
        return new StageModule(1, done, 7, 0.8, List.of(new StageModule.Part("arffornia:seed_core", 16, delivered)));
    }
}
