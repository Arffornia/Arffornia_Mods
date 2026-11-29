package fr.thegostsniperfr.arffornia.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ApiTextTest {

    @Test
    void convertsMinecraftLanguageCodesToLanguageTags() {
        assertEquals("fr-FR", ApiText.toLanguageTag("fr_fr"));
        assertEquals("en-US", ApiText.toLanguageTag("en_us"));
        assertEquals("fr-CA", ApiText.toLanguageTag("FR_CA"));
        assertEquals("fr", ApiText.toLanguageTag("fr"));
        assertEquals("lol-US", ApiText.toLanguageTag("lol_us"));
    }

    @Test
    void sendsNoLanguageForMissingOrMalformedCodes() {
        assertNull(ApiText.toLanguageTag(null));
        assertNull(ApiText.toLanguageTag(""));
        assertNull(ApiText.toLanguageTag("  "));
        assertNull(ApiText.toLanguageTag("f"));
        assertNull(ApiText.toLanguageTag("fr fr\r\nX-Injected: 1"));
        // A malformed region is dropped, the language is kept.
        assertEquals("fr", ApiText.toLanguageTag("fr_!!"));
    }

    @Test
    void mapsMinecraftLanguageCodesToTheWebsiteLocale() {
        assertEquals("fr", ApiText.toApiLocale("fr_fr"));
        assertEquals("fr", ApiText.toApiLocale("fr_ca"));
        assertEquals("en", ApiText.toApiLocale("en_gb"));
        assertEquals("de", ApiText.toApiLocale("DE_DE"));
        assertNull(ApiText.toApiLocale(null));
        assertNull(ApiText.toApiLocale("fr fr&locale=x"));
    }

    @Test
    void addsTheLocaleToAPathOrUrlQuery() {
        assertEquals("/news/latest?locale=fr", ApiText.withLocale("/news/latest", "fr_fr"));
        assertEquals("/news/latest?size=1&locale=en", ApiText.withLocale("/news/latest?size=1", "en_us"));
        assertEquals("https://arffornia.fr/embed?locale=fr#graph", ApiText.withLocale("https://arffornia.fr/embed#graph", "fr_fr"));
    }

    @Test
    void leavesThePathUnchangedWhenTheLanguageIsUnknown() {
        assertEquals("/news/latest", ApiText.withLocale("/news/latest", null));
        assertEquals("/news/latest", ApiText.withLocale("/news/latest", "?"));
    }
}
