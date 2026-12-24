package fr.thegostsniperfr.arffornia.client.web;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void asksAgainByItselfAWhileAfterAFailure() {
        List<CustomPacketPayload> sent = new ArrayList<>();
        AtomicLong now = new AtomicLong(1_000_000);
        ProgressionWebSession session = new ProgressionWebSession(sent::add, now::get);
        session.requestSession(false, answer -> {
        });
        session.onSession("https://arffornia.fr/embed/progression", "", 0);

        now.addAndGet(30_000);
        session.tick();
        int early = sent.size();
        now.addAndGet(60_000);
        session.tick();

        assertEquals(1, early);
        assertEquals(2, sent.size());
        assertTrue(session.failed(), "the button stays away until the website answers");
    }
}
