package fr.thegostsniperfr.arffornia.client.sound;

import fr.thegostsniperfr.arffornia.client.sound.MachineCycle.Moment;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineCycleTest {
    private static final int LOOP_AFTER = 24, STOP = 70, REST = 140, QUIET = 400;

    private final MachineCycle cycle = new MachineCycle(new MachineCycle.Lengths(LOOP_AFTER, STOP, REST), () -> QUIET);

    private List<Moment> run(boolean working, int ticks) {
        List<Moment> heard = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            Moment moment = cycle.tick(working);
            assertFalse(!working && cycle.isLooping(), "a machine that does not work never loops");
            if (moment != null) {
                heard.add(moment);
            }
        }
        return heard;
    }

    @Test
    void aMachineAtRest_isHeardOnceInAWhile_andNeverLoops() {
        assertEquals(List.of(Moment.REST, Moment.REST), run(false, 1 + QUIET + REST + QUIET));
    }

    @Test
    void aMachineThatStarts_playsItsStartOnce_thenLoopsWithItsClip() {
        run(false, 5);

        assertEquals(List.of(Moment.START), run(true, LOOP_AFTER));
        assertFalse(cycle.isLooping(), "the start clip still plays");
        run(true, 1);
        assertTrue(cycle.isLooping());
    }

    @Test
    void aMachineThatStops_endsItsLoopAtOnce_andPlaysItsStopOnce() {
        run(true, 100);

        assertEquals(List.of(Moment.STOP), run(false, STOP + QUIET - 1));
    }

    @Test
    void aMachineFirstMetAtWork_loopsWithoutStartingAgain() {
        assertEquals(List.of(), run(true, 1));
        assertTrue(cycle.isLooping());
    }

    @Test
    void aMachineFedOneItemAtATime_goesOn_insteadOfStartingAndStoppingEachTime() {
        run(true, 100);
        List<Moment> heard = new ArrayList<>();

        for (int item = 0; item < 5; item++) {
            heard.addAll(run(false, 20));
            heard.addAll(run(true, 60));
        }

        assertEquals(List.of(Moment.STOP), heard);
        assertTrue(cycle.isLooping());
    }

    @Test
    void aLongWork_sinksToABackground() {
        run(false, 5);
        run(true, MachineCycle.SETTLES_FROM);
        assertEquals(1, cycle.loudness());

        run(true, MachineCycle.SETTLES_TO);
        assertEquals(MachineCycle.SETTLED, cycle.loudness());
    }
}
