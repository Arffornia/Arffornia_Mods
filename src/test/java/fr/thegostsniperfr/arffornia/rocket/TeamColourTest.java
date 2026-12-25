package fr.thegostsniperfr.arffornia.rocket;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamColourTest {
    @Test
    void theFirstEightTeamsAllWearDifferentColoursWhateverTheirIds() {
        List<TeamColour> worn = new ArrayList<>();
        for (long team : new long[] {3, 11, 19, 27, 4, 12, 900, 5}) {
            worn.add(TeamColour.firstOf(team, worn));
        }

        assertEquals(TeamColour.values().length, EnumSet.copyOf(worn).size(), "worn: " + worn);
    }

    @Test
    void aNinthTeamStillGetsAColour() {
        assertEquals(TeamColour.firstOf(9, List.of()), TeamColour.firstOf(9, List.of(TeamColour.values())));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 8, Integer.MAX_VALUE, Integer.MIN_VALUE})
    void aNumberOutsideTheListIsNoColour(int index) {
        assertEquals(Optional.empty(), TeamColour.byIndex(index));
    }

    /** 3:1, what a large mark needs to be read. */
    @ParameterizedTest
    @EnumSource(TeamColour.class)
    void theInkReadsOnTheColour(TeamColour colour) {
        double a = luminance(colour.rgb), b = luminance(colour.ink), contrast = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);

        assertTrue(contrast >= 3, colour + " has a contrast of " + contrast);
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16 & 0xFF) + 0.7152 * linear(rgb >> 8 & 0xFF) + 0.0722 * linear(rgb & 0xFF);
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
