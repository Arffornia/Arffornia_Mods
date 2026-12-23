package fr.thegostsniperfr.arffornia.client.screen.smelter;

import org.jetbrains.annotations.Nullable;

/**
 * Where everything of the Smelter screen goes, in GUI px from the panel's top-left: a header band with the name and the
 * state chip; three columns under it (ore, hearth and redstone cards | the 3D view and its bath
 * strip | output, tar and current-smelt cards), all ending level; and the inventory in a drawer under the body.
 * <p>
 * Two sizes, one structure: {@link #roomy} as drawn in the mockup (456 x 328, cards with a label row), and
 * {@link #compact} for small windows down to 320 x 240, where the view shrinks, the redstone card keeps only its three
 * buttons and the cards keep a short label row while the body is tall enough ({@link #labelRow}), else only their tooltip
 * names them.
 */
public record SmelterLayout(boolean compact, int labelRow, int width, int height, int bodyHeight, int header, Rect title,
                            Rect ore, Rect hearth, Rect redstone, Rect view, Rect strip, Rect output, @Nullable Rect tar, Rect smelt,
                            Rect drawer, int inventoryX, int inventoryLabelY, int inventoryY, int hotbarY) {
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
    }

    public static final int SLOT = 18;
    /** The height of a compact card's label row, when the body has room for one. */
    public static final int COMPACT_LABEL_ROW = 9;
    private static final int COMPACT_CARD = 26;
    private static final int DRAWER_W = 178;
    /** The drawer tucks under the body by this much, so their frames join without a gap. */
    private static final int DRAWER_TUCK = 8;
    private static final int DRAWER_H = 108;
    private static final int COMPACT_DRAWER_H = 98;
    /** The corner icons other mods draw over every screen's top-left: a short window moves the panel right of them. */
    private static final int SIDEBAR_W = 76;
    private static final int SIDEBAR_H = 34;
    private static final int COMPACT_MIN_BODY = 116;
    private static final int ROOMY_W = 456;
    private static final int ROOMY_BODY = 228;

    Rect fuelBar() {
        if (fuelBarBesideSlot()) {
            return new Rect(hearth.x() + 26, hearth.y() + labelRow + 17, hearth.w() - 32, 5);
        }
        return compact ? new Rect(hearth.x() + 4, hearth.y() + 28 + labelRow, hearth.w() - 8, 6) : new Rect(hearth.x() + 6, hearth.y() + 46, hearth.w() - 12, 6);
    }

    /** A hearth card too short for a row of its own under the slot puts the bar beside the slot, under the number. */
    boolean fuelBarBesideSlot() {
        return compact && hearth.h() < 38 + labelRow;
    }

    int recipesHeight() {
        return compact ? 14 : 16;
    }

    /** The roomiest layout that fits a screen of {@code screenW} x {@code screenH} GUI px. */
    public static SmelterLayout fit(int screenW, int screenH, boolean hasTank) {
        if (screenW >= ROOMY_W + 16 && screenH >= ROOMY_BODY + DRAWER_H - DRAWER_TUCK + 8) {
            return roomy(hasTank);
        }
        int clearAbove = screenH - (COMPACT_MIN_BODY + COMPACT_DRAWER_H - DRAWER_TUCK) >= SIDEBAR_H ? SIDEBAR_H : 0;
        int besideW = screenW - SIDEBAR_W;
        boolean beside = clearAbove == 0 && besideW - 8 - 2 * 62 - 24 >= 150;
        return compact(beside ? besideW : screenW, screenH - clearAbove, hasTank);
    }

    static SmelterLayout roomy(boolean hasTank) {
        int col = 88;
        Rect ore = new Rect(8, 36, col, 48);
        Rect hearth = new Rect(8, 88, col, 62);
        Rect redstone = new Rect(8, 154, col, 66);
        Rect view = new Rect(104, 36, 248, 156);
        Rect strip = new Rect(104, 196, 248, 24);
        Rect output = new Rect(360, 36, col, 48);
        Rect tar = hasTank ? new Rect(360, 88, col, 44) : null;
        Rect smelt = hasTank ? new Rect(360, 136, col, 84) : new Rect(360, 88, col, 132);
        return withDrawer(false, 0, DRAWER_H, ROOMY_W, ROOMY_BODY, 28, new Rect(10, 7, 0, 16), ore, hearth, redstone, view,
                strip, output, tar, smelt);
    }

    static SmelterLayout compact(int screenW, int screenH, boolean hasTank) {
        int pad = 6;
        int col = 62;
        int viewW = Math.max(120, Math.min(236, screenW - 8 - 2 * col - 4 * pad));
        int width = 2 * col + viewW + 4 * pad;
        // the body grows with the screen up to the roomy height; three 26 px cards and their gaps are the least it holds
        int body = Math.max(COMPACT_MIN_BODY, Math.min(ROOMY_BODY, screenH - (COMPACT_DRAWER_H - DRAWER_TUCK)));
        int top = 24;
        int content = body - 6 - top;
        int label = content >= 3 * (COMPACT_CARD + COMPACT_LABEL_ROW) + 8 ? COMPACT_LABEL_ROW : 0;
        int card = COMPACT_CARD + label;
        Rect ore = new Rect(pad, top, col, card);
        Rect redstone = new Rect(pad, top + content - card, col, card);
        Rect hearth = new Rect(pad, ore.bottom() + 4, col, redstone.y() - 4 - (ore.bottom() + 4));
        int stripH = 20;
        Rect view = new Rect(2 * pad + col, top, viewW, content - stripH - 4);
        Rect strip = new Rect(view.x(), view.bottom() + 4, viewW, stripH);
        int rightX = view.right() + pad;
        Rect output = new Rect(rightX, top, col, card);
        Rect tar = hasTank ? new Rect(rightX, output.bottom() + 4, col, 22 + label) : null;
        int smeltTop = (tar != null ? tar.bottom() : output.bottom()) + 4;
        Rect smelt = new Rect(rightX, smeltTop, col, top + content - smeltTop);
        return withDrawer(true, label, COMPACT_DRAWER_H, width, body, 20, new Rect(8, 4, 0, 12), ore, hearth, redstone, view, strip, output,
                tar, smelt);
    }

    private static SmelterLayout withDrawer(boolean compact, int labelRow, int drawerH, int width, int body, int header, Rect title, Rect ore, Rect hearth,
                                            Rect redstone, Rect view, Rect strip, Rect output, @Nullable Rect tar, Rect smelt) {
        Rect drawer = new Rect((width - DRAWER_W) / 2, body - DRAWER_TUCK, DRAWER_W, drawerH);
        int inventoryX = drawer.x() + 8;
        int labelY = drawer.y() + (compact ? 10 : 12);
        int gridY = labelY + (compact ? 10 : 12);
        return new SmelterLayout(compact, labelRow, width, drawer.bottom(), body, header, title, ore, hearth, redstone, view, strip, output, tar,
                smelt, drawer, inventoryX, labelY, gridY, gridY + 58);
    }
}
