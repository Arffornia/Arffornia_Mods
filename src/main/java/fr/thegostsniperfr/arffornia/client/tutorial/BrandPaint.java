package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * The launcher look of the tutorial screens and HUD (owner-approved mockups, Arffornia_Assets {@code ingame-ui-mockup}):
 * flat translucent panels with a cut corner and a plain 1 px edge, pixel icons in rounded tiles, sentence-case labels,
 * the orange block button and chamfered small buttons. No glow, halo or coloured shadow: they look wrong over the
 * game's grass. Sizes are GUI pixels.
 */
public final class BrandPaint {
    public static final int S2 = 0xFF291F2D;
    public static final int S3 = 0xFF352939;
    public static final int WELL = 0xFF120C13;
    public static final int TEXT = 0xFFF2EAEF;
    public static final int MUTED = 0xFFC7B8C4;
    public static final int DIM = 0xFF9C8A97;
    public static final int ACCENT = 0xFFFF9A3C;
    public static final int ORANGE = 0xFFFF7300;
    public static final int GOLD = 0xFFFFCF7A;
    public static final int DEEP = 0xFFB74512;
    public static final int PLUM_850 = 0xFF261D31;
    public static final int ON_ORANGE = 0xFF1A0900;
    /** Panel fills: 86 % over a screen's dimmed world, 78 % for the HUD over the live world. */
    public static final int PANEL = 0xDB1F1722;
    public static final int GLASS = 0xC71F1722;
    /** Over gameplay the held item and the sky move behind the text, so the HUD's glass is nearly solid. */
    public static final int HUD_GLASS = 0xEB1F1722;
    /** The one accent of the look: a thin orange line all round, never on one side, quieter where less matters. */
    public static final int LINE = 0xFFB8683A;
    public static final int EDGE = 0xFF8A5336;
    static final int KEY = 0xFF2A1F2E;
    public static final int ROW = 0xD1291F2D;
    public static final int ROW_ON = 0xEB352939;
    public static final int ROW_EDGE = 0xFF5E4038;
    public static final int ROW_ON_EDGE = 0xFFE07A2C;
    /** Edges of clickable things keep 3:1 against their surface (WCAG 1.4.11), brighter than the mockup's line. */
    public static final int CONTROL_EDGE = ArfKit.CONTROL_BORDER;

    public static final float SIZE = 9;
    private static final int CUT = 5;
    private static final float STRIPE = 3;

    private BrandPaint() {
    }

    // ------------------------------------------------------------------ shapes

    /** A convex polygon whose vertices each carry a colour (x, y pairs; one ARGB per vertex). */
    public static void shade(GuiGraphics g, float[] xy, int[] colours) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 1; i + 1 < colours.length; i++) {
            b.addVertex(m, xy[0], xy[1], 0).setColor(colours[0]);
            b.addVertex(m, xy[2 * i], xy[2 * i + 1], 0).setColor(colours[i]);
            b.addVertex(m, xy[2 * i + 2], xy[2 * i + 3], 0).setColor(colours[i + 1]);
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

    /** A rectangle shading from {@code left} to {@code right}. */
    public static void hGradient(GuiGraphics g, float x, float y, float w, float h, int left, int right) {
        shade(g, new float[] {x, y, x + w, y, x + w, y + h, x, y + h}, new int[] {left, right, right, left});
    }

    /** Top-left and bottom-right corners cut by {@code cut}, the launcher's panel and button shape. */
    public static void cutBox(GuiGraphics g, float x, float y, float w, float h, float cut, int colour) {
        ArfKit.chamfer(g, x, y, w, h, cut, 0, cut, 0, colour);
    }

    /** The 1 px edge of a {@link #cutBox}, drawn inside it. */
    public static void cutEdge(GuiGraphics g, int x, int y, int w, int h, int cut, int colour) {
        g.fill(x + cut, y, x + w, y + 1, colour);
        g.fill(x + w - 1, y + 1, x + w, y + h - cut, colour);
        g.fill(x, y + h - 1, x + w - cut, y + h, colour);
        g.fill(x, y + cut, x + 1, y + h - 1, colour);
        ArfKit.stroke(g, colour, x + 0.5f, y + cut, x + cut, y + 0.5f, 1);
        ArfKit.stroke(g, colour, x + w - 0.5f, y + h - cut, x + w - cut, y + h - 0.5f, 1);
    }

    /** A flat panel: translucent fill, one cut corner top left and bottom right, a plain edge. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, int fill) {
        cutBox(g, x, y, w, h, CUT, fill);
        cutEdge(g, x, y, w, h, CUT, EDGE);
        GuiLint.box(g, "panel", x, y, w, h, EDGE, 0, "", false);
    }

    /** A row inside a panel: a flat plate, lit with an orange edge when it is the current one. */
    public static void row(GuiGraphics g, int x, int y, int w, int h, boolean current, boolean hovered) {
        cutBox(g, x, y, w, h, 4, current || hovered ? ROW_ON : ROW);
        cutEdge(g, x, y, w, h, 4, current ? ROW_ON_EDGE : hovered ? CONTROL_EDGE : ROW_EDGE);
        GuiLint.box(g, "card", x, y, w, h, ROW_EDGE, PLUM_850, "", false);
    }

    /** A pixel icon in the launcher's rounded nav tile; {@code on} is the pick (deep orange). */
    public static void tile(GuiGraphics g, float x, float y, float size, boolean on, ItemStack icon) {
        float r = size >= 30 ? 2 : 1.5f;
        ArfKit.chamfer(g, x, y, size, size, r, r, r, r, on ? 0xFFDF742A : 0xFF3A3043);
        ArfKit.chamfer(g, x + 1, y + 1, size - 2, size - 2, r - 0.5f, r - 0.5f, r - 0.5f, r - 0.5f, on ? DEEP : PLUM_850);
        int px = size >= 34 ? 32 : 16;
        if (icon.is(ModBlocks.SPACE_ELEVATOR.get().asItem())) {
            // Its block model stands taller than an item slot and would spill out of the frame; the flat icon fits it.
            ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/gui/brand/elevator_" + px + ".png");
            g.pose().pushPose();
            g.pose().translate(Math.round(x + (size - px) / 2f), Math.round(y + (size - px) / 2f), 0);
            g.blit(texture, 0, 0, px, px, 0, 0, px, px, px, px);
            g.pose().popPose();
        } else {
            TutorialPaint.item(g, icon, x + size / 2f, y + size / 2f, px);
        }
    }

    /** One texture per drawn size, texel for GUI pixel, so the logo stays crisp at every GUI scale: 10, 22, 27, 30 or 42. */
    public static void logo(GuiGraphics g, int x, int y, int size) {
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/gui/brand/logo_" + size + ".png");
        g.blit(texture, x, y, size, size, 0, 0, size, size, size, size);
    }

    // ------------------------------------------------------------------ text

    /** A small sentence-case label in the medium display face, after the striped hazard mark when {@code mark}. Returns its width. */
    public static float eyebrow(GuiGraphics g, Component text, float x, float top, int colour, boolean mark) {
        float tx = x;
        if (mark) {
            hazard(g, (int) x, (int) (top + (SIZE - 4) / 2f), 11);
            tx += 15;
        }
        return tx - x + ArfKit.text(g, text, ArfKit.Font.UI, SIZE, tx, top, colour, TutorialPaint.Align.LEFT);
    }

    public static float eyebrowWidth(Component text, boolean mark) {
        return (mark ? 15 : 0) + ArfKit.width(text, ArfKit.Font.UI, SIZE);
    }

    /** The website's striped mark, 4 px tall. */
    static void hazard(GuiGraphics g, int x, int y, int w) {
        ArfKit.scissor(g, x, y, x + w, y + 4);
        for (float sx = x - 4; sx < x + w; sx += 4) {
            ArfKit.polygon(g, ORANGE, sx, y + 4, sx + 2, y + 4, sx + 6, y, sx + 4, y);
        }
        g.disableScissor();
    }

    /**
     * The ARFFORNIA wordmark in the launcher's vertical gradient (cream, gold, orange), drawn as clipped bands of one
     * text run. Returns its width.
     */
    public static float wordmark(GuiGraphics g, Component word, float x, float top, float size) {
        float w = ArfKit.text(g, word, ArfKit.Font.DISPLAY, size, x, top, GOLD, TutorialPaint.Align.LEFT);
        float capTop = top + size * 0.15f;
        float capH = size * 0.7f;
        int x1 = (int) Math.floor(x - 2);
        int x2 = (int) Math.ceil(x + w + 2);
        GuiLint.overdraw(true);
        for (int band = (int) Math.floor(top); band < Math.ceil(top + size); band++) {
            float k = TutorialPaint.clamp01((band + 0.5f - capTop) / capH);
            int colour = k < 0.55f ? TitlePainter.lerp(0xFFFFF6EA, GOLD, k / 0.55f) : TitlePainter.lerp(GOLD, ORANGE, (k - 0.55f) / 0.45f);
            ArfKit.scissor(g, x1, band, x2, band + 1);
            TutorialPaint.text(g, word, "display", size, x, top, colour, TutorialPaint.Align.LEFT);
            g.disableScissor();
        }
        GuiLint.overdraw(false);
        return w;
    }

    /** The "your inventory stays safe" line with its check mark. Returns its width. */
    public static float safe(GuiGraphics g, Component text, float x, float top) {
        float cy = top + SIZE / 2f;
        ArfKit.check(g, x + 3, cy, 6, GOLD);
        return 9 + ArfKit.text(g, text, ArfKit.Font.LABEL, SIZE, x + 9, top, TEXT, TutorialPaint.Align.LEFT);
    }

    public static float safeWidth(Component text) {
        return 9 + ArfKit.width(text, ArfKit.Font.LABEL, SIZE);
    }

    // ------------------------------------------------------------------ controls

    /**
     * The launcher's chunky orange block button: a darker base under the face, an arrow before the label. Pressed in
     * by 1 px under the mouse. {@code h} includes the base.
     */
    public static void blockButton(GuiGraphics g, int x, int y, int w, int h, Component label, float size, boolean hovered) {
        int depth = h >= 28 ? 4 : 3;
        int faceH = h - depth;
        int fy = y + (hovered ? 1 : 0);
        cutBox(g, x, y + depth, w, faceH, CUT, 0xFF8F3600);
        cutBox(g, x, fy, w, faceH, CUT, hovered ? 0xFFFF8A1F : ORANGE);
        ArfKit.chamfer(g, x, fy, w, faceH * 0.45f, CUT, 0, 0, 0, hovered ? 0x40FFB36B : 0x80FF9A3C);
        float labelW = ArfKit.width(label, ArfKit.Font.DISPLAY, size);
        float arrow = 5;
        float left = x + (w - labelW - arrow - 6) / 2f;
        float cy = fy + faceH / 2f;
        ArfKit.polygon(g, ON_ORANGE, left, cy - 3.5f, left + arrow, cy, left, cy + 3.5f);
        ArfKit.centredText(g, label, ArfKit.Font.DISPLAY, size, left + arrow + 6, fy, faceH, ON_ORANGE, TutorialPaint.Align.LEFT);
        GuiLint.box(g, "button", x, y, w, h, ORANGE, PLUM_850, label.getString(), true);
    }

    public static int blockButtonWidth(Component label, float size) {
        return (int) Math.ceil(ArfKit.width(label, ArfKit.Font.DISPLAY, size) + 5 + 6 + (size >= 12 ? 32 : 25));
    }

    /** A small chamfered button: orange when primary, a dark plate with a control edge otherwise. */
    public static void button(GuiGraphics g, int x, int y, int w, int h, Component label, boolean primary, boolean hovered, boolean active) {
        int text;
        int edge;
        if (!active) {
            cutBox(g, x, y, w, h, 4, S2);
            cutEdge(g, x, y, w, h, 4, ROW_EDGE);
            text = DIM;
            edge = ROW_EDGE;
        } else if (primary) {
            cutBox(g, x, y, w, h, 4, hovered ? 0xFFFF8A1F : ORANGE);
            ArfKit.chamfer(g, x, y, w, h * 0.45f, 4, 0, 0, 0, hovered ? 0x40FFB36B : 0x80FF9A3C);
            text = ON_ORANGE;
            edge = ORANGE;
        } else {
            cutBox(g, x, y, w, h, 4, hovered ? 0xF2453848 : 0xD9352939);
            cutEdge(g, x, y, w, h, 4, hovered ? ArfKit.CONTROL_BORDER | 0xFF000000 : CONTROL_EDGE);
            text = TEXT;
            edge = CONTROL_EDGE;
        }
        Component shown = ArfKit.fit(label, ArfKit.Font.DISPLAY, SIZE, w - 8);
        ArfKit.centredText(g, shown, ArfKit.Font.DISPLAY, SIZE, x + w / 2f, y, h, text, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "button", x, y, w, h, edge, PLUM_850, label.getString(), active);
    }

    public static int buttonWidth(Component label) {
        return (int) Math.ceil(ArfKit.width(label, ArfKit.Font.DISPLAY, SIZE) + 18);
    }

    /** A key cap such as {@code Ctrl + U}: a dark plate, a light edge, a darker lower lip. Returns its width. */
    public static int kbd(GuiGraphics g, Component key, int x, int y, int colour) {
        int w = kbdWidth(key);
        int h = 13;
        ArfKit.chamfer(g, x, y, w, h, 1.5f, 1.5f, 1.5f, 1.5f, 0xFF564857);
        ArfKit.chamfer(g, x + 1, y + 1, w - 2, h - 2, 1, 1, 1, 1, S3);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x59000000);
        ArfKit.centredText(g, key, ArfKit.Font.DISPLAY, SIZE, x + w / 2f, y, h, colour, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "keycap", x, y, w, h, 0xFF564857, PLUM_850, key.getString(), false);
        return w;
    }

    public static int kbdWidth(Component key) {
        return (int) Math.ceil(ArfKit.width(key, ArfKit.Font.DISPLAY, SIZE) + 8);
    }

    /** A tab as a pill with pointed ends: orange when selected. */
    public static void chip(GuiGraphics g, int x, int y, int w, int h, Component label, boolean selected, boolean hovered) {
        float[] shape = {x + 4, y, x + w - 4, y, x + w, y + h / 2f, x + w - 4, y + h, x + 4, y + h, x, y + h / 2f};
        ArfKit.polygon(g, selected ? ORANGE : hovered ? S3 : 0xE6291F2D, shape);
        if (selected) {
            ArfKit.polygon(g, 0x80FF9A3C, x + 4, y, x + w - 4, y, x + w - 4 + 4 * 0.9f, y + h * 0.45f, x + 0.4f, y + h * 0.45f);
        } else {
            ArfKit.stroke(g, hovered ? CONTROL_EDGE : 0xFF4B3F4E, x + 4, y + h - 0.5f, x + w - 4, y + h - 0.5f, 1);
        }
        ArfKit.centredText(g, ArfKit.fit(label, ArfKit.Font.DISPLAY, SIZE, w - 10), ArfKit.Font.DISPLAY, SIZE, x + w / 2f, y, h,
                selected ? ON_ORANGE : hovered ? TEXT : MUTED, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "tab", x, y, w, h, selected ? ORANGE : MUTED, PLUM_850, label.getString(), true);
    }

    public static int chipWidth(Component label) {
        return (int) Math.ceil(ArfKit.width(label, ArfKit.Font.DISPLAY, SIZE) + 16);
    }

    /** A small label on a gold-to-orange (or flat) plate with a pointed right end. Returns its width. */
    public static int badge(GuiGraphics g, Component text, int x, int y, int left, int right) {
        int w = badgeWidth(text);
        int h = 13;
        shade(g, new float[] {x, y, x + w - 3, y, x + w, y + h / 2f, x + w - 3, y + h, x, y + h},
                new int[] {left, TitlePainter.lerp(left, right, (w - 3f) / w), right, TitlePainter.lerp(left, right, (w - 3f) / w), left});
        ArfKit.centredText(g, text, ArfKit.Font.DISPLAY, SIZE, x + 5, y, h, ON_ORANGE, TutorialPaint.Align.LEFT);
        GuiLint.box(g, "badge", x, y, w, h, right, PLUM_850, text.getString(), false);
        return w;
    }

    public static int badgeWidth(Component text) {
        return (int) Math.ceil(ArfKit.width(text, ArfKit.Font.DISPLAY, SIZE) + 11);
    }

    /** A 3 px progress bar: a dark well and its gold-to-orange fill under the stripes of the launcher. */
    public static void bar(GuiGraphics g, float x, float y, float w, float h, float fraction) {
        g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), WELL);
        float fw = w * TutorialPaint.clamp01(fraction);
        if (fw > 0) {
            hGradient(g, x, y, fw, h, GOLD, ORANGE);
            stripes(g, x, y, fw, h);
        }
    }

    /** The slanted shade the launcher lays over a filled bar. */
    public static void stripes(GuiGraphics g, float x, float y, float w, float h) {
        if (w < 1) {
            return;
        }
        ArfKit.scissor(g, (int) x, (int) y, (int) Math.ceil(x + w), (int) Math.ceil(y + h));
        for (float sx = x - h; sx < x + w; sx += 2 * STRIPE) {
            ArfKit.polygon(g, 0x523C1400, sx, y + h, sx + STRIPE, y + h, sx + STRIPE + h, y, sx + h, y);
        }
        g.disableScissor();
    }

    /** The tracker's step segments: done and current in the gold-to-orange fill, the rest dim. */
    public static void segments(GuiGraphics g, float x, float y, float w, int current, int total) {
        if (total <= 0) {
            return;
        }
        float gap = 2;
        float seg = (w - gap * (total - 1)) / total;
        for (int i = 0; i < total; i++) {
            float sx = x + i * (seg + gap);
            if (i + 1 <= current) {
                hGradient(g, sx, y, seg, 3, GOLD, ORANGE);
                stripes(g, sx, y, seg, 3);
            } else {
                ArfKit.chamfer(g, sx, y, seg, 3, 0, 0, 0, 0, 0xFF4A3A50);
            }
        }
    }
}
