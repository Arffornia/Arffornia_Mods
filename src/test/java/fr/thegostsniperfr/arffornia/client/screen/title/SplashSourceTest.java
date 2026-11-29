package fr.thegostsniperfr.arffornia.client.screen.title;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import fr.thegostsniperfr.arffornia.client.screen.title.TitleStatus.Server;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SplashSourceTest {
    private static final Map<String, String> LIVE = Map.of("en", "Santa switched to hoppers.", "fr", "Le père Noël est passé aux entonnoirs.");
    private static final Map<String, String> CACHED = Map.of("en", "Do not dig straight down.", "fr", "Ne creuse pas tout droit.");

    @Test
    void showsTheLiveMotdOnceThePingAnswered() {
        assertEquals(LIVE, SplashSource.decide(Server.ONLINE, LIVE, CACHED));
    }

    @Test
    void showsTodaysCachedMotdWhileThePingRuns() {
        assertEquals(CACHED, SplashSource.decide(Server.CHECKING, Map.of(), CACHED));
    }

    @Test
    void waitsForThePingWhenNothingIsCachedToday() {
        assertNull(SplashSource.decide(Server.CHECKING, Map.of(), Map.of()));
    }

    @ParameterizedTest
    @EnumSource(value = Server.class, names = { "OFFLINE", "NONE", "ONLINE" })
    void usesThePlayfulPoolWhenNoMotdIsKnown(Server state) {
        assertEquals(Map.of(), SplashSource.decide(state, Map.of(), Map.of()));
    }

    @Test
    void picksThePlayersLanguage() {
        assertEquals("Le père Noël est passé aux entonnoirs.", SplashSource.lineFor(LIVE, "fr"));
    }

    @Test
    void fallsBackToEnglishWhenTheLanguageIsMissing() {
        assertEquals("Hello", SplashSource.lineFor(Map.of("en", "Hello"), "fr"));
    }
}
