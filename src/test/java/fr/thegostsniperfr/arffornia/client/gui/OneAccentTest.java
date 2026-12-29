package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The interface has one accent, orange (owner, 2026-12-29): no blue, cyan or teal in what the mod draws or writes. */
class OneAccentTest {
    private static final Path SOURCES = Path.of("src/main/java/fr/thegostsniperfr/arffornia");
    private static final Pattern HEX = Pattern.compile("0[xX](?:[0-9a-fA-F]{2})?([0-9a-fA-F]{6})\\b");
    private static final Pattern FLOATS = Pattern.compile("render(?:LineBox|FilledBox)\\(.*?([01](?:\\.\\d+)?)[fF], ([01](?:\\.\\d+)?)[fF], ([01](?:\\.\\d+)?)[fF]");
    private static final Pattern NAMED = Pattern.compile("ChatFormatting\\.(?:DARK_)?(?:AQUA|BLUE)\\b|\\bTEAL\\b|ArfTokens\\.SECOND");

    /** Colours that mean something of their own: the website's palette, ranks, a team's own colour, the capsule's tether, the title screen. */
    private static final Set<String> OWN_COLOURS = Set.of("client/gui/ArfTokens.java", "achievement/Tier.java", "crate/CrateRarity.java", "rocket/TeamColour.java",
            "client/station/TetherCapsules.java", "client/screen/title/ArfTitleScreen.java",
            // Not colours: the constants of random number generators.
            "client/screen/smelter/EntryTimeline.java", "rocket/RocketSmoke.java");

    private static boolean isCold(float r, float g, float b) {
        float[] hsb = Color.RGBtoHSB(Math.round(r * 255), Math.round(g * 255), Math.round(b * 255), null);
        return hsb[0] > 0.42F && hsb[0] < 0.72F && hsb[1] > 0.35F && hsb[2] > 0.3F;
    }

    static List<String> coldColours(String code) {
        List<String> found = new ArrayList<>();
        Matcher hex = HEX.matcher(code);
        while (hex.find()) {
            int rgb = Integer.parseInt(hex.group(1), 16);
            if (isCold((rgb >> 16) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F)) {
                found.add(hex.group());
            }
        }
        Matcher floats = FLOATS.matcher(code);
        while (floats.find()) {
            float[] rgb = {Float.parseFloat(floats.group(1)), Float.parseFloat(floats.group(2)), Float.parseFloat(floats.group(3))};
            if (Math.max(rgb[0], Math.max(rgb[1], rgb[2])) <= 1 && isCold(rgb[0], rgb[1], rgb[2])) {
                found.add(floats.group(1) + ", " + floats.group(2) + ", " + floats.group(3));
            }
        }
        NAMED.matcher(code).results().forEach(result -> found.add(result.group()));
        return found;
    }

    @Test
    void theInterfaceUsesNoColdColour() throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String name = SOURCES.relativize(file).toString().replace('\\', '/');
                if (!OWN_COLOURS.contains(name)) {
                    coldColours(Files.readString(file)).forEach(colour -> found.add(name + ": " + colour));
                }
            }
        }

        assertEquals(List.of(), found, "orange is the one accent; a finished thing takes a check mark and a neutral colour");
    }

    @Test
    void theScanSeesTealHoweverItIsWritten() {
        assertEquals(3, coldColours("a(0xFF2FD1C1); renderLineBox(pose, lines, box, 0.37F, 0.88F, 0.82F, 1.0F); style(ChatFormatting.AQUA);").size());
    }

    @Test
    void theScanLeavesOrangeAndPlumAlone() {
        assertTrue(coldColours("0xFFFF7300, 0xFF291F2D, 1f, 0.5f, 0.12f").isEmpty());
        assertFalse(isCold(1, 0.45F, 0));
    }
}
