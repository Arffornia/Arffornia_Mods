package fr.thegostsniperfr.arffornia.crate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CrateRarityTest {
    @ParameterizedTest
    @EnumSource(CrateRarity.class)
    void everyRarityIsAWarmColourOrAGrey(CrateRarity rarity) {
        float[] hsb = Color.RGBtoHSB(rarity.colour() >> 16 & 255, rarity.colour() >> 8 & 255, rarity.colour() & 255, null);

        assertTrue(hsb[1] < 0.2F || hsb[0] < 0.17F, rarity + " is neither orange, gold nor grey");
    }
}
