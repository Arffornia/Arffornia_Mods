package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The metal plates of the machine guide: two cut corners, a fine edge and a dark thickness underneath. The sign over a
 * machine being built and its key hints are made of them. Sizes are GUI pixels.
 */
public final class ArfPlate {
    public static final int EDGE = 0xFF6D5C73;
    public static final int EDGE_WRONG = 0xFFFF8D88;
    public static final int EDGE_DONE = 0xFFE9DDE5;
    public static final int TITLE = 0xFFFFF6EA;
    public static final int TEXT = 0xFFF2EAEF;
    public static final int SOFT = 0xFFD3C6D1;
    public static final int SOFT_WRONG = 0xFFFFB5B1;
    public static final int SOFT_DONE = 0xFFFFD9A8;
    public static final int LACKING = ArfKit.GOLD;
    public static final int GAUGE = 0xFFFF8A24;
    public static final int GAUGE_WELL = 0xFF0D080E;
    public static final int CROSS = 0xFFFF5A55;
    public static final float KEY_H = 16;
    public static final float HINT_H = KEY_H + 6;
    private static final int TOP = 0xF52B2030;
    private static final int BOTTOM = 0xF51D151F;
    private static final int THICKNESS = 0xD90B070C;
    private static final int KEY_FILL = 0xFF3A2C3E;
    public static final int KEY_EDGE = 0xFF75667A;
    private static final int BUTTON_SIDE = 0xFF150E17;
    private static final float LINE = 0.75F;
    /** Over items, which {@link GuiGraphics#renderItem} draws at a depth of 150 and up. */
    private static final float OVER_ITEMS = 300;

    private ArfPlate() {
    }

    /** The thinnest line that is a whole number of physical pixels, close to three quarters of a GUI pixel. */
    private static float line() {
        return Math.max(1 / (float) FitScale.pixelScale(), ArfKit.pixel(LINE));
    }

    public static void plate(GuiGraphics g, float x, float y, float w, float h, float cut, int edge) {
        float line = line();
        float inner = cut - line * 0.4F;
        ArfKit.chamfer(g, x, y + 1.5F, w, h, cut, 0, cut, 0, THICKNESS);
        ArfKit.chamfer(g, x, y, w, h, cut, 0, cut, 0, edge);
        float left = x + line, top = y + line, right = x + w - line, bottom = y + h - line;
        BrandPaint.shade(g, new float[]{left + inner, top, right, top, right, bottom - inner, right - inner, bottom, left, bottom, left, top + inner},
                new int[]{TOP, TOP, BOTTOM, BOTTOM, BOTTOM, TOP});
        GuiLint.box(g, "panel", x, y, w, h, edge, 0, "", false);
    }

    /** A square-cornered box with the thinnest border. */
    public static void box(GuiGraphics g, float x, float y, float w, float h, int edge, int fill) {
        float line = line();
        ArfKit.chamfer(g, x, y, w, h, 0, 0, 0, 0, edge);
        ArfKit.chamfer(g, x + line, y + line, w - 2 * line, h - 2 * line, 0, 0, 0, 0, fill);
    }

    /** The thinnest border, over what is already drawn there. */
    public static void frame(GuiGraphics g, float x, float y, float w, float h, int colour) {
        float line = line();
        ArfKit.chamfer(g, x, y, w, line, 0, 0, 0, 0, colour);
        ArfKit.chamfer(g, x, y + h - line, w, line, 0, 0, 0, 0, colour);
        ArfKit.chamfer(g, x, y, line, h, 0, 0, 0, 0, colour);
        ArfKit.chamfer(g, x + w - line, y, line, h, 0, 0, 0, 0, colour);
    }

    /** The square an item of a recipe sits in. */
    public static void slot(GuiGraphics g, float x, float y, float size, boolean isLit) {
        square(g, x, y, size, isLit, line());
    }

    /** A {@link #slot} of a grid at a pitch of {@code size - 1}: the border is one GUI pixel, the line it shares with the next cell. */
    public static void gridCell(GuiGraphics g, float x, float y, float size, boolean isLit) {
        square(g, x, y, size, isLit, 1);
    }

    private static void square(GuiGraphics g, float x, float y, float size, boolean isLit, float line) {
        int edge = isLit ? 0xFFFFD9A0 : 0xFF57465C;
        ArfKit.chamfer(g, x, y, size, size, 0, 0, 0, 0, edge);
        ArfKit.chamfer(g, x + line, y + line, size - 2 * line, size - 2 * line, 0, 0, 0, 0, isLit ? 0xFF5A4660 : 0xFF3A2C3E);
        GuiLint.box(g, "slot", x, y, size, size, edge, 0, "", false);
    }

    /** How many of an item, in the corner at (right, bottom), over the item. */
    public static void count(GuiGraphics g, int count, float right, float bottom) {
        Component text = Component.translatable("gui.arffornia.plan.count", count);
        float width = ArfKit.width(text, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION);
        g.pose().pushPose();
        g.pose().translate(0, 0, OVER_ITEMS);
        ArfKit.chamfer(g, right - width - 2, bottom - 9, width + 2, 9, 0, 0, 0, 0, 0xD9120C13);
        ArfKit.centredText(g, text, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, right - 1, bottom - 9, 9, 0xFFFFFFFF, TutorialPaint.Align.RIGHT);
        GuiLint.box(g, "badge", right - width - 2, bottom - 9, width + 2, 9, 0xFFFFFFFF, 0xD9120C13, text.getString(), false);
        g.pose().popPose();
    }

    /** A raised button: a face on a dark thickness, pushed down when {@code isPressed}. */
    public static void button(GuiGraphics g, float x, float y, float w, float h, Component label, boolean isPressed, boolean isLit) {
        face(g, x, y, w, h, label, isPressed, isLit, true);
    }

    /** The handle of a slider: it looks like a button, but the click belongs to the whole slider. */
    public static void knob(GuiGraphics g, float x, float y, float w, float h, Component label, boolean isPressed, boolean isLit) {
        face(g, x, y, w, h, label, isPressed, isLit, false);
    }

    private static void face(GuiGraphics g, float x, float y, float w, float h, Component label, boolean isPressed, boolean isLit, boolean isClickTarget) {
        int edge = isPressed ? 0xFFB9A7BE : isLit ? 0xFF9D8BA3 : KEY_EDGE;
        int top = isPressed ? 0xFF7A6680 : isLit ? 0xFF5A4660 : 0xFF46364B;
        int bottom = isPressed ? 0xFF6B586F : isLit ? 0xFF443349 : 0xFF35283A;
        float down = isPressed ? 2 : 0;
        float face = h - 3;
        ArfKit.chamfer(g, x, y, w, h, 3, 0, 3, 0, BUTTON_SIDE);
        BrandPaint.shade(g, new float[]{x + 3, y + down, x + w, y + down, x + w, y + down + face - 3, x + w - 3, y + down + face, x, y + down + face, x, y + down + 3},
                new int[]{top, top, bottom, bottom, bottom, top});
        ArfKit.chamfer(g, x + 3, y + down, w - 3, line(), 0, 0, 0, 0, edge);
        ArfKit.centredText(g, label, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + w / 2, y + down, face, isPressed ? 0xFFFFFFFF : TEXT, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "button", x, y + down, w, face, edge, 0, label.getString(), isClickTarget);
    }

    public static int buttonWidth(Component label) {
        return (int) Math.ceil(ArfKit.width(label, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION)) + 10;
    }

    public static void gauge(GuiGraphics g, float x, float y, float w, float h, float fraction) {
        ArfKit.chamfer(g, x, y, w, h, 0, 0, 0, 0, GAUGE_WELL);
        float filled = ArfKit.pixel(w * TutorialPaint.clamp01(fraction));
        if (filled > 0) {
            ArfKit.chamfer(g, x, y, filled, h, 0, 0, 0, 0, GAUGE);
            BrandPaint.stripes(g, x, y, filled, h);
        }
        GuiLint.box(g, "progress", x, y, w, h, GAUGE_WELL, 0, "", false);
    }

    /** Crosses out the item drawn in the square of side {@code size} at (x, y). */
    public static void crossOut(GuiGraphics g, float x, float y, float size) {
        g.pose().pushPose();
        g.pose().translate(0, 0, OVER_ITEMS);
        ArfKit.stroke(g, CROSS, x + 1, y + 1, x + size - 1, y + size - 1, 2);
        ArfKit.stroke(g, CROSS, x + size - 1, y + 1, x + 1, y + size - 1, 2);
        g.pose().popPose();
    }

    /** A small triangle pointing right, centred on (cx, cy). */
    public static void arrow(GuiGraphics g, float cx, float cy) {
        ArfKit.polygon(g, SOFT, cx - 2, cy - 3.5F, cx + 2.5F, cy, cx - 2, cy + 3.5F);
    }

    // ------------------------------------------------------------------ key hints

    /** The two clicks of a building player are drawn as a mouse; a rebound key keeps its own name. */
    public static Component keyName(KeyMapping mapping) {
        int button = mapping.getKey().getValue();
        if (mapping.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE && button <= GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return KeyText.mouse(button == GLFW.GLFW_MOUSE_BUTTON_LEFT);
        }
        return mapping.getTranslatedKeyMessage();
    }

    public static float keyWidth(Component key) {
        return Math.max(11, ArfKit.width(key, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION) + 8);
    }

    /** A key cap {@link #KEY_H} high, its lip along the bottom. */
    public static void key(GuiGraphics g, Component key, float x, float y) {
        float w = keyWidth(key);
        float line = line();
        ArfKit.chamfer(g, x, y, w, KEY_H, 0, 0, 0, 0, KEY_EDGE);
        ArfKit.chamfer(g, x + line, y + line, w - 2 * line, KEY_H - line - 2.5F, 0, 0, 0, 0, KEY_FILL);
        ArfKit.centredText(g, key, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + w / 2, y, KEY_H - 2, TEXT, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "keycap", x, y, w, KEY_H - 2, KEY_EDGE, 0, key.getString(), false);
    }

    public static float hintWidth(Component key, Component action) {
        return 12 + keyWidth(key) + 4 + ArfKit.width(action, ArfKit.Font.TEXT, ArfKit.CAPTION);
    }

    /** One key and what it does, on a dark strip centred on the window with its bottom at {@code bottom}. */
    public static void hint(GuiGraphics g, Component key, Component action, float bottom) {
        Minecraft minecraft = Minecraft.getInstance();
        float keyWidth = keyWidth(key);
        float w = hintWidth(key, action);
        float h = HINT_H;
        float x = ArfKit.pixel((minecraft.getWindow().getGuiScaledWidth() - w) / 2);
        float y = bottom - h;
        float line = line();
        ArfKit.chamfer(g, x, y, w, h, 0, 0, 0, 0, 0xFF57465C);
        ArfKit.chamfer(g, x + line, y + line, w - 2 * line, h - 2 * line, 0, 0, 0, 0, 0xFF1B131D);
        GuiLint.box(g, "panel", x, y, w, h, 0xFF57465C, 0, "", false);
        key(g, key, x + 6, y + 3);
        ArfKit.centredText(g, action, ArfKit.Font.TEXT, ArfKit.CAPTION, x + 6 + keyWidth + 4, y, h, TEXT, TutorialPaint.Align.LEFT);
    }
}
