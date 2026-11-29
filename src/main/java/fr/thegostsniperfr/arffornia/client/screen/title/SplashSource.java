package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.Map;
import javax.annotation.Nullable;

/**
 * Where the yellow title splash comes from (spec 007 D13): the server's MOTD of the day, from this screen's ping or
 * else cached today, and the playful pool only when no MOTD is known (server offline, unreachable or not set up). The
 * screen keeps the first answer, so a later ping drawing another quote does not swap the line under the player's eyes.
 */
final class SplashSource {
    private SplashSource() {}

    /** The MOTD lines per language, {@code Map.of()} for the pool, or {@code null} to wait for the ping. */
    @Nullable
    static Map<String, String> decide(TitleStatus.Server state, Map<String, String> live, Map<String, String> cachedToday) {
        if (!live.isEmpty()) return live;
        if (!cachedToday.isEmpty()) return cachedToday;
        return state == TitleStatus.Server.CHECKING ? null : Map.of();
    }

    /** The line for {@code language}, else the first language's. */
    static String lineFor(Map<String, String> lines, String language) {
        String line = lines.get(language);
        return line != null ? line : lines.getOrDefault(MotdText.LANGUAGES.get(0), lines.values().iterator().next());
    }
}
