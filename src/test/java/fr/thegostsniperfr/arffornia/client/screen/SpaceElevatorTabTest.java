package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen.ModuleWord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceElevatorTabTest {
    @Test
    void opensOnTheTargetedGoalAsSoonAsTheQuayTakesIt() {
        assertFalse(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.DELIVERY_PHASE, true, false));
    }

    @Test
    void opensOnTheBuildWhileThereIsNoGoalOrNoQuay() {
        assertTrue(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.DELIVERY_PHASE, false, false));
        assertTrue(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.KIT, true, false));
    }

    @Test
    void opensOnTheGoalsOnceTheSiteStands() {
        assertFalse(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.LAST, false, false));
    }

    @Test
    void opensOnTheGoalsBeforeTheTowerWhileTheFirstGoalIsDue() {
        assertFalse(SpaceElevatorScreen.opensOnBuild(ElevatorPhases.DELIVERY_PHASE, false, true));
    }

    @Test
    void tellsOfTheModuleFromTheStartOfTheStage() {
        assertEquals(ModuleWord.ANY_TIME, SpaceElevatorScreen.moduleWord(module(0, 0)));
    }

    @Test
    void putsTheModuleFirstOnceTheStageHasEnoughGoalsEvenIfSomeAreLeft() {
        assertEquals(ModuleWord.NOW, SpaceElevatorScreen.moduleWord(module(6, 12)));
    }

    @Test
    void saysNothingOfAModuleThatIsDeliveredOrUnknown() {
        assertEquals(ModuleWord.NONE, SpaceElevatorScreen.moduleWord(module(7, 16)));
        assertEquals(ModuleWord.NONE, SpaceElevatorScreen.moduleWord(null));
    }

    private static StageModule module(int done, int delivered) {
        return new StageModule(1, done, 7, 0.8, List.of(new StageModule.Part("arffornia:seed_core", 16, delivered)));
    }
}
