package fr.thegostsniperfr.arffornia.i18n;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageWatchTest {

    @Test
    void reportsALanguageChangeOnce() {
        LanguageWatch<String> watch = new LanguageWatch<>();
        watch.remember("steve", "en_us");

        boolean first = watch.changed("steve", "fr_fr");
        boolean second = watch.changed("steve", "fr_fr");

        assertTrue(first);
        assertFalse(second);
    }

    @Test
    void ignoresTheSameLanguage() {
        LanguageWatch<String> watch = new LanguageWatch<>();
        watch.remember("steve", "fr_fr");

        assertFalse(watch.changed("steve", "fr_fr"));
    }

    @Test
    void ignoresPlayersWhoseTextWasNeverFetched() {
        LanguageWatch<String> watch = new LanguageWatch<>();

        assertFalse(watch.changed("alex", "fr_fr"));
    }

    @Test
    void forgetsAPlayerWhoLeft() {
        LanguageWatch<String> watch = new LanguageWatch<>();
        watch.remember("steve", "en_us");
        watch.forget("steve");

        assertFalse(watch.changed("steve", "fr_fr"));
    }

    @Test
    void treatsAnAnswerInTheOldLanguageAsStale() {
        LanguageWatch<String> watch = new LanguageWatch<>();
        watch.remember("steve", "en_us");
        watch.changed("steve", "fr_fr");

        assertFalse(watch.isCurrent("steve", "en_us"));
    }
}
