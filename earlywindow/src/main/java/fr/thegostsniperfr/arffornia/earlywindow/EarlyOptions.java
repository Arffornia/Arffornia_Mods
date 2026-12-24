package fr.thegostsniperfr.arffornia.earlywindow;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * The player's choices the title screen follows, read from the game's own files before Minecraft does: {@code still} is
 * vanilla's panorama speed at 0, {@code place} the title screen's place ({@code TITLE_PLACE} of the client config).
 */
record EarlyOptions(String language, boolean still, boolean hidesSplash, String place) {
    static final String FIRST_PLACE = "line";

    static EarlyOptions read(Path gameDir) {
        List<String> options = lines(gameDir.resolve("options.txt"));
        return new EarlyOptions(option(options, "lang", EarlyStrings.FALLBACK).toLowerCase(Locale.ROOT), number(option(options, "panoramaScrollSpeed", "1")) == 0,
                option(options, "hideSplashTexts", "false").equals("true"), place(lines(gameDir.resolve("config/arffornia-client.toml"))));
    }

    private static List<String> lines(Path file) {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException firstLaunch) {
            return List.of();
        }
    }

    private static String option(List<String> lines, String key, String otherwise) {
        return lines.stream().filter(l -> l.startsWith(key + ":")).map(l -> l.substring(key.length() + 1).strip()).findFirst().orElse(otherwise);
    }

    private static double number(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException handEdited) {
            return 1;
        }
    }

    private static String place(List<String> toml) {
        boolean title = false;
        for (String raw : toml) {
            String line = raw.strip();
            if (line.startsWith("[")) title = line.equals("[title]");
            if (title && line.matches("place\\s*=\\s*\"\\w+\".*")) return line.split("\"")[1].toLowerCase(Locale.ROOT);
        }
        return FIRST_PLACE;
    }
}
