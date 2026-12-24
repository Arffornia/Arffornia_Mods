package fr.thegostsniperfr.arffornia.client.sound;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NearestFewTest {
    /** Twenty machines in a row, one every block: a machine is its own distance. */
    private static final List<Integer> ROOM = IntStream.rangeClosed(1, 20).boxed().toList();

    @Test
    void twentyMachinesAtWork_areHeardAsTheThreeNearest() {
        assertEquals(Set.of(1, 2, 3), NearestFew.of(ROOM, machine -> machine, machine -> false, MachineSounds.MOST_AT_WORK));
    }

    @Test
    void aMachineAlreadyHeard_keepsItsPlace_untilAnotherIsClearlyNearer() {
        assertEquals(Set.of(1, 2, 4), NearestFew.of(ROOM, machine -> machine, Set.of(1, 2, 4)::contains, 3));
        assertEquals(Set.of(1, 2, 3), NearestFew.of(ROOM, machine -> machine, Set.of(1, 2, 6)::contains, 3));
    }

    @Test
    void severalMachines_carryNoMorePowerThanOne() {
        for (int machines = 1; machines <= MachineSounds.MOST_AT_WORK; machines++) {
            float share = MachineSounds.share(machines);
            assertTrue(machines * share * share <= 1.0001F, machines + " machines");
        }
    }
}
