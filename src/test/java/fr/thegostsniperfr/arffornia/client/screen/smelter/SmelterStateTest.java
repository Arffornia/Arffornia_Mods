package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterState.Charge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmelterStateTest {
    private static SmelterState coal(MachineStatus status, int progress, int burn) {
        return new SmelterState(status, progress, burn, Charge.COMPLETE, true, false, false);
    }

    @Test
    void noFuelPointsAtTheFireboxAndSaysWhatToDo() {
        SmelterState state = coal(MachineStatus.NO_ENERGY, 400, 0);

        assertEquals(SmelterState.Part.FIREBOX, state.fault());
        assertEquals("gui.arffornia.smelter.state.no_fuel", state.sentenceKey());
    }

    @Test
    void fullOutputPointsAtTheOutput() {
        assertEquals(SmelterState.Part.OUTPUT, coal(MachineStatus.OUTPUT_FULL, 1000, 600).fault());
    }

    @Test
    void aFullTarTankAddsDrainingToTheOutputAdvice() {
        SmelterState state = new SmelterState(MachineStatus.OUTPUT_FULL, 1000, 600, Charge.COMPLETE, true, false, true);

        assertEquals("gui.arffornia.smelter.state.output_or_tank", state.sentenceKey());
    }

    @Test
    void anEmptyColdKilnAsksForIngredientsAndFuel() {
        SmelterState state = new SmelterState(MachineStatus.IDLE, 0, 0, Charge.EMPTY, true, false, false);

        assertEquals("gui.arffornia.smelter.state.waiting_fuel", state.sentenceKey());
    }

    @ParameterizedTest
    @CsvSource({"400,false", "0,true"})
    void anEmptyKilnThatBurnsOrHoldsFuelAsksForIngredientsOnly(int burn, boolean fuelLoaded) {
        SmelterState state = new SmelterState(MachineStatus.IDLE, 0, burn, Charge.EMPTY, true, fuelLoaded, false);

        assertEquals("gui.arffornia.smelter.state.waiting", state.sentenceKey());
    }

    @ParameterizedTest
    @CsvSource({"PARTIAL,partial", "REFUSED,refused", "COMPLETE,ready"})
    void anIdleKilnSaysWhatTheRecipesThinkOfItsCharge(Charge charge, String sentence) {
        SmelterState state = new SmelterState(MachineStatus.IDLE, 0, 0, charge, true, false, false);

        assertEquals("gui.arffornia.smelter.state." + sentence, state.sentenceKey());
    }

    @Test
    void bathLevelFollowsProgressAndStaysInRange() {
        assertEquals(0.64F, coal(MachineStatus.RUNNING, 640, 500).bathLevel(), 1e-6);
        assertEquals(1F, coal(MachineStatus.RUNNING, 1500, 500).bathLevel(), 1e-6);
    }

    @Test
    void metalSetsOnlyWhenTheFireIsOutAndTheKilnStands() {
        assertTrue(coal(MachineStatus.NO_ENERGY, 500, 0).frozen());
        assertFalse(coal(MachineStatus.RUNNING, 500, 300).frozen());
        assertFalse(coal(MachineStatus.NO_ENERGY, 0, 0).frozen());
    }

    @Test
    void aKineticSmelterShowsNoFireNoCrustAndNoCoalAdvice() {
        SmelterState running = new SmelterState(MachineStatus.RUNNING, 500, 0, Charge.COMPLETE, false, false, false);
        SmelterState stopped = new SmelterState(MachineStatus.NO_ENERGY, 500, 0, Charge.COMPLETE, false, false, false);

        assertFalse(running.burning());
        assertFalse(running.frozen());
        assertEquals("gui.arffornia.smelter.state.no_rotation", stopped.sentenceKey());
        assertEquals(SmelterState.Part.NONE, stopped.fault());
        assertEquals(SmelterState.Mood.BLOCKED, stopped.mood());
        assertEquals("gui.arffornia.smelter.state.waiting", new SmelterState(MachineStatus.IDLE, 0, 0, Charge.EMPTY, false, false, false).sentenceKey());
    }

    @Test
    void wholeMachineStopsAreBlockedWithoutAPartMarker() {
        SmelterState state = coal(MachineStatus.NO_FLUID_PORT, 0, 0);

        assertEquals(SmelterState.Mood.BLOCKED, state.mood());
        assertEquals(SmelterState.Part.NONE, state.fault());
    }

    @ParameterizedTest
    @EnumSource(value = MachineStatus.class, names = {"NO_ENERGY", "OUTPUT_FULL"})
    void everyStopReadsStoppedOnTheChipAndTheCurrentSmeltCard(MachineStatus status) {
        SmelterState state = coal(status, 400, 0);

        assertEquals(List.of("gui.arffornia.smelter.chip.stopped", "gui.arffornia.smelter.smelt.stopped"), List.of(state.chipKey(), state.smeltKey()));
    }

    @Test
    void aRedstoneHoldReadsPausedNotStopped() {
        assertEquals("gui.arffornia.smelter.smelt.paused", coal(MachineStatus.REDSTONE, 400, 0).smeltKey());
    }
}
