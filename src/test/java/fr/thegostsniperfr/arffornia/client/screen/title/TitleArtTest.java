package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.thegostsniperfr.arffornia.config.ClientConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class TitleArtTest {
    private static final Path DIR = Path.of("src/main/resources/assets/arffornia/textures/gui/title/menu");

    private static TitleArt art() throws IOException {
        return TitleArt.parse(Files.readString(DIR.resolve("menu.json"), StandardCharsets.UTF_8));
    }

    @Test
    void hasThePicturesOfEveryPlaceOfTheSetting() throws IOException {
        TitleArt art = art();

        assertEquals(Arrays.stream(ClientConfig.TitlePlace.values()).map(p -> p.name().toLowerCase(Locale.ROOT)).collect(Collectors.toSet()), art.places().keySet());
        art.places().forEach((name, place) -> {
            assertTrue(Files.exists(DIR.resolve(name + ".jpg")), name);
            assertEquals(place.near() != null, Files.exists(DIR.resolve(name + "_near.png")), name);
            for (int i = 0; i < place.regions().size(); i++) assertTrue(Files.exists(DIR.resolve(name + "_" + i + ".jpg")), name + " " + i);
        });
    }

    @Test
    void hasAStageForEveryTile() throws IOException {
        TitleArt art = art();

        assertEquals(Set.of("play", "solo", "mile", "mods", "options", "quit", "news"), art.stages().keySet());
        art.stages().forEach((name, stage) -> {
            assertTrue(Files.exists(DIR.resolve("stage_" + name + ".png")), name);
            assertEquals(stage.anim() != null, Files.exists(DIR.resolve("stage_" + name + "_anim.png")), name);
        });
    }

    @Test
    void loopsAStripThroughAllItsFrames() {
        TitleArt.Strip strip = new TitleArt.Strip(0, 0, 10, 10, 24, 6, 0, 6);

        assertEquals(0, strip.frame(0));
        assertEquals(23, strip.frame(5.99f));
        assertEquals(1, strip.frame(6.3f));
        assertEquals(4, strip.rows());
    }
}
