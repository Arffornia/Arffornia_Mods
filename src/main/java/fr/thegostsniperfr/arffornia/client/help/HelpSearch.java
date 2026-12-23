package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.help.NextStep.Show;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * "How do I...?": finds the answers of a plain question among topics, guide pages, goals and recipes. Words count, not
 * their order, accents, plural or one typo. It runs on the client, offline.
 */
public final class HelpSearch {
    /** What an answer is, the most useful first when two match as well. */
    public enum Kind { TOPIC, GUIDE, GOAL, RECIPE }

    /** An answer: its title as shown, the words that also lead to it, and what it opens. */
    public record Entry(Kind kind, String title, String words, String body, Show show, String arg) {
    }

    /** Words of a question that say nothing about its subject, in French and English, without accents. */
    private static final Set<String> EMPTY_WORDS = Stream.of(
            "a", "ai", "au", "aux", "avec", "avoir", "c", "ce", "cest", "comment", "dans", "de", "des", "du", "d", "en", "est", "et", "faire", "fais", "fait",
            "faut", "il", "j", "je", "l", "la", "le", "les", "ma", "mes", "mon", "ne", "on", "ou", "par", "pas", "peut", "peux", "pour", "qu", "que", "quel", "quelle",
            "quoi", "s", "sa", "se", "son", "sur", "t", "ta", "tes", "ton", "tu", "un", "une", "y",
            "an", "and", "are", "can", "do", "does", "for", "get", "have", "how", "i", "in", "is", "it", "make", "me", "my", "of", "or", "the", "to", "what",
            "where", "with", "you", "your").map(HelpSearch::singular).collect(Collectors.toSet());

    private static final int EXACT = 10;
    private static final int PREFIX = 7;
    private static final int TYPO = 5;
    private static final int BODY = 1;
    private static final int PREFIX_FROM = 3;
    private static final int TYPO_FROM = 5;

    private HelpSearch() {
    }

    /** An entry with its words already cut, so that typing a letter does not read the whole guide again. */
    public record Indexed(Entry entry, List<String> title, List<String> also, Set<String> body) {
    }

    public static List<Indexed> index(List<Entry> entries) {
        return entries.stream().map(entry -> new Indexed(entry, words(entry.title()), words(entry.words()), Set.copyOf(words(entry.body())))).toList();
    }

    public static List<Entry> find(String question, List<Indexed> entries, int limit) {
        List<String> asked = words(question);
        List<String> useful = asked.stream().filter(word -> !EMPTY_WORDS.contains(word)).toList();
        List<String> wanted = useful.isEmpty() ? asked : useful;
        if (wanted.isEmpty()) {
            return List.of();
        }
        Set<String> mistyped = wanted.stream().filter(word -> entries.stream().noneMatch(entry -> best(word, entry.title(), false) > 0
                || best(word, entry.also(), false) > 0)).collect(Collectors.toSet());
        record Scored(Entry entry, double score) {
        }
        return entries.stream().map(entry -> new Scored(entry.entry(), score(wanted, mistyped, entry))).filter(scored -> scored.score() > 0)
                .sorted(Comparator.comparingDouble(Scored::score).reversed().thenComparing(scored -> scored.entry().kind())
                        .thenComparing(scored -> scored.entry().title().length()).thenComparing(scored -> scored.entry().title()))
                .limit(limit).map(Scored::entry).toList();
    }

    private static double score(List<String> wanted, Set<String> mistyped, Indexed entry) {
        List<String> title = entry.title();
        int sum = 0;
        int matched = 0;
        for (String word : wanted) {
            int inTitle = best(word, title, mistyped.contains(word));
            int score = Math.max(inTitle, Math.max(best(word, entry.also(), mistyped.contains(word)), entry.body().contains(word) ? BODY : 0));
            sum += score;
            matched += score > 0 ? 1 : 0;
        }
        // A title with nothing else in it answers better than one that only contains the word.
        double share = matched / (double) wanted.size();
        double exactness = title.isEmpty() ? 0 : 2.0 * matched / Math.max(title.size(), matched);
        double topic = matched > 0 && entry.entry().kind() == Kind.TOPIC ? 4 : 0;
        return matched == 0 ? 0 : sum / (double) wanted.size() * share + (sum > BODY * matched ? exactness + topic : 0);
    }

    /** @param typos only for a word found nowhere as it is written, or "power" would also find powders and towers */
    private static int best(String word, List<String> among, boolean typos) {
        int best = 0;
        for (String known : among) {
            if (known.equals(word)) {
                return EXACT;
            }
            if (word.length() >= PREFIX_FROM && known.startsWith(word) || known.length() >= TYPO_FROM && word.startsWith(known)) {
                best = Math.max(best, PREFIX);
            } else if (typos && word.length() >= TYPO_FROM && isOneTypoAway(word, known)) {
                best = Math.max(best, TYPO);
            }
        }
        return best;
    }

    static boolean isOneTypoAway(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) {
            return false;
        }
        int same = 0;
        while (same < Math.min(a.length(), b.length()) && a.charAt(same) == b.charAt(same)) {
            same++;
        }
        String restA = a.substring(same);
        String restB = b.substring(same);
        if (restA.length() == restB.length()) {
            boolean swapped = restA.length() >= 2 && restA.charAt(0) == restB.charAt(1) && restA.charAt(1) == restB.charAt(0)
                    && restA.substring(2).equals(restB.substring(2));
            return restA.isEmpty() || swapped || restA.substring(1).equals(restB.substring(1));
        }
        return restA.length() > restB.length() ? restA.substring(1).equals(restB) : restB.substring(1).equals(restA);
    }

    /** Lower case, no accent, no plural mark. */
    static List<String> words(String text) {
        String plain = Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace("\u0153", "oe"), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Stream.of(plain.split("[^a-z0-9]+")).filter(word -> !word.isEmpty())
                .map(HelpSearch::singular).distinct().toList();
    }

    private static String singular(String word) {
        return word.length() > 3 && (word.endsWith("s") || word.endsWith("x")) ? word.substring(0, word.length() - 1) : word;
    }

    /** What a guide page is about: its title, its headings as words, its text without markup. */
    static Entry page(String path, String markdown) {
        String title = path;
        List<String> headings = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        boolean inHead = false;
        for (String line : Arrays.asList(markdown.split("\\R"))) {
            if (line.equals("---")) {
                inHead = !inHead;
            } else if (inHead) {
                if (line.strip().startsWith("title:")) {
                    title = line.substring(line.indexOf(':') + 1).strip();
                }
            } else if (line.startsWith("## ")) {
                headings.add(line.substring(3));
            } else {
                body.append(line.replaceAll("<[^>]*>?", " ")).append(' ');
            }
        }
        return new Entry(Kind.GUIDE, title, String.join(" ", headings), body.toString(), Show.GUIDE, path);
    }
}
