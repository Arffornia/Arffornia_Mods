package fr.thegostsniperfr.arffornia.client.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProgressionWebSessionTest {

    @Test
    void loadsThePageInTheGameLanguage() {
        assertEquals("https://arffornia.fr/embed/progression?locale=fr",
                ProgressionWebSession.pageUrl("https://arffornia.fr/embed/progression", "fr_ca"));
    }

    @Test
    void asksForEnglishInALanguageTheWebsiteDoesNotServe() {
        assertEquals("https://arffornia.fr/embed/progression?mode=api&locale=en",
                ProgressionWebSession.pageUrl("https://arffornia.fr/embed/progression?mode=api", "de_de"));
    }
}
