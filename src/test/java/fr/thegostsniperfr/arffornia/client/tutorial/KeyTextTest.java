package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyTextTest {
    @Test
    void aMixedCaseMappingIsAPlaceholder() {
        Matcher matcher = KeyText.PLACEHOLDER.matcher("%key:key.jei.showRecipe% on it shows the recipe");

        assertTrue(matcher.find());
        assertEquals("key.jei.showRecipe", matcher.group(2));
    }

    @Test
    void aLowerCaseMappingStillMatches() {
        Matcher matcher = KeyText.PLACEHOLDER.matcher("Press %key:key.arffornia.open_graph%");

        assertTrue(matcher.find());
        assertEquals("key.arffornia.open_graph", matcher.group(2));
    }

    @Test
    void aMissingMappingReadsAsWords() {
        assertEquals("Show Recipe", KeyText.humanize("key.jei.showRecipe"));
    }

    private static String expanded(String text, Object... args) {
        return KeyText.expand(Component.translatableWithFallback("test.arffornia.none", text, args)).getString().replace('\u00A0', ' ').replaceAll(" +", " ").trim();
    }

    @Test
    void aCapAndAnArgumentInOneLineBothShow() {
        assertEquals("Open it again: Esc , then My path", expanded("Open it again: %cap:Esc%, then %s", Component.literal("My path")));
    }

    @Test
    void numberedArgumentsKeepTheirOrder() {
        assertEquals("C : second, first", expanded("%cap:C%: %2$s, %1$s", "first", "second"));
    }

    @Test
    void aMouseButtonLeavesRoomForItsIconAndNoWord() {
        assertEquals("the crate", expanded("%mouse:right% the crate"));
    }

    @Test
    void aTextWithoutKeysIsLeftAsItIs() {
        Component text = Component.literal("No key here");

        assertSame(text, KeyText.expand(text));
    }

    @Test
    void anUnderscoredMissingMappingReadsAsWords() {
        assertEquals("Open Graph", KeyText.humanize("key.arffornia.open_graph"));
    }
}
