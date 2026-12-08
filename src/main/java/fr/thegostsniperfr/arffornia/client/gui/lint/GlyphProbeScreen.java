package fr.thegostsniperfr.arffornia.client.gui.lint;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * A lint-only page of one kit font family on a flat background: ascender words and a pangram at the kit's text sizes,
 * so the lint can compare every drawn copy of a letter with the others.
 */
final class GlyphProbeScreen extends Screen {
    static final String PREFIX = "glyph_probe_";
    private static final List<String> LINES = List.of("only base hold bdfhklt", "The quick brown fox", "jumps over the lazy dog");
    private static final float[] SIZES = {ArfKit.CAPTION, ArfKit.BODY, ArfKit.TITLE, ArfKit.DISPLAY};
    private static final float LINE = 1.35f;

    private final ArfKit.Font family;

    GlyphProbeScreen(String family) {
        super(Component.literal("glyph probe " + family));
        this.family = ArfKit.Font.valueOf(family.toUpperCase(Locale.ROOT));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, ArfTokens.PLUM_950);
        float y = 4;
        for (float size : SIZES) {
            for (String line : LINES) {
                ArfKit.text(g, Component.literal(line), family, size, 6, y, ArfTokens.PLUM_50, TutorialPaint.Align.LEFT);
                y += size * LINE;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
