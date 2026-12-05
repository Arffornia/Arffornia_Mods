package fr.thegostsniperfr.arffornia.client.keys;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure logic of the pack's default key bindings: the snapshot written by {@link KeyBindingDump}, the conflict rule of
 * the Controls screen, the pack defaults file and which of its entries a client still has to take.
 */
public final class PackKeys {
    public static final String UNBOUND = "key.keyboard.unknown";
    public static final String NO_MODIFIER = "NONE";

    /** One key binding: its name, key and modifier as {@code options.txt} writes them, its conflict context and category. */
    public record Binding(String name, String key, String modifier, String context, String category) {
        public Binding with(Key key) {
            return new Binding(this.name, key.key(), key.modifier(), this.context, this.category);
        }

        public boolean isBound() {
            return !UNBOUND.equals(this.key);
        }
    }

    /** A key and its modifier. */
    public record Key(String key, String modifier) {
    }

    private PackKeys() {
    }

    /** First line of the conflicts snapshot: tells a stale snapshot from one measured with the current defaults. */
    public static String defaultsStamp(byte[] defaultsFile) {
        try {
            return "# pack-defaults sha256 " + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(defaultsFile));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static List<String> format(List<Binding> bindings) {
        return bindings.stream()
                .sorted(Comparator.comparing(Binding::name))
                .map(b -> String.join(" ", b.name(), b.key(), b.modifier(), b.context(), b.category()))
                .toList();
    }

    public static List<Binding> parseSnapshot(List<String> lines) {
        List<Binding> bindings = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            String[] parts = line.trim().split(" ", 5);
            if (parts.length != 5) {
                throw new IllegalArgumentException("bad key snapshot line: " + line);
            }
            bindings.add(new Binding(parts[0], parts[1], parts[2], parts[3], parts[4]));
        }
        return bindings;
    }

    /**
     * The pack defaults file: one {@code <name> <key> [<modifier>]} per line, {@code #} starts a comment.
     * A name listed twice is an error, so a later line can never silently undo an earlier one.
     */
    public static Map<String, Key> parseDefaults(List<String> lines) {
        Map<String, Key> defaults = new LinkedHashMap<>();
        for (String raw : lines) {
            int hash = raw.indexOf('#');
            String line = (hash >= 0 ? raw.substring(0, hash) : raw).trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\s+");
            if (parts.length < 2 || parts.length > 3) {
                throw new IllegalArgumentException("bad key default line: " + raw);
            }
            Key key = new Key(parts[1], parts.length == 3 ? parts[2] : NO_MODIFIER);
            if (defaults.put(parts[0], key) != null) {
                throw new IllegalArgumentException("key default listed twice: " + parts[0]);
            }
        }
        return defaults;
    }

    /** The binding names saved in an {@code options.txt}: a saved binding is the player's, whatever its value. */
    public static Set<String> savedNames(List<String> optionsLines) {
        Set<String> names = new HashSet<>();
        for (String line : optionsLines) {
            if (line.startsWith("key_")) {
                int colon = line.indexOf(':');
                if (colon > 4) {
                    names.add(line.substring(4, colon));
                }
            }
        }
        return names;
    }

    /** The pack defaults this client takes: those of registered bindings that its {@code options.txt} does not hold yet. */
    public static Map<String, Key> toApply(Map<String, Key> defaults, Set<String> saved, Set<String> registered) {
        Map<String, Key> apply = new LinkedHashMap<>();
        defaults.forEach((name, key) -> {
            if (registered.contains(name) && !saved.contains(name)) {
                apply.put(name, key);
            }
        });
        return apply;
    }

    /** The bindings with the pack defaults applied. */
    public static List<Binding> withDefaults(List<Binding> bindings, Map<String, Key> defaults) {
        return bindings.stream().map(b -> defaults.containsKey(b.name()) ? b.with(defaults.get(b.name())) : b).toList();
    }

    /** Pairs the Controls screen shows in red, for bound keys. */
    public static List<List<Binding>> conflicts(List<Binding> bindings) {
        List<Binding> bound = bindings.stream().filter(Binding::isBound).sorted(Comparator.comparing(Binding::name)).toList();
        List<List<Binding>> pairs = new ArrayList<>();
        for (int i = 0; i < bound.size(); i++) {
            for (int j = i + 1; j < bound.size(); j++) {
                if (same(bound.get(i), bound.get(j))) {
                    pairs.add(List.of(bound.get(i), bound.get(j)));
                }
            }
        }
        return pairs;
    }

    /**
     * NeoForge's {@code KeyMapping.same}, which the Controls screen uses to flag a conflict. A modifier key bound alone
     * (left shift, for instance) also clashes with every binding that uses it as a modifier.
     */
    static boolean same(Binding a, Binding b) {
        if (contextsConflict(a.context(), b.context())) {
            if (modifierMatches(a.modifier(), b.key()) || modifierMatches(b.modifier(), a.key())) {
                return true;
            }
            if (a.key().equals(b.key())) {
                return a.modifier().equals(b.modifier())
                        || (contextsConflict(a.context(), "IN_GAME") && (NO_MODIFIER.equals(a.modifier()) || NO_MODIFIER.equals(b.modifier())));
            }
            return false;
        }
        return a.key().equals(b.key());
    }

    private static boolean contextsConflict(String a, String b) {
        return conflictsOneWay(a, b) || conflictsOneWay(b, a);
    }

    /** UNIVERSAL conflicts with every context; GUI and IN_GAME only with themselves. Unknown contexts count as UNIVERSAL. */
    private static boolean conflictsOneWay(String context, String other) {
        return switch (context) {
            case "GUI", "IN_GAME" -> context.equals(other);
            default -> true;
        };
    }

    private static boolean modifierMatches(String modifier, String key) {
        return switch (modifier) {
            case "CONTROL" -> key.equals("key.keyboard.left.control") || key.equals("key.keyboard.right.control");
            case "SHIFT" -> key.equals("key.keyboard.left.shift") || key.equals("key.keyboard.right.shift");
            case "ALT" -> key.equals("key.keyboard.left.alt") || key.equals("key.keyboard.right.alt");
            default -> false;
        };
    }
}
