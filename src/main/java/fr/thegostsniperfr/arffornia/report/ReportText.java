package fr.thegostsniperfr.arffornia.report;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Limits and cleaning of the text a client sends with a problem report; the website checks the same limits. */
public final class ReportText {
    public static final int MIN_MESSAGE = 3;
    public static final int MAX_MESSAGE = 500;
    public static final int MAX_ERROR_LINES = 20;
    public static final int MAX_ERROR_LINE = 300;
    public static final int MAX_VERSION = 64;

    /** Not all of {@code \\p{C}}: joined emoji and some scripts need their invisible joiners. */
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Cs}\\u202A-\\u202E\\u2066-\\u2069&&[^\\t]]");
    private static final Pattern VERSION = Pattern.compile("[\\w.+-]{1," + MAX_VERSION + "}");

    private ReportText() {
    }

    /** The sentence without control characters, or null when it says nothing. */
    @Nullable
    public static String message(String typed) {
        String text = CONTROL.matcher(typed).replaceAll("").strip();
        boolean says = text.length() >= MIN_MESSAGE && text.length() <= MAX_MESSAGE && text.codePoints().anyMatch(Character::isLetterOrDigit);
        return says ? text : null;
    }

    public static List<String> errorLines(List<String> lines) {
        List<String> clean = new ArrayList<>();
        for (String line : lines.subList(Math.max(0, lines.size() - MAX_ERROR_LINES), lines.size())) {
            String text = CONTROL.matcher(line).replaceAll("").strip();
            if (!text.isEmpty()) {
                clean.add(text.length() > MAX_ERROR_LINE ? text.substring(0, MAX_ERROR_LINE) : text);
            }
        }
        return clean;
    }

    @Nullable
    public static String version(String version) {
        return VERSION.matcher(version).matches() ? version : null;
    }
}
