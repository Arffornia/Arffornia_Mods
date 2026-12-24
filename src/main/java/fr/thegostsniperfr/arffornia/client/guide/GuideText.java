package fr.thegostsniperfr.arffornia.client.guide;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The Markdown of a guide page without the sentences about what this pack does not have. */
final class GuideText {
    /** The mods some packs lack, by the name the pages use: "With Oritech, ..." is another way to make a part. */
    static final Map<String, String> OPTIONAL_MODS = Map.of(
            "Industrial Foregoing", "industrialforegoing",
            "Just Dire Things", "justdirethings",
            "Mekanism", "mekanism",
            "Mystical Agriculture", "mysticalagriculture",
            "Oritech", "oritech",
            "PneumaticCraft", "pneumaticcraft");

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=\\.)\\s+(?=\\p{Lu})");
    private static final Pattern LINK = Pattern.compile("<ItemLink id=\"([^\"]+)\"");

    private GuideText() {
    }

    /** @param hasPage whether a page of the guide still explains the item: GuideME prints an error for a link to one of ours without a page */
    static String forPack(String markdown, Predicate<String> isModLoaded, Predicate<String> hasPage) {
        return markdown.lines().map(line -> line(line, isModLoaded, hasPage)).flatMap(Optional::stream).collect(Collectors.joining("\n", "", "\n"));
    }

    /** Empty when nothing of the line is left. */
    private static Optional<String> line(String line, Predicate<String> isModLoaded, Predicate<String> hasPage) {
        if (isShown(line, isModLoaded, hasPage)) {
            return Optional.of(line);
        }
        String kept = Arrays.stream(SENTENCE_END.split(line)).filter(sentence -> isShown(sentence, isModLoaded, hasPage)).collect(Collectors.joining(" "));
        return Optional.of(kept).filter(text -> !text.isEmpty());
    }

    private static boolean isShown(String text, Predicate<String> isModLoaded, Predicate<String> hasPage) {
        return OPTIONAL_MODS.entrySet().stream().noneMatch(mod -> text.contains(mod.getKey()) && !isModLoaded.test(mod.getValue()))
                && LINK.matcher(text).results().allMatch(link -> hasPage.test(link.group(1)));
    }
}
