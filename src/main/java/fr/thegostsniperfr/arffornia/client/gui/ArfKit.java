package fr.thegostsniperfr.arffornia.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.BrandPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * The in-game component kit in the website's art direction ({@link ArfTokens}): chamfered plum panels, orange primary
 * buttons, bordered secondary and ghost buttons, underlined tabs, wells for slots and gauges, badges and key caps.
 * Positions and sizes are GUI pixels on a 4 px grid (slot geometry keeps vanilla's 18 px pitch). Shapes are drawn as
 * polygons and text with the TTF families at the oversample tier of its physical size ({@link TutorialPaint}), so both
 * stay sharp at every GUI scale and at 4K. Every box is reported to {@link GuiLint} when the lint runs.
 */
public final class ArfKit {
    /** Text sizes (em, GUI pixels): nothing below {@link #CAPTION}, 18 px tall at GUI scale 2 (rulebook GUI-08). */
    public static final float CAPTION = 9;
    public static final float BODY = 10;
    public static final float TITLE = 12;
    public static final float DISPLAY = 14;

    public static final int GRID = ArfTokens.SPACE_1;
    public static final int SIDEBAR_W = 72;
    public static final int SIDEBAR_H = 32;
    public static final int PAD = ArfTokens.SPACE_2;
    public static final int CUT = ArfTokens.RADIUS_SM;
    /** The cut of a screen panel's two big corners. */
    public static final int CORNER = ArfTokens.RADIUS_MD;
    public static final int BUTTON_H = 20;
    public static final int TAB_H = 16;
    public static final int SLOT = 18;

    /** Borders that identify a control: 3:1 against {@link ArfTokens#SURFACE} (WCAG 1.4.11). */
    public static final int CONTROL_BORDER = ArfTokens.PLUM_500;
    public static final int WELL = ArfTokens.PLUM_950;
    public static final int PANEL_FILL = 0xF5000000 | (ArfTokens.SURFACE & 0xFFFFFF);
    public static final int GOLD = 0xFFFFCF7A;
    /** The danger red lifted for text: {@link ArfTokens#STATE_DANGER} is 4.1:1 as text on the surface, this 7.9:1 on {@link #DANGER_PLATE}. */
    public static final int DANGER_TEXT = 0xFFFF9DA0;
    /** The fill of a card or chip that shows what stops a machine. */
    public static final int DANGER_PLATE = 0xFF3A1820;
    /** A tank of tar, and its lit top line: 3.5:1 on {@link #WELL}. */
    public static final int TAR = 0xFF7A6248;
    public static final int TAR_HI = 0xFFA08462;
    public static final int SHADOW = 0x8C000000;

    public enum Variant { PRIMARY, SECONDARY, GHOST }

    public enum Font {
        DISPLAY("display"), UI("ui"), LABEL("label"), BODY("body"), STRONG("strong"),
        /** Instrument Sans, for reading: the machine guide and the title menu. */
        TEXT("text"), TEXT_STRONG("text_strong"),
        /** Barlow Condensed, for the one main button of a screen. */
        ACTION("action");

        final String family;

        Font(String family) {
            this.family = family;
        }
    }

    /**
     * The family {@code text} is drawn in when a screen asks for {@code family} at {@code size}: a medium weight is a hair thin
     * beside Minecraft's own letters, so under {@link #TITLE} its heavier sister takes over, and a counter ("1 / 5") is
     * in the square bold face. The guide's {@link Font#TEXT} stays as it is: beside names in {@link Font#TEXT_STRONG}, its weight tells the two apart.
     * The reading faces keep their own for it: what a player types is measured piece by piece. Every text of the kit is measured and drawn through here.
     */
    public static String family(String text, String family, float size) {
        if (size < TITLE) {
            switch (family) {
                case "ui":
                    return Font.DISPLAY.family;
                case "body":
                    return Font.LABEL.family;
                default:
            }
        }
        return isCounter(text) ? Font.DISPLAY.family : family;
    }

    /** Two numbers around a slash and nothing else, thousands spaces included. */
    static boolean isCounter(String text) {
        int slash = text.indexOf('/');
        return slash > 0 && slash == text.lastIndexOf('/') && isNumber(text, 0, slash) && isNumber(text, slash + 1, text.length());
    }

    private static boolean isNumber(String text, int from, int to) {
        boolean hasDigit = false;
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (!Character.isDigit(c) && !Character.isSpaceChar(c)) {
                return false;
            }
            hasDigit |= Character.isDigit(c);
        }
        return hasDigit;
    }

    private ArfKit() {
    }

    // ------------------------------------------------------------------ shapes

    /** A convex polygon (x, y pairs) in one colour, rasterised at the window's resolution. */
    public static void polygon(GuiGraphics g, int colour, float... xy) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 2; i + 3 < xy.length; i += 2) {
            b.addVertex(m, xy[0], xy[1], 0).setColor(colour);
            b.addVertex(m, xy[i], xy[i + 1], 0).setColor(colour);
            b.addVertex(m, xy[i + 2], xy[i + 3], 0).setColor(colour);
        }
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var mesh = b.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
    }

    /** A straight stroke {@code width} wide from (x1, y1) to (x2, y2). */
    public static void stroke(GuiGraphics g, int colour, float x1, float y1, float x2, float y2, float width) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        polygon(g, colour, x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny);
    }

    /** A check mark {@code size} GUI px wide centred on (cx, cy): no kit font has one, and a fallback bitmap glyph is resampled. */
    public static void check(GuiGraphics g, float cx, float cy, float size, int colour) {
        float width = Math.max(1.5f, size * 0.18f);
        float kx = cx - size * 0.12f, ky = cy + size * 0.28f;
        stroke(g, colour, cx - size * 0.45f, cy, kx, ky, width);
        stroke(g, colour, kx, ky, cx + size * 0.45f, cy - size * 0.32f, width);
    }

    /** A rectangle with its corners cut: top-left, top-right, bottom-right, bottom-left. */
    public static void chamfer(GuiGraphics g, float x, float y, float w, float h, float tl, float tr, float br, float bl, int colour) {
        polygon(g, colour, x + tl, y, x + w - tr, y, x + w, y + tr, x + w, y + h - br, x + w - br, y + h, x + bl, y + h, x, y + h - bl, x, y + tl);
    }

    private static final float INSET = (float) (Math.sqrt(2) - 1);

    /** {@link #chamfer} with a one pixel border of {@code border}. */
    public static void framed(GuiGraphics g, float x, float y, float w, float h, float tl, float tr, float br, float bl, int border, int fill) {
        chamfer(g, x, y, w, h, tl, tr, br, bl, border);
        chamfer(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, tl - INSET), Math.max(0, tr - INSET), Math.max(0, br - INSET), Math.max(0, bl - INSET), fill);
    }

    // ------------------------------------------------------------------ text

    /** Text with the top of its em box at {@code top}, snapped to the physical pixel grid. Returns its width. */
    public static float text(GuiGraphics g, Component text, Font font, float size, float x, float top, int argb, TutorialPaint.Align align) {
        GuiLint.align(align.name().toLowerCase(java.util.Locale.ROOT));
        return TutorialPaint.text(g, text, font.family, size, x, top, argb, align);
    }

    public static float width(Component text, Font font, float size) {
        return TutorialPaint.width(text, font.family, size);
    }

    public static List<FormattedText> wrap(Component text, Font font, float size, float maxWidth, int maxLines) {
        List<FormattedText> all = TutorialPaint.wrap(text, font.family, size, maxWidth, Integer.MAX_VALUE);
        if (all.size() > maxLines) {
            GuiLint.truncated(text.getString(), "body");
            return all.subList(0, maxLines);
        }
        return all;
    }

    public static float lines(GuiGraphics g, List<FormattedText> lines, float size, float lineHeight, float x, float top, int argb) {
        return TutorialPaint.lines(g, lines, size, lineHeight, x, top, argb, TutorialPaint.Align.LEFT);
    }

    /** Text whose capitals (or, for a label of signs only, its signs) are vertically centred in a box of height {@code h} starting at {@code y}. */
    public static float centredText(GuiGraphics g, Component text, Font font, float size, float x, float y, float h, int argb,
                                    TutorialPaint.Align align) {
        float lift = FontMetrics.signLift(text.getString(), font == Font.DISPLAY || font == Font.UI) * size;
        return text(g, text, font, size, x, y + (h - size) / 2f - lift, argb, align);
    }

    /** A scissor in the current pose: vanilla's ignores it, so a {@link FitScreen} would clip in the wrong place. */
    public static void scissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
        Vector3f a = g.pose().last().pose().transformPosition(new Vector3f(x1, y1, 0));
        Vector3f b = g.pose().last().pose().transformPosition(new Vector3f(x2, y2, 0));
        g.enableScissor(Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
    }

    /**
     * Where a container panel's top goes so it clears the icon sidebar FTB Library draws at the top left of container
     * screens, when the screen has the room.
     */
    public static int clearOfSidebar(int left, int top, int imageHeight, int screenHeight) {
        if (left >= SIDEBAR_W || top >= SIDEBAR_H) {
            return top;
        }
        return Math.max(top, Math.min(SIDEBAR_H, screenHeight - imageHeight));
    }

    /** Shortens {@code text} with an ellipsis until it fits {@code maxWidth}. */
    public static Component fit(Component text, Font font, float size, float maxWidth) {
        if (width(text, font, size) <= maxWidth) {
            return text;
        }
        String s = text.getString();
        GuiLint.truncated(s, "label");
        while (s.length() > 1 && width(Component.translatable("gui.arffornia.ellipsis", s), font, size) > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return Component.translatable("gui.arffornia.ellipsis", s.stripTrailing()).withStyle(text.getStyle());
    }

    // ------------------------------------------------------------------ components

    /** A screen's panel: the outer {@link #frame} with the two big corners cut and ticked in orange, as on the website and the launcher. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        frame(g, x, y, w, h, CORNER, 2, CORNER, 2);
        cornerTicks(g, x, y, w, h);
    }

    /** The orange ticks on the cut top-left and bottom-right corners of a {@link #frame}. */
    public static void cornerTicks(GuiGraphics g, int x, int y, int w, int h) {
        stroke(g, ArfTokens.ACCENT, x + 1.5F, y + CORNER + 0.5F, x + CORNER + 0.5F, y + 1.5F, 1);
        stroke(g, ArfTokens.ACCENT, x + w - CORNER - 0.5F, y + h - 1.5F, x + w - 1.5F, y + h - CORNER - 0.5F, 1);
    }

    /**
     * A screen's outer frame: a hard 2 px drop shadow, a near-black outline, the quiet border ring and the panel fill,
     * with its corners cut.
     */
    public static void frame(GuiGraphics g, int x, int y, int w, int h, float tl, float tr, float br, float bl) {
        chamfer(g, x + 2, y + 2, w, h, tl, tr, br, bl, SHADOW);
        chamfer(g, x, y, w, h, tl, tr, br, bl, ArfTokens.PLUM_950);
        framed(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, tl - INSET), Math.max(0, tr - INSET), Math.max(0, br - INSET), Math.max(0, bl - INSET),
                ArfTokens.BORDER, PANEL_FILL);
        GuiLint.box(g, "panel", x, y, w, h, ArfTokens.BORDER, 0, "", false);
    }

    /** A raised card inside a panel; {@code accent} is the colour of its edge, 0 for the plain one. */
    public static void card(GuiGraphics g, int x, int y, int w, int h, boolean hovered, int accent) {
        framed(g, x, y, w, h, 0, CUT, 0, CUT, accent != 0 ? accent : hovered ? CONTROL_BORDER : ArfTokens.BORDER, ArfTokens.SURFACE_RAISED);
        GuiLint.box(g, "card", x, y, w, h, ArfTokens.BORDER, ArfTokens.SURFACE, "", false);
    }

    /**
     * A panel header: the title in the display family and an optional subtitle under it, from {@code y}. Returns its
     * height, a multiple of the grid.
     */
    public static int header(GuiGraphics g, int x, int y, int w, Component title, Component subtitle) {
        return header(g, x, y, w, w, title, subtitle);
    }

    /** A header whose subtitle runs under whatever sits right of the title, {@code subtitleWidth} wide. */
    public static int header(GuiGraphics g, int x, int y, int w, int subtitleWidth, Component title, Component subtitle) {
        text(g, fit(title, Font.DISPLAY, DISPLAY, w), Font.DISPLAY, DISPLAY, x, y, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        if (subtitle == null || subtitle.getString().isEmpty()) {
            return 20;
        }
        text(g, fit(subtitle, Font.BODY, CAPTION, subtitleWidth), Font.BODY, CAPTION, x, y + 20, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        return 32;
    }

    /** A section label: small caps-free label in the muted colour. */
    public static void label(GuiGraphics g, Component text, int x, int y, int maxWidth) {
        text(g, fit(text, Font.LABEL, CAPTION, maxWidth), Font.LABEL, CAPTION, x, y, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
    }

    /**
     * A button in the website's style: chamfered top-left and bottom-right. Primary is the orange gradient with dark
     * text; secondary a raised plum plate with a control border; ghost only the border. Disabled buttons keep a legible
     * label on a flat plate.
     */
    public static void button(GuiGraphics g, int x, int y, int w, int h, Component label, Variant variant, boolean hovered, boolean active) {
        int text = buttonPlate(g, x, y, w, h, label, variant, hovered, active);
        Component shown = fit(label, Font.UI, BODY, w - (w >= 40 ? 2 * PAD : 4));
        centredText(g, shown, Font.UI, BODY, x + w / 2f, y, h, text, TutorialPaint.Align.CENTER);
    }

    /** A {@link #button} without its label. Returns the colour the label takes. */
    public static int buttonPlate(GuiGraphics g, int x, int y, int w, int h, Component label, Variant variant, boolean hovered, boolean active) {
        int text;
        int boundary;
        if (!active) {
            framed(g, x, y, w, h, CUT, 0, CUT, 0, ArfTokens.BORDER, ArfTokens.SURFACE);
            text = ArfTokens.TEXT_MUTED;
            boundary = ArfTokens.BORDER;
        } else if (variant == Variant.PRIMARY) {
            chamfer(g, x, y, w, h, CUT, 0, CUT, 0, hovered ? ArfTokens.ACCENT_HOVER : ArfTokens.ACCENT);
            if (!hovered) {
                chamfer(g, x, y, w, h / 2f, CUT, 0, 0, 0, 0x40FFFFFF);
            }
            text = ArfTokens.ON_ACCENT;
            boundary = ArfTokens.ACCENT;
        } else {
            int fill = variant == Variant.SECONDARY ? (hovered ? ArfTokens.PLUM_700 : ArfTokens.SURFACE_RAISED) : (hovered ? ArfTokens.SURFACE_RAISED : 0);
            framed(g, x, y, w, h, CUT, 0, CUT, 0, hovered ? ArfTokens.PLUM_300 : CONTROL_BORDER, fill == 0 ? ArfTokens.SURFACE : fill);
            text = variant == Variant.GHOST && !hovered ? ArfTokens.TEXT_MUTED : ArfTokens.TEXT;
            boundary = CONTROL_BORDER;
        }
        GuiLint.box(g, "button", x, y, w, h, boundary, ArfTokens.SURFACE, label.getString(), active);
        return text;
    }

    /** The width a button needs for {@code label}, rounded up to the grid. */
    public static int buttonWidth(Component label) {
        return snap(width(label, Font.UI, BODY) + 2 * ArfTokens.SPACE_3);
    }

    /** One tab: the label, and under it the orange rule when selected. Returns its width. */
    public static int tab(GuiGraphics g, int x, int y, Component label, boolean selected, boolean hovered) {
        int w = tabWidth(label);
        tab(g, x, y, w, label, selected, hovered);
        return w;
    }

    public static int tabWidth(Component label) {
        return snap(width(label, Font.UI, BODY) + 2 * ArfTokens.SPACE_3);
    }

    /** A tab of a given width (rows of tabs stretched to a panel). */
    public static void tab(GuiGraphics g, int x, int y, int w, Component label, boolean selected, boolean hovered) {
        centredText(g, fit(label, Font.UI, BODY, w - 4), Font.UI, BODY, x + w / 2f, y, TAB_H - 2, tabPlate(g, x, y, w, label, selected, hovered),
                TutorialPaint.Align.CENTER);
    }

    /** A {@link #tab} without its label. Returns the colour the label takes. */
    public static int tabPlate(GuiGraphics g, int x, int y, int w, Component label, boolean selected, boolean hovered) {
        if (selected || hovered) {
            g.fill(x, y, x + w, y + TAB_H, selected ? ArfTokens.SURFACE_RAISED : 0x80000000 | (ArfTokens.SURFACE_RAISED & 0xFFFFFF));
        }
        if (selected || hovered) {
            g.fill(x, y + TAB_H - 2, x + w, y + TAB_H, selected ? ArfTokens.ACCENT : CONTROL_BORDER);
        }
        GuiLint.box(g, "tab", x, y, w, TAB_H, selected ? ArfTokens.ACCENT : ArfTokens.TEXT_MUTED, ArfTokens.SURFACE, label.getString(), true);
        return selected || hovered ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED;
    }

    /** The rule under a tab row, from {@code x} to {@code x + w}. */
    public static void tabRule(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y + TAB_H - 1, x + w, y + TAB_H, ArfTokens.BORDER);
    }

    /** {@link GuiGraphics#fill(int, int, int, int, int)}: left, top, right, bottom, colour. */
    interface Fill {
        void fill(int left, int top, int right, int bottom, int colour);
    }

    static void paintWell(Fill canvas, int x, int y, int w, int h) {
        canvas.fill(x, y, x + w, y + h, ArfTokens.PLUM_700);
        canvas.fill(x + 1, y + 1, x + w - 1, y + h - 1, WELL);
    }

    /** A recessed well: slots, gauges, fields. */
    public static void well(GuiGraphics g, int x, int y, int w, int h) {
        paintWell(g::fill, x, y, w, h);
        GuiLint.box(g, "well", x, y, w, h, ArfTokens.PLUM_700, ArfTokens.SURFACE, "", false);
    }

    static void paintSlot(Fill canvas, int slotX, int slotY, int ring) {
        canvas.fill(slotX - 1, slotY - 1, slotX + SLOT, slotY + SLOT, ring);
        canvas.fill(slotX, slotY, slotX + SLOT - 1, slotY + SLOT - 1, WELL);
    }

    /**
     * The frame of a vanilla slot whose item sits at ({@code slotX}, {@code slotY}). It is one pixel wider than the
     * {@link #SLOT} pitch, so two slots side by side share one border line, as thin between them as around them.
     */
    public static void slot(GuiGraphics g, int slotX, int slotY) {
        slot(g, slotX, slotY, ArfTokens.PLUM_700);
    }

    /** {@link #slot} with a border of {@code ring}: draw it after its neighbours, whose shared line it recolours. */
    public static void slot(GuiGraphics g, int slotX, int slotY, int ring) {
        paintSlot(g::fill, slotX, slotY, ring);
        GuiLint.box(g, "slot", slotX - 1, slotY - 1, SLOT + 1, SLOT + 1, ring, ArfTokens.SURFACE, "", false);
    }

    /** A plate over the inside of a slot, up to its border. */
    public static void slotPlate(GuiGraphics g, int slotX, int slotY, int colour) {
        g.fill(slotX, slotY, slotX + SLOT - 1, slotY + SLOT - 1, colour);
    }

    /** A horizontal progress bar: a well and its gold-to-orange fill, ends cut like the website's meters. */
    public static void progress(GuiGraphics g, int x, int y, int w, int h, float fraction) {
        float cut = h / 2f;
        chamfer(g, x, y, w, h, cut, cut, cut, cut, ArfTokens.PLUM_700);
        chamfer(g, x + 1, y + 1, w - 2, h - 2, cut - 1, cut - 1, cut - 1, cut - 1, WELL);
        float k = TutorialPaint.clamp01(fraction);
        if (k > 0) {
            float fw = Math.max(h, (w - 2) * k);
            chamfer(g, x + 1, y + 1, fw, h - 2, cut - 1, cut - 1, cut - 1, cut - 1, ArfTokens.ACCENT);
            chamfer(g, x + 1, y + 1, fw, (h - 2) / 2f, cut - 1, cut - 1, 0, 0, 0x50FFCF7A);
            BrandPaint.stripes(g, x + cut, y + 1, fw - 2 * (cut - 1) - 1, h - 2);
        }
        GuiLint.box(g, "progress", x, y, w, h, ArfTokens.PLUM_700, ArfTokens.SURFACE, "", false);
    }

    /** A vertical gauge filling from the bottom, in {@code colour}. */
    public static void gauge(GuiGraphics g, int x, int y, int w, int h, float fraction, int colour) {
        well(g, x, y, w, h);
        int filled = Math.round((h - 2) * TutorialPaint.clamp01(fraction));
        if (filled > 0) {
            g.fill(x + 1, y + h - 1 - filled, x + w - 1, y + h - 1, colour);
            g.fill(x + 1, y + h - 1 - filled, x + 2, y + h - 1, 0x40FFFFFF);
        }
    }

    /** A small pill with dark text: {@code colour} is the fill. Returns its width. */
    public static int badge(GuiGraphics g, Component text, int x, int y, int colour) {
        int w = badgeWidth(text);
        int h = 12;
        chamfer(g, x, y, w, h, 3, 3, 3, 3, colour);
        centredText(g, text, Font.LABEL, CAPTION, x + w / 2f, y, h, ArfTokens.ON_ACCENT, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "badge", x, y, w, h, colour, ArfTokens.SURFACE, text.getString(), false);
        return w;
    }

    public static int badgeWidth(Component text) {
        return snap(width(text, Font.LABEL, CAPTION) + ArfTokens.SPACE_3);
    }

    /** A key cap such as {@code Ctrl + U}: dark plate, control border, the key in accent. Returns its width. */
    public static int keyCap(GuiGraphics g, Component key, int x, int y) {
        int w = snap(width(key, Font.LABEL, CAPTION) + ArfTokens.SPACE_2);
        int h = 12;
        framed(g, x, y, w, h, 2, 2, 2, 2, CONTROL_BORDER, ArfTokens.PLUM_900);
        centredText(g, key, Font.LABEL, CAPTION, x + w / 2f, y, h, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "keycap", x, y, w, h, CONTROL_BORDER, ArfTokens.SURFACE, key.getString(), false);
        return w;
    }

    public static int keyCapWidth(Component key) {
        return snap(width(key, Font.LABEL, CAPTION) + ArfTokens.SPACE_2);
    }

    /** Frames for every active slot of a container screen whose image starts at ({@code left}, {@code top}). */
    public static void slots(GuiGraphics g, int left, int top, List<net.minecraft.world.inventory.Slot> slots) {
        for (var slot : slots) {
            if (slot.isActive()) {
                slot(g, left + slot.x, top + slot.y);
            }
        }
    }

    /** A container screen's title, in its image's coordinates. */
    public static void containerTitle(GuiGraphics g, Component title, int x, int y, int maxWidth) {
        text(g, fit(title, Font.UI, BODY, maxWidth), Font.UI, BODY, x, y, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
    }

    /** Rounds a length up to the 4 px grid. */
    public static int snap(float length) {
        return (int) Math.ceil(length / GRID) * GRID;
    }

    /** Rounds a GUI coordinate to the nearest physical pixel. */
    public static float pixel(float v) {
        double scale = FitScale.pixelScale();
        return (float) (Math.round(v * scale) / scale);
    }
}
