package fr.thegostsniperfr.arffornia.client.report;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes credentials, network addresses, emails and home folder names before a log line leaves the player's computer.
 * The website applies the same rules again (Arffornia_Website {@code App\Support\LogRedactor}): change both together.
 */
public final class LogRedactor {
    private static final String HIDDEN = "[hidden]";
    private static final Map<Pattern, String> RULES = new LinkedHashMap<>();
    /** At least two colons, and either {@code ::} or eight groups: 21:00:01 is a time. */
    private static final Pattern IPV6 = Pattern.compile("(?<![\\w:])(?:(?:[0-9a-f]{1,4}:){7}[0-9a-f]{1,4}|(?=[0-9a-f:]*::)[0-9a-f:]{3,39})(?![\\w:])", Pattern.CASE_INSENSITIVE);

    static {
        rule("\\beyJ[\\w-]{5,}\\.[\\w-]{5,}(?:\\.[\\w-]*)?", HIDDEN);
        rule("\\b\\d{1,18}\\|[A-Za-z0-9]{20,}", HIDDEN);
        rule("\\bBearer\\s+\\S+", "Bearer " + HIDDEN);
        rule("(authorization[\\\\\"']*\\s*[=:]\\s*[\\\\\"']*)(?:\\w+\\s+(?=\\S{8}))?[^\\s\"'\\\\,;]+", "$1" + HIDDEN);
        rule("([\\w.-]*(?:token|secret|password|passwd|session|api[_-]?key)[\\w.-]*(?:\\\\*[\"'])?(?:\\s*[=:]\\s*|\\s*,\\s*(?=[^\\s,]*\\d)(?=[^\\s,]{16})|\\s+(?=\\S{16})))"
                + "(?:\\\\*\"[^\"]*\"|'[^']*'|[^\\s,;]+)", "$1" + HIDDEN);
        rule("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+", "[email]");
        rule("(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?!\\.?\\d)", "[address]");
        // Java prints a server as name/address:port, and the name may have no dot.
        rule("(?<![\\w.-])[\\w.-]*\\w\\.?(?=/(?:\\[address\\]|\\[[0-9a-f:.%\\w]+\\]|<unresolved>):\\d)", "[address]");
        rule("((?:Can't ping|Unknown host|UnknownHostException:)\\s+[\"']?)[\\w.-]+", "$1[address]");
        // A name with a port, or in front of a resolved address; "LevelRenderer.java:1042" is a line of code.
        rule("(?<![\\w.-])(?:[\\w-]+\\.)+(?!(?:java|kt|scala|groovy|js|json|jar|class)\\b)[a-z]{2,24}\\.?(?=:\\d{2,5}\\b|/\\[address\\])", "[address]");
        rule("((?:/home/|/Users/|[A-Z]:[\\\\/]+Users[\\\\/]+))(?:[^\\\\/:*?\"<>|\\r\\n]{1,64}(?=[\\\\/])|[^\\\\/:*?\"<>|\\r\\n(]{1,64}?(?=\\s*(?:[(:\"'\\r\\n]|$))|[^\\\\/\\s:\"']+)", "$1[user]");
        rule("(?<![\\w-])(?=[\\w-]*\\d)(?=[\\w-]*[A-Za-z])[\\w-]{40,}(?![\\w-])", HIDDEN);
    }

    private LogRedactor() {
    }

    private static void rule(String pattern, String replacement) {
        RULES.put(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE), replacement);
    }

    public static String redact(String text) {
        String clean = text;
        for (Map.Entry<Pattern, String> rule : RULES.entrySet()) {
            clean = rule.getKey().matcher(clean).replaceAll(rule.getValue());
        }
        return IPV6.matcher(clean).replaceAll(Matcher.quoteReplacement("[address]"));
    }
}
