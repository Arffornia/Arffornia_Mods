package fr.thegostsniperfr.arffornia.i18n;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The game language each player's website text was last fetched in. Minecraft sends a new client information packet
 * when the player picks another language but NeoForge 1.21.1 fires no event for it, so callers poll {@link #changed}.
 */
public final class LanguageWatch<K> {
    private final Map<K, String> fetchedIn = new ConcurrentHashMap<>();

    public void remember(K player, String language) {
        fetchedIn.put(player, language);
    }

    /** True once when {@code language} differs from the remembered one; a player never remembered has not changed. */
    public boolean changed(K player, String language) {
        String before = fetchedIn.get(player);
        if (before == null || before.equals(language)) {
            return false;
        }
        fetchedIn.put(player, language);
        return true;
    }

    /** False once a newer language was remembered: an answer fetched in {@code language} is stale. */
    public boolean isCurrent(K player, String language) {
        return language.equals(fetchedIn.get(player));
    }

    public void forget(K player) {
        fetchedIn.remove(player);
    }
}
