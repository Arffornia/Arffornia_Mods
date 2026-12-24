package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketPadTest {
    private static final long NOW = 10_000;
    private static final long ORDINARY_FLIGHT = Math.round(RocketMotion.Grade.ORDINARY.at(0).end * 20);

    @Test
    void aLeverPulledAfterTheCraneIsDoneLeavesAtOnce() {
        RocketPad pad = new RocketPad();
        pad.goal(true, NOW);

        long wait = pad.launch(RocketShow.Size.ORDINARY, NOW + RocketPad.LOADING_TICKS);

        assertEquals(0, wait);
    }

    @Test
    void aLeverPulledWhileTheCraneWorksWaitsForIt() {
        RocketPad pad = new RocketPad();
        pad.goal(true, NOW);

        long wait = pad.launch(RocketShow.Size.ORDINARY, NOW + 100);

        assertEquals(RocketPad.LOADING_TICKS - 100, wait);
        assertEquals(-RocketMotion.LOADING + 5, pad.moment(NOW + 100).seconds(), 1e-6);
    }

    @Test
    void nothingIsLaunchedNorPromisedWhileTheRocketIsOut() {
        RocketPad pad = new RocketPad();
        pad.launch(RocketShow.Size.ORDINARY, NOW);
        RocketShow flight = pad.show();

        long refused = pad.launch(RocketShow.Size.GOAL, NOW + ORDINARY_FLIGHT - 1);

        assertEquals(-1, refused);
        assertEquals(1, pad.awayFor(NOW + ORDINARY_FLIGHT - 1));
        assertEquals(flight, pad.show());
        assertNull(pad.waiting());
        assertEquals(0, pad.launch(RocketShow.Size.GOAL, NOW + ORDINARY_FLIGHT));
    }

    @Test
    void aStageOpenedWhileTheRocketStandsMakesTheNextFlightTheBigOneWithoutLaunchingIt() {
        RocketPad pad = new RocketPad();

        pad.stageOpened(NOW);

        assertNull(pad.show());
        pad.launch(RocketShow.Size.ORDINARY, NOW + 100);
        assertEquals(RocketShow.Size.STAGE, pad.show().size());
        assertNull(pad.waiting());
    }

    @Test
    void theCraneDoesNotLoadANewGoalWhileTheRocketIsAway() {
        RocketPad pad = new RocketPad();
        pad.launch(RocketShow.Size.ORDINARY, NOW);

        assertFalse(pad.goal(true, NOW + 200));

        assertFalse(pad.isLoading());
    }

    @Test
    void theFlightThatOpensAStageBecomesTheBigOneBeforeItsEnginesLight() {
        RocketPad pad = new RocketPad();
        pad.launch(RocketShow.Size.ORDINARY, NOW);

        pad.stageOpened(NOW + 5);

        assertEquals(RocketShow.Size.STAGE, pad.show().size());
        assertEquals(NOW, pad.show().leverTick());
    }

    @Test
    void aStageOpenedWhileTheRocketIsAwayIsFlownNext() {
        RocketPad pad = new RocketPad();
        pad.launch(RocketShow.Size.ORDINARY, NOW);

        pad.stageOpened(NOW + 400);

        assertEquals(RocketShow.Size.ORDINARY, pad.show().size());
        assertEquals(RocketShow.Size.STAGE, pad.waiting());
    }

    @Test
    void aFlightSurvivesASave() {
        RocketPad pad = new RocketPad();
        pad.setLevel(2);
        pad.launch(RocketShow.Size.GOAL, NOW);
        pad.stageOpened(NOW + 50);

        RocketPad read = RocketPad.CODEC.parse(JsonOps.INSTANCE, RocketPad.CODEC.encodeStart(JsonOps.INSTANCE, pad).getOrThrow()).getOrThrow();

        assertEquals(2, read.level());
        assertEquals(pad.show(), read.show());
        assertEquals(RocketShow.Size.STAGE, read.waiting());
        assertEquals(20, read.moment(NOW + 400).seconds(), 1e-6);
    }
}
