package fr.thegostsniperfr.arffornia.client.particle;

import fr.thegostsniperfr.arffornia.machine.smelter.SmelterBlock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KilnSmokeParticleTest {
    @Test
    void theSmokeOfASmelterRisesHigherThanTheMachineIsTall() {
        double height = KilnSmokeParticle.Column.SMELTER.height(SmelterBlock.PUFF_SPEED);

        assertTrue(height > 4, "only " + height + " blocks");
    }

    @Test
    void aPuffAtTheEyeIsNotDrawn() {
        assertEquals(0, KilnSmokeParticle.nearFade(0.5F));
    }

    @Test
    void aPuffAFewBlocksAwayIsWhole() {
        assertEquals(1, KilnSmokeParticle.nearFade(4));
    }
}
