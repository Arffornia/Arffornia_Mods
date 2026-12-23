package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArfKitSlotTest {
    /** The hover highlight covers the item's 16x16: with a border on all four sides, it fills the well exactly. */
    @Test
    void aSlotIsAWellTheSizeOfItsItemInsideABorderOnAllFourSides() {
        int[][] pixels = new int[ArfKit.SLOT][ArfKit.SLOT];

        ArfKit.paintWell((left, top, right, bottom, colour) -> {
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) {
                    pixels[y][x] = colour;
                }
            }
        }, 0, 0, ArfKit.SLOT, ArfKit.SLOT);

        int last = ArfKit.SLOT - 1;
        List<String> wrong = new ArrayList<>();
        for (int y = 0; y <= last; y++) {
            for (int x = 0; x <= last; x++) {
                boolean isBorder = x == 0 || y == 0 || x == last || y == last;
                if (pixels[y][x] != (isBorder ? ArfTokens.PLUM_700 : ArfKit.WELL)) {
                    wrong.add(x + "," + y);
                }
            }
        }
        assertEquals(List.of(), wrong);
    }
}
