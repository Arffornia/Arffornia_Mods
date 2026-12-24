package fr.thegostsniperfr.arffornia.earlywindow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EarlyOptionsTest {
    @Test
    void followsThePlaceTheTitleScreenSaved(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("config"));
        Files.writeString(dir.resolve("config/arffornia-client.toml"), "[tutorial]\n\tplace = \"CAVE\"\n[title]\n\t#The place\n\tplace = \"MILL\"\n\tslideshow = true\n");

        assertEquals("mill", EarlyOptions.read(dir).place());
    }

    @Test
    void standsStillAndHidesTheYellowLineAsMinecraftIsSet(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("options.txt"), "lang:fr_fr\npanoramaScrollSpeed:0.0\nhideSplashTexts:true\n");

        assertEquals(new EarlyOptions("fr_fr", true, true, "line"), EarlyOptions.read(dir));
    }

    @Test
    void movesInEnglishAtTheFirstPlaceOnTheFirstLaunch(@TempDir Path dir) {
        assertEquals(new EarlyOptions("en_us", false, false, "line"), EarlyOptions.read(dir));
    }
}
