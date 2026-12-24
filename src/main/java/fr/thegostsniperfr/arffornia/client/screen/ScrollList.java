package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Rows seen through a window that moves one row at a time, with the wheel or by its bar on the right. In the panel's own pixels. */
final class ScrollList {
    static final int BAR_W = 4;
    private static final int MIN_THUMB = 10;
    private int x, y, w, visible, rowH, rows;
    private int first;
    private boolean isDragged;

    void place(int x, int y, int w, int visible, int rowH, int rows) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.visible = visible;
        this.rowH = rowH;
        this.rows = rows;
        scrollTo(first);
    }

    void scrollTo(int row) {
        first = Mth.clamp(row, 0, Math.max(0, rows - visible));
    }

    /** Brings {@code row} into view. */
    void reveal(int row) {
        scrollTo(row < first ? row : Math.max(first, row - visible + 1));
    }

    boolean scrolls() {
        return rows > visible;
    }

    int first() {
        return first;
    }

    int end() {
        return Math.min(rows, first + visible);
    }

    /** Where {@code row} is drawn, or -1 out of view. */
    int rowY(int row) {
        return row < first || row >= end() ? -1 : y + (row - first) * rowH;
    }

    private int height() {
        return visible * rowH;
    }

    boolean contains(double px, double py) {
        return px >= x && px < x + w && py >= y && py < y + height();
    }

    boolean scrolled(double px, double py, double by) {
        if (!scrolls() || !contains(px, py)) {
            return false;
        }
        scrollTo(first - (int) Math.signum(by));
        return true;
    }

    boolean pressed(double px, double py) {
        isDragged = scrolls() && contains(px, py) && px >= x + w - BAR_W - 1;
        return isDragged && dragged(py);
    }

    boolean dragged(double py) {
        isDragged &= scrolls();
        if (isDragged) {
            scrollTo((int) Math.round((py - y - thumb() / 2.0) / (height() - thumb()) * (rows - visible)));
        }
        return isDragged;
    }

    void released() {
        isDragged = false;
    }

    private int thumb() {
        return Math.max(MIN_THUMB, height() * visible / rows);
    }

    void renderBar(GuiGraphics g) {
        if (scrolls()) {
            int left = x + w - BAR_W, top = y + (height() - thumb()) * first / (rows - visible);
            g.fill(left, y, left + BAR_W, y + height(), ArfKit.WELL);
            g.fill(left, top, left + BAR_W, top + thumb(), isDragged ? ArfKit.GOLD : ArfKit.CONTROL_BORDER);
        }
    }
}
