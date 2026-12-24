package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;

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
        assertEquals(0, pad.launch(RocketShow.Size.GOAL, NOW + ORDINARY_FLIGHT));
    }

    @Test
    void aStageOpenedWhileTheRocketStandsLeavesWithTheModuleAfterOneTripOfTheCrane() {
        RocketPad pad = atStageOne();
        pad.bringModule(1, "arffornia:seed_core");
        pad.goal(true, NOW - 10);

        RocketPad.Opening opening = pad.openStage(2, NOW);

        assertEquals(RocketPad.Opening.LEAVES, opening);
        assertEquals(RocketShow.Size.STAGE, pad.show().size());
        assertEquals(NOW + RocketPad.LOADING_TICKS / 2, pad.show().leverTick());
        assertEquals(List.of("arffornia:seed_core"), pad.aboard());
        assertEquals(RocketPad.Opening.NONE, pad.openStage(2, NOW + 1));
    }

    @Test
    void aSiteThatNeverKnewItsStageOwesNoFlight() {
        RocketPad pad = new RocketPad();

        RocketPad.Opening opening = pad.openStage(3, NOW);

        assertEquals(RocketPad.Opening.NONE, opening);
        assertNull(pad.show());
    }

    @Test
    void aTeamThatStartsOverGetsItsFlightsAgain() {
        RocketPad pad = atStageOne();
        pad.openStage(2, NOW);

        pad.stageWas(1);

        assertTrue(pad.owesFlight(2));
    }

    @Test
    void theNewsOfAStageWaitsForItsLiftoff() {
        RocketPad pad = atStageOne();
        pad.launch(RocketShow.Size.ORDINARY, NOW);
        pad.openStage(2, NOW + 400);
        boolean isHeldByTheFlightBefore = pad.holdsNews(2, NOW + 400);
        long back = NOW + ORDINARY_FLIGHT;
        pad.openStage(2, back);

        long liftoff = back + pad.untilStageLiftoff(2, back);

        assertTrue(isHeldByTheFlightBefore && pad.holdsNews(2, back) && pad.holdsNews(2, liftoff - 1));
        assertFalse(pad.holdsNews(2, liftoff));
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
        RocketPad pad = atStageOne();
        pad.launch(RocketShow.Size.ORDINARY, NOW);

        RocketPad.Opening opening = pad.openStage(2, NOW + 5);

        assertEquals(RocketShow.Size.STAGE, pad.show().size());
        assertEquals(NOW, pad.show().leverTick());
        assertEquals(RocketPad.Opening.CARRIED, opening);
    }

    @Test
    void aStageOpenedWhileTheRocketIsAwayIsFlownOnceItIsBack() {
        RocketPad pad = atStageOne();
        pad.launch(RocketShow.Size.ORDINARY, NOW);

        RocketPad.Opening during = pad.openStage(2, NOW + 400);
        RocketShow.Size flying = pad.show().size();
        RocketPad.Opening after = pad.openStage(2, NOW + ORDINARY_FLIGHT);

        assertEquals(RocketPad.Opening.WAITS, during);
        assertEquals(RocketShow.Size.ORDINARY, flying);
        assertEquals(RocketPad.Opening.LEAVES, after);
    }


    @Test
    void whatIsBroughtForTheNextStageWhileAFlightIsOwedFliesWithThatStage() {
        RocketPad pad = atStageOne();
        pad.bringModule(1, "arffornia:seed_core");
        pad.launch(RocketShow.Size.ORDINARY, NOW);
        pad.openStage(2, NOW + 400);
        pad.bringModule(2, "arffornia:next_core");

        pad.openStage(2, NOW + ORDINARY_FLIGHT);
        List<String> first = pad.aboard();
        pad.openStage(3, pad.show().endTick());

        assertEquals(List.of("arffornia:seed_core"), first);
        assertEquals(List.of("arffornia:next_core"), pad.aboard());
    }

    @Test
    void aFlightAndTheOneStillOwedSurviveASave() {
        RocketPad pad = atStageOne();
        pad.setLevel(2);
        pad.launch(RocketShow.Size.GOAL, NOW);
        pad.bringModule(1, "arffornia:seed_core");

        RocketPad read = RocketPad.CODEC.parse(JsonOps.INSTANCE, RocketPad.CODEC.encodeStart(JsonOps.INSTANCE, pad).getOrThrow()).getOrThrow();

        assertEquals(2, read.level());
        assertEquals(pad.show(), read.show());
        assertEquals(20, read.moment(NOW + 400).seconds(), 1e-6);
        assertEquals(RocketPad.Opening.LEAVES, read.openStage(2, pad.show().endTick()));
        assertEquals(List.of("arffornia:seed_core"), read.aboard());
    }

    @Test
    void aGoalsBigFlightCountsForItsStageEvenWhenTheWebsiteAnswersAfterLiftoff() {
        RocketPad pad = atStageOne();
        pad.launch(RocketShow.Size.STAGE, NOW);

        RocketPad.Opening late = pad.openStage(2, NOW + 400);
        RocketPad.Opening nextStage = pad.openStage(3, NOW + 500);

        assertEquals(RocketPad.Opening.CARRIED, late);
        assertEquals(RocketPad.Opening.WAITS, nextStage);
        assertEquals(NOW, pad.show().leverTick());
    }

    private static RocketPad atStageOne() {
        RocketPad pad = new RocketPad();
        pad.stageWas(1);
        return pad;
    }
}
