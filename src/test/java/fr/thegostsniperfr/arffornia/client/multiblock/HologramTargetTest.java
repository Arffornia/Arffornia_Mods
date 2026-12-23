package fr.thegostsniperfr.arffornia.client.multiblock;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HologramTargetTest {
    private static final BlockPos FIRST = new BlockPos(0, 64, 0);
    private static final BlockPos NEIGHBOUR = new BlockPos(4, 64, 0);

    private final HologramTarget target = new HologramTarget();

    @Test
    void theFirstControllerLookedAtShowsAtOnce() {
        target.look(FIRST, true, 0);

        assertEquals(FIRST, target.active());
    }

    @Test
    void aGlanceAtANeighbourKeepsTheCurrentHologram() {
        target.look(FIRST, true, 0);
        target.look(NEIGHBOUR, true, 10);
        target.look(null, true, 15);
        target.look(NEIGHBOUR, true, 10 + HologramTarget.SWITCH_TICKS);

        assertEquals(FIRST, target.active());
    }

    @Test
    void lookingAtANeighbourForAWhileSwitchesToIt() {
        target.look(FIRST, true, 0);
        target.look(NEIGHBOUR, true, 10);
        target.look(NEIGHBOUR, true, 10 + HologramTarget.SWITCH_TICKS);

        assertEquals(NEIGHBOUR, target.active());
    }

    @Test
    void walkingToAnotherControllerShowsItAtOnce() {
        target.look(FIRST, true, 0);
        target.look(NEIGHBOUR, false, 10);

        assertEquals(NEIGHBOUR, target.active());
    }

    @Test
    void aRightClickSwitchesAtOnce() {
        target.look(FIRST, true, 0);
        target.click(NEIGHBOUR, 10);

        assertEquals(NEIGHBOUR, target.active());
    }

    @Test
    void switchingToANeighbourKeepsTheHologramOfARightClickOn() {
        target.click(FIRST, 0);
        target.look(NEIGHBOUR, true, 10);
        target.look(NEIGHBOUR, true, 10 + HologramTarget.SWITCH_TICKS);

        assertTrue(NEIGHBOUR.equals(target.active()) && target.isShown(HologramTarget.CLICK_TICKS - 1));
    }

    @Test
    void aRightClickShowsTheHologramForAWhile() {
        target.click(FIRST, 0);

        assertTrue(target.isShown(HologramTarget.CLICK_TICKS - 1));
        assertFalse(target.isShown(HologramTarget.CLICK_TICKS));
    }

    @Test
    void puttingTheToolAwayKeepsTheHologramForAFewSeconds() {
        target.look(FIRST, true, 0);
        target.hold(100);

        assertTrue(target.isShown(100 + HologramTarget.LINGER_TICKS - 1));
        assertFalse(target.isShown(100 + HologramTarget.LINGER_TICKS));
    }

    @Test
    void holdingTheToolNeverShortensARightClick() {
        target.click(FIRST, 0);
        target.hold(1);

        assertTrue(target.isShown(HologramTarget.CLICK_TICKS - 1));
    }
}
