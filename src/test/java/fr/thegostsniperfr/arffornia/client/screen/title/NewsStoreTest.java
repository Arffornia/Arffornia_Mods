package fr.thegostsniperfr.arffornia.client.screen.title;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NewsStoreTest {
    private static final ArfforniaApiDtos.NewsHeadline FRENCH = new ArfforniaApiDtos.NewsHeadline(1, "La saison 2 ouvre vendredi", "2026-11-20", "https://arffornia.fr/news/1");

    @Test
    void keepsTheCachedHeadlineOfEachLanguageApart(@TempDir Path gameDir) {
        NewsStore store = new NewsStore(gameDir);
        store.write("fr_fr", FRENCH);

        assertEquals(Optional.empty(), store.read("en_us"));
    }

    @Test
    void readsTheHeadlineCachedForAnotherRegionOfTheSameLanguage(@TempDir Path gameDir) {
        NewsStore store = new NewsStore(gameDir);
        store.write("fr_fr", FRENCH);

        assertEquals(Optional.of(FRENCH), store.read("fr_ca"));
    }
}
