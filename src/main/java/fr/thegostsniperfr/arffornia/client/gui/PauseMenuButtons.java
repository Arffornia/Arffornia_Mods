package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Where our buttons go around the vanilla pause menu. Beside its 204 px column when both sides hold the widest of them;
 * otherwise only the bottom row and the two rows above the column are free, and each button is as wide as its label.
 */
public final class PauseMenuButtons {
    public static final int MARGIN = 6;
    public static final int GAP = 4;
    public static final int HEIGHT = 20;
    /** Beside the menu's title, above the vanilla column. */
    public static final int SECOND_ROW = MARGIN + HEIGHT + 2;
    private static final int COMPACT_BELOW = 500;

    private PauseMenuButtons() {
    }

    public static boolean isCompact(Screen pause) {
        return pause.width < COMPACT_BELOW;
    }

    public static int widthOf(Component label) {
        return Minecraft.getInstance().font.width(label) + 16;
    }

    public static int bottomRow(Screen pause) {
        return pause.height - MARGIN - HEIGHT;
    }

    /** The left edge of a button that ends at the right margin. */
    public static int fromRight(Screen pause, int width) {
        return pause.width - MARGIN - width;
    }
}
