package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class FontMetricsTest {
    private static ByteBuffer table(ByteBuffer font, String tag) {
        int tables = font.getShort(4) & 0xFFFF;
        for (int i = 0; i < tables; i++) {
            int record = 12 + 16 * i;
            byte[] name = new byte[4];
            font.get(record, name);
            if (new String(name, StandardCharsets.US_ASCII).equals(tag)) {
                return font.slice(font.getInt(record + 8), font.getInt(record + 12));
            }
        }
        throw new AssertionError("no " + tag + " table");
    }

    private static ByteBuffer load(String name) throws IOException {
        try (InputStream in = FontMetricsTest.class.getResourceAsStream("/assets/arffornia/font/" + name + ".ttf")) {
            assertNotNull(in, name);
            return ByteBuffer.wrap(in.readAllBytes());
        }
    }

    private static int glyphIndex(ByteBuffer font, int codePoint) {
        ByteBuffer cmap = table(font, "cmap");
        int subtables = cmap.getShort(2) & 0xFFFF;
        for (int i = 0; i < subtables; i++) {
            ByteBuffer sub = cmap.slice(cmap.getInt(4 + 8 * i + 4), cmap.capacity() - cmap.getInt(4 + 8 * i + 4));
            if (sub.getShort(0) != 4) {
                continue;
            }
            int segments = (sub.getShort(6) & 0xFFFF) / 2;
            for (int s = 0; s < segments; s++) {
                int end = sub.getShort(14 + 2 * s) & 0xFFFF;
                int start = sub.getShort(16 + 2 * segments + 2 * s) & 0xFFFF;
                if (codePoint < start || codePoint > end) {
                    continue;
                }
                int deltaAt = 16 + 4 * segments + 2 * s;
                int rangeAt = 16 + 6 * segments + 2 * s;
                int delta = sub.getShort(deltaAt);
                int range = sub.getShort(rangeAt) & 0xFFFF;
                if (range == 0) {
                    return (codePoint + delta) & 0xFFFF;
                }
                int glyph = sub.getShort(rangeAt + range + 2 * (codePoint - start)) & 0xFFFF;
                return glyph == 0 ? 0 : (glyph + delta) & 0xFFFF;
            }
        }
        throw new AssertionError("no glyph for U+" + Integer.toHexString(codePoint));
    }

    private static float glyphMiddle(ByteBuffer font, int codePoint) {
        int glyph = glyphIndex(font, codePoint);
        boolean longOffsets = table(font, "head").getShort(50) != 0;
        ByteBuffer loca = table(font, "loca");
        int offset = longOffsets ? loca.getInt(4 * glyph) : (loca.getShort(2 * glyph) & 0xFFFF) * 2;
        ByteBuffer glyf = table(font, "glyf");
        return (glyf.getShort(offset + 4) + glyf.getShort(offset + 8)) / 2f / (table(font, "head").getShort(18) & 0xFFFF);
    }

    @ParameterizedTest
    @ValueSource(strings = {"chakra_petch_bold", "chakra_petch_medium", "montserrat_bold", "montserrat_medium", "montserrat_semibold"})
    void mathAxisMatchesThePlusAndMinusSigns(String name) throws IOException {
        // Arrange
        ByteBuffer font = load(name);
        float expected = name.startsWith("chakra") ? FontMetrics.CHAKRA_PETCH_MATH_AXIS : FontMetrics.MONTSERRAT_MATH_AXIS;

        // Act
        float plus = glyphMiddle(font, '+');
        float minus = glyphMiddle(font, 0x2212);

        // Assert
        assertEquals(expected, (plus + minus) / 2, 0.01f);
    }

    @ParameterizedTest
    @ValueSource(strings = {"chakra_petch_bold", "chakra_petch_medium", "montserrat_bold", "montserrat_medium", "montserrat_semibold",
            "instrument_sans_medium", "instrument_sans_semibold", "barlow_condensed_semibold"})
    void capHeightKeepsCapitalsCentredInEveryShippedFont(String name) throws IOException {
        // Arrange
        ByteBuffer font = load(name);

        // Act
        float unitsPerEm = table(font, "head").getShort(18) & 0xFFFF;
        float capHeight = table(font, "OS/2").getShort(88) / unitsPerEm;

        // Assert
        float offCentre = (capHeight - FontMetrics.TTF_CAP_HEIGHT / 12f) / 2;
        assertEquals(0, offCentre, 0.01001f);
    }
}
