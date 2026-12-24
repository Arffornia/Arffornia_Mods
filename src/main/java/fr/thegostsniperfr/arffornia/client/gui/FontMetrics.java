package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.screen.title.TitleFonts;

/**
 * Where glyph ink lands relative to a draw origin, in font units (the TTF families are declared at {@link TitleFonts#EM}).
 * Vanilla puts every glyph's baseline {@link #BASELINE} units under the origin, bitmap or TTF alike: right for the 9 px
 * bitmap font, whose capitals fill the 7 units above it, but a 12-unit TTF then rises 1.4 units above its origin and
 * leaves its lower half empty. {@link #ORIGIN_DROP} moves the origin so the capitals sit in the middle of the em box.
 */
public final class FontMetrics {
    public static final float BASELINE = 7f;
    public static final float BITMAP_CAP_HEIGHT = 7f;
    /** Chakra Petch, Montserrat and Barlow Condensed: cap height 700 of 1000 units per em. Instrument Sans has 720, too close to tell. */
    public static final float TTF_CAP_HEIGHT = 0.7f * TitleFonts.EM;
    public static final float ORIGIN_DROP = TitleFonts.EM / 2 - (BASELINE - TTF_CAP_HEIGHT / 2);
    /** Height of the math axis (the middle of + and the minus sign) over the baseline, in em: Chakra Petch's sits low. */
    public static final float CHAKRA_PETCH_MATH_AXIS = 0.264f;
    public static final float MONTSERRAT_MATH_AXIS = 0.35f;

    /**
     * How far (em) to raise a label of signs only (+, minus, x) so its ink, centred on the family's math axis rather
     * than on the capitals, sits in the middle of the em box. 0 for text with a letter or digit.
     */
    public static float signLift(String text, boolean chakraPetch) {
        if (text.codePoints().anyMatch(Character::isLetterOrDigit)) {
            return 0;
        }
        return TTF_CAP_HEIGHT / TitleFonts.EM / 2 - (chakraPetch ? CHAKRA_PETCH_MATH_AXIS : MONTSERRAT_MATH_AXIS);
    }

    private FontMetrics() {
    }
}
