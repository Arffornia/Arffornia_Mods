package fr.thegostsniperfr.arffornia.client.screen.title;

import fr.thegostsniperfr.arffornia.client.screen.title.TitlePen.Align;

/**
 * What the title screen draws around its menu. The loading window before it shares the place behind and its dust, so that
 * one opens where the other stood; the brand, the raised blocks and the footer are the title's own. No Minecraft class
 * here: the early loading window compiles a copy of this file.
 */
final class TitleScenery {
    /** System property: {@code System.nanoTime()} of the loading window's first picture, the clock of everything that moves by itself. */
    static final String CLOCK_START = "arffornia.earlywindow.start";
    /** System property: {@code System.nanoTime()} when the title screen is ready behind the loading window, a second before that one fades. */
    static final String MENU_READY = "arffornia.earlywindow.ready";
    /** The second at which a player who turned movement off sees the place. */
    static final float STILL_AT = 7.3f;
    static final int NIGHT = 0x0f0a10, INK = 0xfff2eaef, MUTED = 0xffd3c6d0, ORANGE = 0xffff7300, AMBER = 0xffff9a3c;
    /** Outline, face, light edge, dark edge of the small raised blocks. */
    static final int[] KEY = { 0xff100a12, 0xff33273a, 0xff75637d, 0xff1f1722 }, LIT = { 0xff2a1002, 0xffff8a26, 0xffffd79a, 0xffb84f04 };
    static final String WORD = "word.png";
    /** The brand: the wordmark under the small line over it, and that line's size, letter spacing and start after its chevrons. */
    static final float WORD_DOWN = 45, EYEBROW = 22, EYEBROW_LEAST = 11, EYEBROW_TRACKING = 0.12f, EYEBROW_RIGHT = 58;
    private static final float WORD_HEIGHT = 92;

    /** The texture of a file of {@code textures/gui/title/menu/}, 0 when it is not there. */
    interface Pictures {
        int id(String file);
    }

    private TitleScenery() {}

    static void night(TitlePen c, TitleLayout layout) {
        c.rect(0, 0, layout.width(), layout.height(), 0xff000000 | NIGHT);
    }

    /**
     * Two depths: the place slides a little ({@code slideX}, {@code slideY} from -1 to 1), the objects close to the viewer slide more. {@code lift} 1 is the loading window's framing, closer and with the
     * main machine in the middle over its texts; 0 is the title screen's. */
    static void place(TitlePen c, TitleLayout layout, String name, TitleArt.Place p, Pictures pictures, float slideX, float slideY, float lift, boolean still, float t, float alpha) {
        int back = pictures.id(name + ".jpg");
        if (back == 0 || alpha <= 0) return;
        float w = layout.width() * layout.k(), h = layout.height() * layout.k(), scale = Math.max(h / p.h(), w / p.w()) * (1.035f + 0.4f * lift), margin = 0.007f * p.w() * scale;
        float unit = p.w() / 2592f, sway = still ? 0 : (float) Math.sin(t / 9);
        float focus = layout.width() > 2200 ? 0.47f : 0.275f, middle = (h - p.h() * scale) / 2;
        float left = clamp(w * (focus + (0.5f - focus) * lift) - p.focus() * p.w() * scale, w - p.w() * scale + margin, -margin), top = middle * (1 + 0.95f * lift);
        float keepK = c.k, keepX = c.ox, keepY = c.oy;
        c.k = scale;
        c.ox = left - (slideX * 14 + sway * 4) * unit * scale;
        c.oy = top - slideY * 8 * unit * scale;
        c.image(back, 0, 0, p.w(), p.h(), alpha);
        for (int i = 0; i < p.regions().size(); i++) {
            strip(c, pictures.id(name + "_" + i + ".jpg"), p.regions().get(i), 0, 0, 1, t, alpha);
        }
        smoke(c, p, t, alpha);
        if (p.near() != null) {
            c.ox -= (slideX * 24 + sway * 5) * unit * scale;
            c.oy -= slideY * 12 * unit * scale;
            c.image(pictures.id(name + "_near.png"), p.near().x(), p.near().y(), p.near().w(), p.near().h(), alpha);
        }
        c.k = keepK;
        c.ox = keepX;
        c.oy = keepY;
    }

    /** One frame of a moving part, a pixel in from its cell so that neighbours do not bleed in. */
    static void strip(TitlePen c, int id, TitleArt.Strip s, float x, float y, float scale, float t, float alpha) {
        int frame = s.frame(t), column = frame % s.cols(), row = frame / s.cols();
        float w = s.w() * s.cols(), h = s.h() * s.rows(), u = column * s.w(), v = row * s.h();
        c.image(id, x + (s.x() + 1) * scale, y + (s.y() + 1) * scale, (s.w() - 2) * scale, (s.h() - 2) * scale,
                (u + 1) / w, (v + 1) / h, (u + s.w() - 1) / w, (v + s.h() - 1) / h, alpha);
    }

    private static void smoke(TitlePen c, TitleArt.Place p, float t, float alpha) {
        for (int j = 0; j < p.smoke().size(); j++) {
            float[] s = p.smoke().get(j);
            for (int i = 0; i < 8; i++) {
                float v = (i + hash(i, j) * 0.6f) / 8 + t * 0.13f, q = v % 1, unit = s[2], size = unit * (0.1f + q * 0.26f) * (0.7f + 0.6f * hash(i, (int) v));
                float x = s[0] + (hash(i, (int) v + j) - 0.5f) * unit * 0.4f * (0.3f + q) + q * q * unit * 0.7f, y = s[1] - q * unit * 2.6f, e = size / 2;
                float a = 0.3f * alpha * clamp(q * 7, 0, 1) * (float) Math.pow(1 - q, 1.3), grey = 74 + 76 * q;
                c.poly(smoke(grey * 1.25f, a), x, y - e, x + size, y, x, y + e, x - size, y);
                c.poly(smoke(grey * 0.8f, a), x - size, y, x, y + e, x, y + e + size, x - size, y + size);
                c.poly(smoke(grey, a), x + size, y, x, y + e, x, y + e + size, x + size, y + size);
            }
        }
    }

    private static int smoke(float grey, float alpha) {
        int v = Math.min(255, Math.round(grey));
        return TitlePen.alpha(alpha, v << 16 | Math.round(v * 0.95f) << 8 | v);
    }

    /** Darkens the place where the title screen's texts stand; {@code strength} 1 is that screen's own. */
    static void veil(TitlePen c, TitleLayout layout, float strength) {
        if (strength <= 0) return;
        float w = layout.width(), h = layout.height(), m = layout.menuX() - 440;
        float middle = layout.menuY();
        c.gradient(0, 0, 1000, h, night(0.5f * strength), night(0), true);
        c.glow(240, middle, 760, NIGHT, 0.56f * strength);
        c.glow(420, middle, 520, NIGHT, 0.44f * strength);
        c.gradient(m - 260, 0, 420, h, night(0), night(0.36f * strength), true);
        c.gradient(m + 160, 0, w - m - 160, h, night(0.36f * strength), night(0.42f * strength), true);
        c.gradient(0, h - 220, w, 220, night(0), night(0.9f * strength), false);
    }

    /** Warm specks that rise over the place. */
    static void dust(TitlePen c, TitleLayout layout, float t) {
        float w = layout.width(), h = layout.height();
        for (int i = 0; i < 26; i++) {
            float u = (hash(i, 1) + t * (0.008f + 0.01f * hash(i, 2))) % 1, size = hash(i, 4) > 0.7f ? 5 : 3;
            c.rect(hash(i, 3) * w + (float) Math.sin(t * 0.3 + i) * 26, (1 - u) * h, size, size, TitlePen.alpha(0.34f * (float) Math.sin(u * Math.PI), 0xffd6a0));
        }
    }

    static int night(float alpha) {
        return TitlePen.alpha(alpha, NIGHT);
    }

    /** Runs {@code draw} at the left column's scale. */
    static void column(TitlePen c, TitleLayout layout, Runnable draw) {
        c.scaled(TitleLayout.MARGIN, layout.columnTop(), layout.columnScale(), draw);
    }

    /** The chevrons, the line over the wordmark and the wordmark. In the {@link #column}. */
    static void brand(TitlePen c, TitleLayout layout, String eyebrow, int[] word, Pictures pictures) {
        float x = TitleLayout.MARGIN, y = layout.columnTop();
        // In a tiny window this line, held at a readable size, would run into the tiles.
        boolean fits = layout.k() >= 0.3f;
        for (int i = 0; fits && i < 3; i++) c.poly(ORANGE, x + i * 14 + 8, y - 8, x + i * 14 + 17, y - 8, x + i * 14 + 8, y + 8, x + i * 14 - 1, y + 8);
        if (fits) c.text(eyebrow, TitlePen.DISPLAY, EYEBROW, layout.atLeast(EYEBROW_LEAST), x + EYEBROW_RIGHT, y, AMBER, Align.LEFT, EYEBROW_TRACKING, 0);
        c.glow(x + wordWidth(word), y - 20, 300, NIGHT, 0.7f);
        c.image(pictures.id(WORD), x - 3, y + WORD_DOWN, wordWidth(word), WORD_HEIGHT, 1);
    }

    static float wordWidth(int[] word) {
        return WORD_HEIGHT * word[0] / word[1];
    }

    /** A raised block with one pixel cut at each corner, like the game's buttons. */
    static void block(TitlePen c, float x, float y, float w, float h, int[] colours) {
        float u = Math.min(3, h / 8);
        c.rect(x + u, y, w - 2 * u, h, colours[0]);
        c.rect(x, y + u, w, h - 2 * u, colours[0]);
        c.rect(x + u, y + u, w - 2 * u, h - 2 * u, colours[1]);
        c.rect(x + u, y + u, w - 2 * u, u * 0.75f, colours[2]);
        c.rect(x + u, y + h - 1.75f * u, w - 2 * u, u * 0.75f, colours[3]);
    }

    static void disclaimer(TitlePen c, TitleLayout layout, String text) {
        c.text(text, TitlePen.BODY, 17, layout.atLeast(10), TitleLayout.MARGIN, layout.height() - 20 - Math.max(26, layout.atLeast(11) / layout.k()), MUTED, Align.LEFT);
    }

    static float hash(int i, int j) {
        double v = Math.sin(i * 127.1 + j * 311.7 + 17.3) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
