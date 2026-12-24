package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.client.gui.GuiGraphics;

/** What the big machine screens share: the body with its header band and inventory drawer, the cards and the 3D view's well. */
public final class MachineFrame {
    private static final int GRID_LINE = 0x0BB9A9B6;
    private static final int GRID_STEP = 8;

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }

        public Rect moved(int dx, int dy) {
            return new Rect(x + dx, y + dy, w, h);
        }
    }

    private MachineFrame() {
    }

    /** The body and the inventory drawer under it, joined: one outline, the orange ticks on the two big corners, a rule under the title. */
    public static void body(GuiGraphics g, int width, int height, int header, int titleX, int titleWidth, Rect drawer) {
        ArfKit.frame(g, drawer.x(), drawer.y(), drawer.w(), drawer.h(), 0, 0, 6, 6);
        ArfKit.frame(g, 0, 0, width, height, ArfKit.CORNER, 2, ArfKit.CORNER, 2);
        // open the seam: the body's bottom edge and shadow give way to the drawer's inside
        g.fill(drawer.x() + 2, height - 3, drawer.right() - 2, height + 2, ArfKit.PANEL_FILL);
        g.fill(drawer.x() + 1, height - 3, drawer.x() + 2, height + 2, ArfTokens.BORDER);
        g.fill(drawer.right() - 2, height - 3, drawer.right() - 1, height + 2, ArfTokens.BORDER);
        ArfKit.cornerTicks(g, 0, 0, width, height);
        ArfKit.chamfer(g, 2, 2, width - 4, header - 2, 7, 1, 0, 0, ArfTokens.PLUM_900);
        g.fill(2, header, width - 2, header + 1, ArfTokens.BORDER);
        g.fill(titleX, header, titleX + titleWidth, header + 1, ArfTokens.ACCENT);
    }

    /** A card: dark plate, quiet border, the top-left and bottom-right corners cut; red when its part stops the machine. */
    public static void card(GuiGraphics g, Rect rect, boolean isFault) {
        ArfKit.framed(g, rect.x(), rect.y(), rect.w(), rect.h(), 3, 0, 3, 0, isFault ? ArfTokens.STATE_DANGER : ArfTokens.BORDER,
                isFault ? ArfKit.DANGER_PLATE : ArfTokens.PLUM_900);
        GuiLint.box(g, "card", rect.x(), rect.y(), rect.w(), rect.h(), ArfTokens.BORDER, ArfTokens.SURFACE, "", false);
    }

    /** The dark well a 3D model stands in: a faint grid and orange corner brackets. */
    public static void view(GuiGraphics g, Rect rect) {
        int x1 = rect.x(), y1 = rect.y(), x2 = rect.right(), y2 = rect.bottom(), c = ArfTokens.ACCENT;
        g.fill(x1, y1, x2, y2, ArfTokens.BORDER);
        g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, ArfTokens.PLUM_950);
        for (int x = x1 + GRID_STEP; x < x2 - 1; x += GRID_STEP) {
            g.fill(x, y1 + 1, x + 1, y2 - 1, GRID_LINE);
        }
        for (int y = y1 + GRID_STEP; y < y2 - 1; y += GRID_STEP) {
            g.fill(x1 + 1, y, x2 - 1, y + 1, GRID_LINE);
        }
        g.fill(x1, y1, x1 + 5, y1 + 1, c);
        g.fill(x1, y1, x1 + 1, y1 + 5, c);
        g.fill(x2 - 5, y1, x2, y1 + 1, c);
        g.fill(x2 - 1, y1, x2, y1 + 5, c);
        g.fill(x1, y2 - 1, x1 + 5, y2, c);
        g.fill(x1, y2 - 5, x1 + 1, y2, c);
        g.fill(x2 - 5, y2 - 1, x2, y2, c);
        g.fill(x2 - 1, y2 - 5, x2, y2, c);
        GuiLint.box(g, "well", rect.x(), rect.y(), rect.w(), rect.h(), ArfTokens.BORDER, ArfTokens.SURFACE, "", false);
    }
}
