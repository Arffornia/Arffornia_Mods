package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.TreeSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TutorialTrailTest {
    private static final BlockPos PLACE = new BlockPos(15, 5, 14);

    @Test
    void theGuideLeadsToThePlaceToStand_whileTheTargetIsOutOfReach() {
        assertEquals(PLACE, TutorialTrail.standFirst(PLACE, new BlockPos(18, 5, 14), false));
    }

    @Test
    void theGuideLeadsToTheTarget_onceThePlayerIsAtThePlace() {
        assertNull(TutorialTrail.standFirst(PLACE, PLACE, false));
    }

    @Test
    void theGuideStaysOnTheTarget_whenThePlayerJumpsAtThePlace() {
        assertNull(TutorialTrail.standFirst(PLACE, PLACE.above(), false));
    }

    @Test
    void theGuideSkipsThePlace_whenTheTargetIsWithinReachFromElsewhere() {
        assertNull(TutorialTrail.standFirst(PLACE, new BlockPos(14, 5, 10), true));
    }

    @Test
    void theGuideLeadsStraightToTheTarget_whenTheStepNamesNoPlace() {
        assertNull(TutorialTrail.standFirst(null, new BlockPos(18, 5, 14), false));
    }

    /** The bigger orbs of the game's texture have a red heart, which orange would turn into a dark hole. */
    @Test
    void theOrbsPulseThroughTheThreeSmallestOnly() {
        Set<Integer> frames = new TreeSet<>();

        for (double pulse = 0; pulse < 7; pulse += 0.1) {
            frames.add(TutorialTrail.orbFrame(pulse));
        }

        assertEquals(Set.of(0, 1, 2), frames);
    }
}
