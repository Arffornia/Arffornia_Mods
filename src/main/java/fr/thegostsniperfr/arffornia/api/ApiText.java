package fr.thegostsniperfr.arffornia.api;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Helpers for text that comes from the Arffornia API (see the docs decision record
 * "Player-visible text in data and APIs", ADR 0009).
 * <ul>
 *   <li>Requests made for a player carry that player's game language in {@code Accept-Language}, so the
 *       API can answer in it (the website falls back to English).</li>
 *   <li>They also carry it as {@code ?locale=}, which the website reads first and which a shared cache cannot mix
 *       up between languages. Website pages opened in WebGUI get the same parameter.</li>
 * </ul>
 * Pure Java on purpose (no game classes), so it is unit-tested without booting Minecraft.
 */
public final class ApiText {
    public static final String ACCEPT_LANGUAGE = "Accept-Language";

    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,8}");
    private static final Pattern REGION = Pattern.compile("[a-z0-9]{2,8}");

    private ApiText() {
    }

    /**
     * Converts a Minecraft language code to a BCP 47 tag for {@code Accept-Language}:
     * {@code fr_fr -> fr-FR}, {@code en_us -> en-US}, {@code fr -> fr}.
     *
     * @return the tag, or {@code null} when the code is missing or malformed (send no header then).
     */
    public static @Nullable String toLanguageTag(@Nullable String minecraftLanguageCode) {
        if (minecraftLanguageCode == null || minecraftLanguageCode.isBlank()) {
            return null;
        }
        String[] parts = minecraftLanguageCode.trim().toLowerCase(Locale.ROOT).split("_", 2);
        if (!LANGUAGE.matcher(parts[0]).matches()) {
            return null;
        }
        if (parts.length == 2 && REGION.matcher(parts[1]).matches()) {
            return parts[0] + "-" + parts[1].toUpperCase(Locale.ROOT);
        }
        return parts[0];
    }

    /**
     * The website's {@code ?locale=} value for a Minecraft language code: its primary language,
     * {@code fr_ca -> fr}. The website ignores the ones it does not serve and falls back to its own default.
     *
     * @return the language, or {@code null} when the code is missing or malformed (send no parameter then).
     */
    public static @Nullable String toApiLocale(@Nullable String minecraftLanguageCode) {
        String tag = toLanguageTag(minecraftLanguageCode);
        return tag == null ? null : tag.split("-", 2)[0];
    }

    /** {@code pathOrUrl} with {@code locale=} added to its query, or unchanged when the language is unknown. */
    public static String withLocale(String pathOrUrl, @Nullable String minecraftLanguageCode) {
        String locale = toApiLocale(minecraftLanguageCode);
        if (locale == null) {
            return pathOrUrl;
        }
        int fragment = pathOrUrl.indexOf('#');
        String base = fragment < 0 ? pathOrUrl : pathOrUrl.substring(0, fragment);
        String tail = fragment < 0 ? "" : pathOrUrl.substring(fragment);
        return base + (base.contains("?") ? "&" : "?") + "locale=" + locale + tail;
    }
}
