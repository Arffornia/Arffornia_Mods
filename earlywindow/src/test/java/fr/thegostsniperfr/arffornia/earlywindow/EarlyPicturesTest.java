package fr.thegostsniperfr.arffornia.earlywindow;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class EarlyPicturesTest {
    @Test
    void carriesThePicturesOfEveryPlaceOfTheTitleScreen() throws IOException {
        TitleArt art = TitleArt.parse(new String(EarlyPictures.bytes("menu/menu.json"), StandardCharsets.UTF_8));

        assertNotNull(art.places().get(EarlyOptions.FIRST_PLACE));
        art.places().forEach((name, place) -> {
            has(name + ".jpg");
            for (int i = 0; i < place.regions().size(); i++) has(name + "_" + i + ".jpg");
            if (place.near() != null) has(name + "_near.png");
        });
        assertTrue(EarlyPictures.class.getResource("/arffornia_earlywindow/" + EarlyPictures.BRAND) != null);
    }

    private static void has(String file) {
        assertTrue(EarlyPictures.class.getResource("/arffornia_earlywindow/menu/" + file) != null, file);
    }
}
