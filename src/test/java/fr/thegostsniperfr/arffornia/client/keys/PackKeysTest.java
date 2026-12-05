package fr.thegostsniperfr.arffornia.client.keys;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackKeysTest {
    private static PackKeys.Binding binding(String name, String key, String modifier, String context) {
        return new PackKeys.Binding(name, key, modifier, context, "key.categories.misc");
    }

    @Test
    void savedNames_readsOnlyKeyLinesOfOptions() {
        List<String> options = List.of("version:3955", "key_key.jump:key.keyboard.space", "key_key.jei.showRecipe:key.keyboard.r:SHIFT", "lang:fr_fr");

        Set<String> saved = PackKeys.savedNames(options);

        assertEquals(Set.of("key.jump", "key.jei.showRecipe"), saved);
    }

    @Test
    void toApply_skipsBindingsThePlayerAlreadySaved() {
        Map<String, PackKeys.Key> defaults = Map.of("key.a", new PackKeys.Key(PackKeys.UNBOUND, "NONE"), "key.b", new PackKeys.Key("key.keyboard.k", "NONE"));

        Map<String, PackKeys.Key> apply = PackKeys.toApply(defaults, Set.of("key.a"), Set.of("key.a", "key.b"));

        assertEquals(Set.of("key.b"), apply.keySet());
    }

    @Test
    void toApply_skipsBindingsNoModRegistered() {
        Map<String, PackKeys.Key> defaults = Map.of("key.gone", new PackKeys.Key(PackKeys.UNBOUND, "NONE"));

        Map<String, PackKeys.Key> apply = PackKeys.toApply(defaults, Set.of(), Set.of("key.other"));

        assertTrue(apply.isEmpty());
    }

    @Test
    void parseDefaults_readsModifierAndIgnoresComments() {
        List<String> lines = List.of("# header", "", "key.a key.keyboard.unknown  # not needed", "key.b key.keyboard.k CONTROL");

        Map<String, PackKeys.Key> defaults = PackKeys.parseDefaults(lines);

        assertEquals(Map.of("key.a", new PackKeys.Key(PackKeys.UNBOUND, "NONE"), "key.b", new PackKeys.Key("key.keyboard.k", "CONTROL")), defaults);
    }

    @Test
    void parseDefaults_rejectsANameListedTwice() {
        List<String> lines = List.of("key.a key.keyboard.k", "key.a key.keyboard.unknown");

        assertThrows(IllegalArgumentException.class, () -> PackKeys.parseDefaults(lines));
    }

    @Test
    void same_flagsAModifiedInGameKeyAgainstTheBareKey() {
        assertTrue(PackKeys.same(binding("a", "key.keyboard.g", "NONE", "IN_GAME"), binding("b", "key.keyboard.g", "CONTROL", "IN_GAME")));
    }

    @Test
    void same_allowsDifferentModifiersInGui() {
        assertFalse(PackKeys.same(binding("a", "key.keyboard.r", "NONE", "GUI"), binding("b", "key.keyboard.r", "SHIFT", "GUI")));
    }

    @Test
    void same_flagsTheSameKeyAcrossGuiAndInGame() {
        assertTrue(PackKeys.same(binding("a", "key.keyboard.r", "SHIFT", "GUI"), binding("b", "key.keyboard.r", "NONE", "IN_GAME")));
    }

    @Test
    void same_flagsAModifierKeyBoundAlone() {
        assertTrue(PackKeys.same(binding("a", "key.keyboard.left.shift", "NONE", "IN_GAME"), binding("b", "key.keyboard.k", "SHIFT", "UNIVERSAL")));
    }
}
