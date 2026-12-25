package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.MachineFrame.Rect;
import org.jetbrains.annotations.Nullable;

/**
 * Where everything of the launch console goes, in GUI px from the panel's top left, on the Smelter's plan: a header band,
 * the goal's card, the site in 3D, the card of what to load, the inventory in a drawer. The one main button keeps its
 * place whatever it does.
 * <p>
 * {@link #roomy} has the three columns with the button under the site. {@link #compact}, down to 320 x 240, has no goal
 * card: its content joins the list's title, and a strip under both columns holds the state and the buttons. It is too tall to sit
 * under FTB Library's corner icons, so it leaves them a column when the screen is wide enough.
 */
record ConsoleLayout(boolean compact, int width, int bodyHeight, int header, @Nullable Rect side, Rect view, Rect main, Rect strip, Rect status, Rect secondary, Rect primary,
                     Rect drawer) {
    static final int ROW = 23;
    /** Rows without their bar, for a list that would not fit otherwise. */
    static final int DENSE_ROW = 17;
    /** The line under a list too long even so, which says how many more there are. */
    static final int MORE_LINE = 11;
    private static final int DRAWER_W = 179;
    private static final int DRAWER_TUCK = 8;
    private static final int ROOMY_W = 456, ROOMY_BODY = 228, ROOMY_DRAWER_H = 108;
    private static final int COMPACT_MIN_W = 312, COMPACT_MAX_W = 400, COMPACT_MIN_BODY = 150, COMPACT_MAX_BODY = 200, COMPACT_DRAWER_H = 98;

    static ConsoleLayout fit(int screenW, int screenH) {
        return screenW >= ROOMY_W + 16 && screenH >= ROOMY_BODY + ROOMY_DRAWER_H - DRAWER_TUCK + 8 ? roomy() : compact(screenW, screenH);
    }

    static ConsoleLayout roomy() {
        Rect main = new Rect(264, 36, 184, 184), strip = new Rect(128, 172, 128, 48);
        return new ConsoleLayout(false, ROOMY_W, ROOMY_BODY, 28, new Rect(8, 36, 112, 184), new Rect(128, 36, 128, 132), main, strip,
                new Rect(134, 176, 116, 17), new Rect(main.x() + 6, main.bottom() - 22, main.w() - 12, 17), new Rect(132, 196, 120, 21), drawer(ROOMY_W, ROOMY_BODY, ROOMY_DRAWER_H));
    }

    static ConsoleLayout compact(int screenW, int screenH) {
        int beside = screenW - ArfKit.SIDEBAR_W - 8;
        int width = Math.clamp(beside >= COMPACT_MIN_W ? beside : screenW - 8, COMPACT_MIN_W, COMPACT_MAX_W);
        int body = Math.clamp(screenH - (COMPACT_DRAWER_H - DRAWER_TUCK), COMPACT_MIN_BODY, COMPACT_MAX_BODY);
        Rect strip = new Rect(6, body - 30, width - 12, 25);
        Rect view = new Rect(6, 24, 92, strip.y() - 4 - 24);
        Rect main = new Rect(view.right() + 4, 24, strip.right() - view.right() - 4, view.h());
        Rect primary = new Rect(strip.right() - 3 - 102, strip.y() + 3, 102, 19);
        Rect secondary = new Rect(primary.x() - 4 - 80, primary.y(), 80, 19);
        return new ConsoleLayout(true, width, body, 20, null, view, main, strip, new Rect(strip.x() + 6, strip.y() + 4, secondary.x() - 6 - strip.x() - 6, 17), secondary, primary,
                drawer(width, body, COMPACT_DRAWER_H));
    }

    private static Rect drawer(int width, int body, int height) {
        return new Rect((width - DRAWER_W) / 2, body - DRAWER_TUCK, DRAWER_W, height);
    }

    int height() {
        return drawer.bottom();
    }

    /** Where the title of the list's card ends and its rows begin. */
    int listY() {
        return main.y() + 18;
    }

    /** The same console with the list, its title included, {@code height} lower in its card. */
    ConsoleLayout below(int height) {
        return new ConsoleLayout(compact, width, bodyHeight, header, side, view, new Rect(main.x(), main.y() + height, main.w(), main.h() - height), strip, status, secondary, primary, drawer);
    }

    /** Whole rows that fit with {@code under} px left under them. */
    int listRows(int rowHeight, int under) {
        return Math.max(0, listRoom() - under) / rowHeight;
    }

    int listRoom() {
        return (compact ? main.bottom() - 3 : secondary.y() - 4) - listY();
    }

    /** How a list of items is shown: how high its rows are, how many are seen at once, and whether the note under it has room. */
    record Rows(int height, int visible, boolean hasNote) {
        boolean isDense() {
            return height < ROW;
        }
    }

    /** All of {@code count} rows if they fit in any way, before a scroll bar hides one; the note goes first. Tight rows only for names of one line. */
    Rows rows(int count, int noteHeight, boolean canTighten) {
        for (boolean hasNote : noteHeight > 0 ? new boolean[] {true, false} : new boolean[] {false}) {
            for (int height : canTighten ? new int[] {ROW, DENSE_ROW} : new int[] {ROW}) {
                if (count * height + (hasNote ? noteHeight : 0) <= listRoom()) {
                    return new Rows(height, count, hasNote);
                }
            }
        }
        int height = canTighten ? DENSE_ROW : ROW;
        return new Rows(height, (listRoom() - MORE_LINE) / height, false);
    }

    int inventoryX() {
        return drawer.x() + 9;
    }

    int inventoryLabelY() {
        return drawer.y() + (compact ? 10 : 12);
    }

    int inventoryY() {
        return inventoryLabelY() + (compact ? 11 : 12);
    }
}
