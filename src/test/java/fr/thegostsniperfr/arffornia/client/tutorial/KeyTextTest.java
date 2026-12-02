package fr.thegostsniperfr.arffornia.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void anUnderscoredMissingMappingReadsAsWords() {
        assertEquals("Open Graph", KeyText.humanize("key.arffornia.open_graph"));
    }
}
