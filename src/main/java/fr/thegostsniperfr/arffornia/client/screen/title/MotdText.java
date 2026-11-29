package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * The splash text is line 2 of the server-list MOTD, colour codes stripped (spec 007 D13, D14). Arffornia_Proxy sends
 * the MOTD in every language as {@code {"translate":"arffornia.motd.pick","with":[en, fr]}}; the lang files resolve
 * {@value #PICK_KEY} to the argument of the game language, so the server list, the title screen and the loading screen
 * all show the player's language.
 */
public final class MotdText {
    static final String PICK_KEY = "arffornia.motd.pick";
    /** Argument order of {@value #PICK_KEY}, fixed by Arffornia_Proxy ({@code MotdService.PICK_LANGUAGES}). */
    public static final List<String> LANGUAGES = List.of("en", "fr");
    private static final Pattern FORMATTING = Pattern.compile("(?i)\u00a7[0-9a-fk-or]");
    private static final Pattern ARGUMENT = Pattern.compile("%(\\d+)\\$s");

    private MotdText() {}

    public static Optional<String> splash(String motd) {
        String[] lines = Arrays.stream(motd.split("\\R"))
                .map(l -> FORMATTING.matcher(l).replaceAll(""))
                .map(String::strip)
                .filter(l -> !l.isEmpty())
                .toArray(String[]::new);
        if (lines.length == 0) return Optional.empty();
        return Optional.of(lines.length > 1 ? lines[1] : lines[0]);
    }

    /** The splash per language of {@link #LANGUAGES}; a MOTD that is not split by language gives the same line to all. */
    public static Map<String, String> splashes(Component motd) {
        Map<String, String> out = new LinkedHashMap<>();
        if (motd.getContents() instanceof TranslatableContents pick && PICK_KEY.equals(pick.getKey())
                && pick.getArgs().length == LANGUAGES.size()) {
            Object[] args = pick.getArgs();
            for (int i = 0; i < args.length; i++) {
                String text = args[i] instanceof FormattedText formatted ? formatted.getString() : String.valueOf(args[i]);
                String language = LANGUAGES.get(i);
                splash(text).ifPresent(line -> out.put(language, line));
            }
            return out;
        }
        splash(motd.getString()).ifPresent(line -> LANGUAGES.forEach(language -> out.put(language, line)));
        return out;
    }

    /** The language of {@link #LANGUAGES} that {@code pickTemplate} (the game's translation of {@value #PICK_KEY}) selects. */
    public static String language(String pickTemplate) {
        Matcher m = ARGUMENT.matcher(pickTemplate);
        int index = m.matches() ? Integer.parseInt(m.group(1)) - 1 : 0;
        return index >= 0 && index < LANGUAGES.size() ? LANGUAGES.get(index) : LANGUAGES.get(0);
    }
}
