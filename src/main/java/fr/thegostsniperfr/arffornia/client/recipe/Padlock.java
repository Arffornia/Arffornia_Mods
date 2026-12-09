package fr.thegostsniperfr.arffornia.client.recipe;

import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import net.minecraft.client.gui.GuiGraphics;

/** A 7x8 padlock in GUI pixels, closed (danger) or open (success), with a dark outline to read on any slot. */
public final class Padlock {
    private static final int OUTLINE = 0xFF1A1422;

    private Padlock() {
    }

    public static void draw(GuiGraphics g, int x, int y, boolean locked) {
        int colour = locked ? ArfTokens.STATE_DANGER : ArfTokens.STATE_SUCCESS;
        g.fill(x, y + 3, x + 7, y + 8, OUTLINE);
        g.fill(x + 1, y, x + 6, y + 1, OUTLINE);
        g.fill(x + 1, y, x + 2, y + 3, OUTLINE);
        if (locked) {
            g.fill(x + 5, y, x + 6, y + 3, OUTLINE);
        }
        g.fill(x + 1, y + 4, x + 6, y + 7, colour);
        g.fill(x + 3, y + 5, x + 4, y + 6, OUTLINE);
    }
}
