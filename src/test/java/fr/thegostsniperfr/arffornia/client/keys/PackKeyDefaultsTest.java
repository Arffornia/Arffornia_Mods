package fr.thegostsniperfr.arffornia.client.keys;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The pack defaults against the snapshots {@code tools/keys/dump.sh} measures on a fresh client of the pack.
 */
class PackKeyDefaultsTest {
    private static final Path DEFAULTS = Path.of("src/main/resources" + PackKeyDefaults.RESOURCE);
    private static final Path KEYS = Path.of("src/test/resources/keys/pack-keys.txt");
    private static final Path CONFLICTS = Path.of("src/test/resources/keys/pack-key-conflicts.txt");
    private static final Set<String> HELD_MODIFIER_KEYS = Set.of("key.keyboard.left.shift", "key.keyboard.left.control", "key.keyboard.left.alt");
    /** Shared on purpose: jet boots fire with jump, Create's "hold W" works in tooltips, JEI's Ctrl+F and Ctrl+O only in screens. */
    private static final Set<Set<String>> SHARED_ON_PURPOSE = Set.of(
            Set.of("key.jump", "pneumaticcraft.boots.jet_boots"),
            Set.of("key.forward", "ponder.keyinfo.ponder"),
            Set.of("key.jei.focusSearch", "key.swapOffhand"),
            Set.of("key.jei.toggleOverlay", "key.playeremotes.wheel"));

    private static Map<String, PackKeys.Key> defaults() throws IOException {
        return PackKeys.parseDefaults(Files.readAllLines(DEFAULTS));
    }

    @Test
    void everyDefault_namesABindingOfThePack() throws IOException {
        Set<String> pack = PackKeys.parseSnapshot(Files.readAllLines(KEYS)).stream().map(PackKeys.Binding::name).collect(Collectors.toSet());

        Set<String> unknown = defaults().keySet().stream().filter(name -> !pack.contains(name)).collect(Collectors.toSet());

        assertEquals(Set.of(), unknown);
    }

    @Test
    void progressionViewer_keepsItsOwnDefault() throws IOException {
        assertFalse(defaults().keySet().stream().anyMatch(name -> name.startsWith("key.arffornia.")));
    }

    @Test
    void progressionViewerKey_isSharedWithNoOtherBinding_evenInAnotherContext() throws IOException {
        List<String> onG = Files.readAllLines(CONFLICTS).stream()
                .skip(1)
                .filter(line -> line.contains(" key.keyboard.g "))
                .toList();

        assertEquals(List.of(), onG);
    }

    @Test
    void conflictSnapshot_wasMeasuredWithTheCurrentDefaults() throws IOException {
        String stamp = Files.readAllLines(CONFLICTS).getFirst();

        assertEquals(PackKeys.defaultsStamp(Files.readAllBytes(DEFAULTS)), stamp, "pack-defaults.txt changed: run tools/keys/dump.sh");
    }

    @Test
    void firstLaunch_hasNoConflictThatCanFireTwoActions() throws IOException {
        List<String> left = Files.readAllLines(CONFLICTS).stream()
                .skip(1)
                .filter(line -> line.startsWith("KEY "))
                .filter(line -> !sharedOnPurpose(line.substring(4)))
                .toList();

        assertEquals(List.of(), left);
    }

    /** Hold keys (several mods read a held Shift, Ctrl or Alt), mouse buttons (clicks in screens) and the listed pairs. */
    private static boolean sharedOnPurpose(String pair) {
        String[] sides = pair.split(" \\| ");
        String[] a = sides[0].split(" ");
        String[] b = sides[1].split(" ");
        return (HELD_MODIFIER_KEYS.contains(a[1]) && HELD_MODIFIER_KEYS.contains(b[1]))
                || (a[1].startsWith("key.mouse.") && b[1].startsWith("key.mouse."))
                || SHARED_ON_PURPOSE.contains(Set.of(a[0], b[0]));
    }
}
