package fr.thegostsniperfr.arffornia.client.screen.title;

/**
 * The hexagonal block plate of one tile, drawn as shapes so that its slanted edges are smooth at every window size. Its
 * stage stands between {@link #base} and {@link #lip}. Lengths are plate pixels, {@code u} design pixels each.
 */
record TitlePlate(TitlePen pen, float cx, float cy, float w, float h, float u, Look look) {
    /** What a tile looks like: a thin orange line marks Play and the chosen tile, lighter stone the chosen one. */
    enum Look {
        STONE(false, false, false), CHOSEN(true, true, false), PLAY(true, false, false), OFF(false, false, true), OFF_CHOSEN(false, true, true);

        private final boolean orange, light, grey;

        Look(boolean orange, boolean light, boolean grey) {
            this.orange = orange;
            this.light = light;
            this.grey = grey;
        }
    }

    private static final int OUTLINE = 0xff100a12, LINE = 0xffff8a26, SHADOW = 0x69060307, RECESS_TOP = 0xff241a28, RECESS_MIDDLE = 0xff41303a, RECESS_BOTTOM = 0xff4a3336;
    /** Insets of the line, the stone rim, the groove inside it and the recess. */
    private static final float LINE_AT = 0.75f, RIM_AT = 1.5f, GROOVE_AT = 4.5f, RECESS_AT = 5.25f;
    private static final float LIP = 45;
    private static final int[] LEFT = { 0, 5 }, BOTTOM = { 5, 4 }, RIGHT = { 4, 3 };

    void shadow() {
        pen.poly(SHADOW, hexagon(0, 8));
    }

    /** The mark around a tile chosen with the keyboard, {@code depth} plate pixels of thickness under the plate. */
    void ring(float depth, int argb) {
        pen.poly(argb, body(-3, depth));
        pen.poly(OUTLINE, body(-1.5f, depth));
    }

    void base(float depth) {
        pen.poly(OUTLINE, body(0, depth));
        if (depth > 0) {
            side(LEFT, depth, tone(0x2b2030, 0x3a2c40, 0x2c2731));
            side(RIGHT, depth, tone(0x211825, 0x2c2131, 0x211d25));
            side(BOTTOM, depth, tone(0x261c2b, 0x33273a, 0x27222b));
        }
        pen.poly(OUTLINE, hexagon(0, 0));
        if (look.orange) pen.poly(LINE, hexagon(LINE_AT, 0));
        float rim = rimAt();
        pen.poly(stone(), hexagon(rim, 0));
        int light = tone(0x8d7894, 0xb39bbb, 0x857d8c), dark = tone(0x33273a, 0x43344b, 0x36313b);
        for (int edge = 0; edge < 6; edge++) band(edge, rim, rim + 0.75f, edge < 3 ? light : dark);
        joints();
        pen.poly(OUTLINE, hexagon(GROOVE_AT, 0));
        int middle = look.grey ? 0xff2c2730 : RECESS_MIDDLE, bottom = look.grey ? 0xff352f39 : RECESS_BOTTOM, top = look.grey ? 0xff1f1b22 : RECESS_TOP;
        pen.shade(new int[] { middle, top, top, middle, bottom, bottom }, hexagon(RECESS_AT, 0));
    }

    /** The name plate in front of the stage. {@code sheet} holds its stone at ({@code column}, {@code row}), 0 when it is not loaded. */
    void lip(int sheet, float sheetSize, int column, int row) {
        float shade = half(LIP) - RECESS_AT * 1.118f;
        pen.gradient(cx - shade * u, top(LIP - 3), 2 * shade * u, 3 * u, 0x00080409, 0xb0080409, false);
        pen.poly(OUTLINE, front(0));
        if (look.orange) pen.poly(LINE, front(LINE_AT));
        float rim = rimAt();
        pen.poly(stone(), front(rim));
        int dark = tone(0x33273a, 0x43344b, 0x36313b);
        pen.poly(dark, front(GROOVE_AT));
        pen.poly(tone(0x382a3d, 0x4a3a51, 0x37323c), front(RECESS_AT));
        for (int y = (int) LIP; y < h - RECESS_AT - 1; y++) {
            // Whole rows of stone, their ends under the rim's inner edge.
            float x = half(y + 1) - RECESS_AT * 1.118f - 0.5f, left = column + w / 2 - x, right = column + w / 2 + x;
            pen.image(sheet, cx - x * u, top(y), 2 * x * u, u, left / sheetSize, (row + y) / sheetSize, right / sheetSize, (row + y + 1) / sheetSize, look.grey ? 0.5f : 1);
        }
        if (look.light) pen.poly(0x18ffe9d8, front(RECESS_AT));
        for (int edge = 3; edge < 6; edge++) band(edge, rim, rim + 0.75f, dark, LIP);
        joints(LIP);
        float across = half(LIP) - RIM_AT;
        pen.rect(cx - across * u, top(LIP), 2 * across * u, 0.75f * u, tone(0x8d7894, 0xb39bbb, 0x857d8c));
    }

    private float rimAt() {
        return look.orange ? RIM_AT : LINE_AT;
    }

    private int stone() {
        return tone(0x4b3b51, 0x65516d, 0x4f4956);
    }

    private int tone(int plain, int light, int grey) {
        return 0xff000000 | (look.grey ? grey : look.light ? light : plain);
    }

    /** The y of a height from the plate's top. */
    private float top(float y) {
        return cy + (y - h / 2) * u;
    }

    /** Half the width at a height from the plate's top: the slanted edges go one pixel sideways every two rows. */
    private float half(float y) {
        return w / 2 - Math.abs(y - h / 2) / 2;
    }

    /** From the left corner clockwise, {@code inset} inside every edge. */
    private float[] hexagon(float inset, float down) {
        float hh = h / 2 - inset, mw = w / 2 - inset * 1.118f, tw = mw - hh / 2;
        return place(down, -mw, 0, -tw, -hh, tw, -hh, mw, 0, tw, hh, -tw, hh);
    }

    /** The outline of the plate and its thickness, none while the plate rises into place from below. */
    private float[] body(float inset, float depth) {
        if (depth <= 0) return hexagon(inset, 0);
        float hh = h / 2 - inset, mw = w / 2 - inset * 1.118f, tw = mw - hh / 2;
        return place(0, -mw, 0, -tw, -hh, tw, -hh, mw, 0, mw, depth, tw, hh + depth, -tw, hh + depth, -mw, depth);
    }

    /** The part of the hexagon from the lip's top down. */
    private float[] front(float inset) {
        float hh = h / 2 - inset, mw = w / 2 - inset * 1.118f, tw = mw - hh / 2, y = LIP - h / 2, lw = mw - y / 2;
        return place(0, -lw, y, lw, y, tw, hh, -tw, hh);
    }

    private float[] place(float down, float... xy) {
        for (int i = 0; i < xy.length; i += 2) {
            xy[i] = cx + xy[i] * u;
            xy[i + 1] = cy + (xy[i + 1] + down) * u;
        }
        return xy;
    }

    private void side(int[] edge, float depth, int argb) {
        float[] p = hexagon(LINE_AT, 0);
        float x0 = p[2 * edge[0]], y0 = p[2 * edge[0] + 1], x1 = p[2 * edge[1]], y1 = p[2 * edge[1] + 1];
        pen.poly(argb, x0, y0, x1, y1, x1, y1 + depth * u, x0, y0 + depth * u);
    }

    private void band(int edge, float from, float to, int argb) {
        band(edge, from, to, argb, 0);
    }

    /** A strip along one edge, between two insets, below {@code fromTop}. */
    private void band(int edge, float from, float to, int argb, float fromTop) {
        float[] a = fromTop == 0 ? hexagon(from, 0) : frontCorners(from), b = fromTop == 0 ? hexagon(to, 0) : frontCorners(to);
        int i = edge, j = (edge + 1) % 6;
        pen.poly(argb, a[2 * i], a[2 * i + 1], a[2 * j], a[2 * j + 1], b[2 * j], b[2 * j + 1], b[2 * i], b[2 * i + 1]);
    }

    /** {@link #front} numbered like {@link #hexagon}: its upper corners stand for the left and right ones. */
    private float[] frontCorners(float inset) {
        float[] f = front(inset);
        return new float[] { f[0], f[1], f[0], f[1], f[2], f[3], f[2], f[3], f[4], f[5], f[6], f[7] };
    }

    private void joints() {
        joints(0);
    }

    /** The joints between the rim's stones, 16 plate pixels apart. */
    private void joints(float fromTop) {
        int argb = tone(0x3a2d40, 0x4c3c54, 0x3d3843);
        float from = RIM_AT + 0.75f, to = GROOVE_AT, line = 0.75f;
        for (int at = -16; at <= 16; at += 16) {
            if (fromTop == 0) pen.rect(cx + (at - line / 2) * u, top(from), line * u, (to - from) * u, argb);
            pen.rect(cx + (at - line / 2) * u, top(h - to), line * u, (to - from) * u, argb);
            if (h / 2 + at < fromTop) continue;
            float x = half(h / 2 + at), outer = x - from * 1.118f, inner = x - to * 1.118f;
            pen.rect(cx - outer * u, top(h / 2 + at - line / 2), (outer - inner) * u, line * u, argb);
            pen.rect(cx + inner * u, top(h / 2 + at - line / 2), (outer - inner) * u, line * u, argb);
        }
    }
}
