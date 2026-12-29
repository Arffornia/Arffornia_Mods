package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.Arrays;

/**
 * Shapes, pictures and texts in physical pixels, given in design pixels through {@link #k}, {@link #ox} and {@link #oy};
 * colours are ARGB. No Minecraft class here: the early loading window compiles a copy of this file with its own pen.
 */
abstract class TitlePen {
    enum Align { LEFT, CENTER, RIGHT }

    static final String DISPLAY = "display", BODY = "text", STRONG = "text_strong";

    float k, ox, oy;

    /** Physical corners, one colour each. */
    abstract void triangle(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2);

    /** Physical corners: upper left, lower left, lower right, upper right. A picture of id 0 is not there: nothing is drawn. */
    abstract void quad(int id, float[] xy, float u0, float v0, float u1, float v1, float alpha);

    /** One line, its capitals centred on {@code y}; {@code min} physical pixels an em at least, {@code tracking} in em, {@code shadow} ARGB or 0. */
    abstract void text(String text, String family, float size, float min, float x, float y, int argb, Align align, float tracking, int shadow);

    float x(float v) {
        return ox + v * k;
    }

    float y(float v) {
        return oy + v * k;
    }

    /** Runs {@code draw} with everything {@code scale} times as large around the design point (x, y). */
    void scaled(float x, float y, float scale, Runnable draw) {
        float keepK = k, keepX = ox, keepY = oy;
        ox += x * k * (1 - scale);
        oy += y * k * (1 - scale);
        k *= scale;
        draw.run();
        k = keepK;
        ox = keepX;
        oy = keepY;
    }

    void text(String text, String family, float size, float min, float x, float y, int argb, Align align) {
        text(text, family, size, min, x, y, argb, align, 0, 0);
    }

    /** A convex polygon, x and y pairs. */
    void poly(int argb, float... xy) {
        int[] colours = new int[xy.length / 2];
        Arrays.fill(colours, argb);
        shade(colours, xy);
    }

    /** A convex polygon with one colour a corner. Its edges fade out over one physical pixel: Minecraft draws without multisampling. */
    void shade(int[] colours, float... xy) {
        int n = colours.length;
        float[] in = new float[2 * n], out = new float[2 * n];
        float area = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += xy[2 * i] * xy[2 * j + 1] - xy[2 * j] * xy[2 * i + 1];
        }
        float side = Math.signum(area);
        for (int i = 0; i < n; i++) {
            int before = (i + n - 1) % n, after = (i + 1) % n;
            float ax = xy[2 * i] - xy[2 * before], ay = xy[2 * i + 1] - xy[2 * before + 1], bx = xy[2 * after] - xy[2 * i], by = xy[2 * after + 1] - xy[2 * i + 1];
            float a = (float) Math.hypot(ax, ay), b = (float) Math.hypot(bx, by);
            float nx = side * (ay / a + by / b), ny = -side * (ax / a + bx / b);
            // Half a pixel off both edges; a sharp corner is held to two pixels.
            float reach = 0.5f / Math.max(0.25f, 1 + (ax * bx + ay * by) / (a * b));
            float px = x(xy[2 * i]), py = y(xy[2 * i + 1]);
            in[2 * i] = px - nx * reach;
            in[2 * i + 1] = py - ny * reach;
            out[2 * i] = px + nx * reach;
            out[2 * i + 1] = py + ny * reach;
        }
        for (int i = 1; i + 1 < n; i++) {
            triangle(in[0], in[1], colours[0], in[2 * i], in[2 * i + 1], colours[i], in[2 * i + 2], in[2 * i + 3], colours[i + 1]);
        }
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n, from = colours[i] & 0xffffff, to = colours[j] & 0xffffff;
            triangle(in[2 * i], in[2 * i + 1], colours[i], out[2 * i], out[2 * i + 1], from, out[2 * j], out[2 * j + 1], to);
            triangle(in[2 * i], in[2 * i + 1], colours[i], out[2 * j], out[2 * j + 1], to, in[2 * j], in[2 * j + 1], colours[j]);
        }
    }

    void rect(float x, float y, float w, float h, int argb) {
        gradient(x, y, w, h, argb, argb, false);
    }

    void gradient(float x, float y, float w, float h, int from, int to, boolean horizontal) {
        float x0 = Math.round(x(x)), x1 = Math.round(x(x + w)), y0 = Math.round(y(y)), y1 = Math.round(y(y + h));
        int right = horizontal ? to : from, left = horizontal ? from : to;
        triangle(x0, y0, from, x1, y0, right, x1, y1, to);
        triangle(x0, y0, from, x1, y1, to, x0, y1, left);
    }

    /** A soft patch: {@code alpha} of the colour in the middle, nothing at {@code r}, no visible edge. */
    void glow(float cx, float cy, float r, int rgb, float alpha) {
        int rings = 10, sides = 48;
        for (int i = 0; i < rings; i++) {
            int inner = ringColour(rgb, alpha, i / (float) rings), outer = ringColour(rgb, alpha, (i + 1) / (float) rings);
            float r0 = r * k * i / rings, r1 = r * k * (i + 1) / rings, px = x(cx), py = y(cy);
            for (int j = 0; j < sides; j++) {
                double a = Math.PI * 2 * j / sides, b = Math.PI * 2 * (j + 1) / sides;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
                triangle(px + ca * r0, py + sa * r0, inner, px + ca * r1, py + sa * r1, outer, px + cb * r1, py + sb * r1, outer);
                triangle(px + ca * r0, py + sa * r0, inner, px + cb * r1, py + sb * r1, outer, px + cb * r0, py + sb * r0, inner);
            }
        }
    }

    private static int ringColour(int rgb, float alpha, float u) {
        return alpha(alpha * (1 - u * u * (3 - 2 * u)), rgb);
    }

    /** The part (u0, v0)-(u1, v1) of a picture. */
    void image(int id, float x, float y, float w, float h, float u0, float v0, float u1, float v1, float alpha) {
        float x0 = x(x), y0 = y(y), x1 = x(x + w), y1 = y(y + h);
        quad(id, new float[] { x0, y0, x0, y1, x1, y1, x1, y0 }, u0, v0, u1, v1, alpha);
    }

    void image(int id, float x, float y, float w, float h, float alpha) {
        image(id, x, y, w, h, 0, 0, 1, 1, alpha);
    }

    /** The corners, for {@link #quad}, of a {@code w} x {@code h} physical pixel picture turned around (cx, cy). */
    static float[] turned(float cx, float cy, float w, float h, float degrees) {
        float hw = w / 2, hh = h / 2, c = (float) Math.cos(Math.toRadians(degrees)), n = (float) Math.sin(Math.toRadians(degrees));
        float[] corners = { -hw, -hh, -hw, hh, hw, hh, hw, -hh }, xy = new float[8];
        for (int i = 0; i < 8; i += 2) {
            xy[i] = cx + corners[i] * c - corners[i + 1] * n;
            xy[i + 1] = cy + corners[i] * n + corners[i + 1] * c;
        }
        return xy;
    }

    static int alpha(float a, int rgb) {
        return Math.round(Math.max(0, Math.min(1, a)) * 255) << 24 | rgb & 0xffffff;
    }
}
