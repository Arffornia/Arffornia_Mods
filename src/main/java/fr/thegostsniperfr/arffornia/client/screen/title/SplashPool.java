package fr.thegostsniperfr.arffornia.client.screen.title;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** The yellow title splash: one line of the language's pool, numbered from 1, and never the tagline. */
public final class SplashPool {
    static final String PREFIX = "gui.arffornia.title.splash.";

    private SplashPool() {}

    /** {@code translate} returns null for a missing key. */
    public static List<String> lines(Function<String, String> translate) {
        List<String> out = new ArrayList<>();
        for (int i = 1; ; i++) {
            String line = translate.apply(PREFIX + i);
            if (line == null) return out;
            out.add(line);
        }
    }

    /** Empty when the pool has nothing but the tagline. */
    public static String pick(List<String> pool, String tagline, int roll) {
        List<String> candidates = pool.stream().filter(line -> !line.strip().equalsIgnoreCase(tagline.strip())).toList();
        return candidates.isEmpty() ? "" : candidates.get(Math.floorMod(roll, candidates.size()));
    }
}
