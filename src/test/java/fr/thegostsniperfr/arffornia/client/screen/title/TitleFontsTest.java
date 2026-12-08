package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TitleFontsTest {
    @ParameterizedTest(name = "{0} px per em -> oversample {1}")
    @CsvSource({ "12, 1", "24, 2", "240, 20", "960, 20", "1, 0.5", "15, 1.25", "26, 2" })
    void picksTheTierClosestToThePhysicalSize(float pixelsPerEm, float tier) {
        assertEquals(tier, TitleFonts.tier(pixelsPerEm));
    }

    @Test
    void everyFamilyHasADefinitionPerTierWithThatOversample() throws Exception {
        for (String family : TitleFonts.FAMILIES) {
            for (float tier : TitleFonts.TIERS) {
                String path = "/assets/arffornia/font/" + family + "/" + TitleFonts.tierName(tier) + ".json";
                try (var in = TitleFontsTest.class.getResourceAsStream(path)) {
                    assertNotNull(in, path + " is missing: run tools/fonts/title_fonts.py");
                    JsonObject ttf = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject();
                    assertEquals(tier, ttf.get("oversample").getAsFloat(), path);
                    assertEquals(TitleFonts.EM, ttf.get("size").getAsFloat(), path);
                }
            }
        }
    }

    @ParameterizedTest(name = "{0} px per em -> raster {1} px")
    @CsvSource({ "9, 9", "10, 10", "9.4, 9", "1, 6", "81, 81", "90, 90", "128, 128", "131, 128", "133, 136", "144, 144", "900, 256" })
    void picksTheWholeRasterSizeClosestToThePhysicalSize(float pixelsPerEm, int raster) {
        assertEquals(raster, TitleFonts.pixelTier(pixelsPerEm));
    }

    @Test
    void everyPixelTierRastersAtExactlyItsSizeSoGlyphsAreDrawnTexelForPixel() throws Exception {
        for (String family : TitleFonts.FAMILIES) {
            for (int pixels : TitleFonts.PIXEL_TIERS) {
                String path = "/assets/arffornia/font/" + family + "/p" + pixels + ".json";
                try (var in = TitleFontsTest.class.getResourceAsStream(path)) {
                    assertNotNull(in, path + " is missing: run tools/fonts/title_fonts.py");
                    JsonObject ttf = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject();
                    float size = ttf.get("size").getAsFloat();
                    float oversample = ttf.get("oversample").getAsFloat();
                    assertEquals(pixels, Math.round(size * oversample), path);
                    assertEquals(pixels, size * oversample, 1e-4f, path);
                }
            }
        }
    }
}
