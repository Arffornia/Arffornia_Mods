package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArfKitSlotTest {
    private static final int COLUMNS = 3;

    /** The pixels of the row through the middle of slots side by side, one letter each: # border, . inside, space around. */
    private static String rowThrough(List<Integer> drawOrder) {
        int width = COLUMNS * ArfKit.SLOT + 5;
        int[] row = new int[width];
        int middle = ArfKit.SLOT / 2;
        for (int column : drawOrder) {
            ArfKit.paintSlot((left, top, right, bottom, colour) -> {
                for (int x = left; x < right && top <= middle && middle < bottom; x++) {
                    row[x] = colour;
                }
            }, 3 + column * ArfKit.SLOT, 1, ArfTokens.PLUM_700);
        }
        return IntStream.of(row).mapToObj(colour -> colour == ArfTokens.PLUM_700 ? "#" : colour == ArfKit.WELL ? "." : " ").collect(Collectors.joining());
    }

    @Test
    void slotsSideBySideShareOneBorderLineAsThinAsTheOuterOnes() {
        String inside = ".".repeat(ArfKit.SLOT - 1);

        String row = rowThrough(List.of(0, 1, 2));

        assertEquals("  " + "#" + (inside + "#").repeat(COLUMNS) + "  ", row);
    }

    @Test
    void theOrderSlotsAreDrawnInDoesNotChangeTheirBorders() {
        List<Integer> reversed = new ArrayList<>(List.of(2, 1, 0));

        assertEquals(rowThrough(List.of(0, 1, 2)), rowThrough(reversed));
    }
}
