package fr.thegostsniperfr.arffornia.client.particle;

import fr.thegostsniperfr.arffornia.machine.smelter.SmelterBlock;
import net.minecraft.client.ParticleStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void theSmokeIsSeenFromFortyBlocks() {
        assertTrue(KilnSmokeParticle.Provider.isShown(ParticleStatus.ALL, 40 * 40, false));
    }

    @Test
    void theSmokeStopsFarAway() {
        assertFalse(KilnSmokeParticle.Provider.isShown(ParticleStatus.ALL, 120 * 120, true));
    }

    @Test
    void minimalParticlesShowNoSmoke() {
        assertFalse(KilnSmokeParticle.Provider.isShown(ParticleStatus.MINIMAL, 0, true));
    }

    @Test
    void decreasedParticlesShowHalfThePuffs() {
        assertTrue(KilnSmokeParticle.Provider.isShown(ParticleStatus.DECREASED, 0, true));
        assertFalse(KilnSmokeParticle.Provider.isShown(ParticleStatus.DECREASED, 0, false));
    }
}
