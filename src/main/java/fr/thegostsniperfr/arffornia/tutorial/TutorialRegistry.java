package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * The tutorials the server knows, read from data packs. A file that fails is refused with its path and the error,
 * and the version loaded before stays active (spec 023 Tutorial definition). A tutorial naming a sandbox milestone, an item
 * or a block that did not load (a pack mod missing, a sandbox milestone refused) is refused too, with no previous
 * version: it would leave its players on a goal that cannot be reached. Read and replaced on the server thread.
 */
public final class TutorialRegistry {
    /** A refused file: its path in the data pack and why. */
    public record LoadError(String path, String message) {
        @Override
        public String toString() {
            return path + ": " + message;
        }
    }

    public static final String DIRECTORY = "arffornia_tutorial";

    private static volatile Map<ResourceLocation, TutorialDef> tutorials = Map.of();
    private static volatile List<LoadError> lastErrors = List.of();

    private TutorialRegistry() {
    }

    public static Optional<TutorialDef> get(ResourceLocation id) {
        return Optional.ofNullable(tutorials.get(id));
    }

    public static Collection<TutorialDef> all() {
        return tutorials.values();
    }

    public static List<LoadError> lastErrors() {
        return lastErrors;
    }

    public static String path(ResourceLocation id) {
        return "data/" + id.getNamespace() + "/" + DIRECTORY + "/" + id.getPath() + ".json";
    }

    /**
     * Replaces the tutorials with those read from the data packs, each a parsed JSON or the error that made it
     * unreadable. Returns the refused files.
     */
    public static List<LoadError> apply(Map<ResourceLocation, Either<JsonElement, String>> files) {
        return apply(files, Content.LOADED);
    }

    /** What is loaded on this server, asked of the content a tutorial names. */
    public interface Content {
        boolean item(ResourceLocation id);

        boolean block(ResourceLocation id);

        boolean sandboxMilestone(String key);

        Content LOADED = new Content() {
            @Override
            public boolean item(ResourceLocation id) {
                return BuiltInRegistries.ITEM.containsKey(id);
            }

            @Override
            public boolean block(ResourceLocation id) {
                return BuiltInRegistries.BLOCK.containsKey(id);
            }

            @Override
            public boolean sandboxMilestone(String key) {
                return SandboxMilestones.get(key).isPresent();
            }
        };
    }

    static List<LoadError> apply(Map<ResourceLocation, Either<JsonElement, String>> files, Content content) {
        Map<ResourceLocation, TutorialDef> next = new TreeMap<>();
        List<LoadError> errors = new ArrayList<>();
        files.forEach((id, file) -> {
            try {
                JsonElement json = file.map(j -> j, error -> {
                    throw new IllegalArgumentException(error);
                });
                next.put(id, TutorialParser.parse(id, json));
            } catch (TutorialFormatException | IllegalArgumentException e) {
                errors.add(new LoadError(path(id), e.getMessage()));
                TutorialDef previous = tutorials.get(id);
                if (previous != null) {
                    next.put(id, previous);
                }
            }
        });
        next.values().removeIf(def -> {
            Set<String> missing = missingContent(def, content);
            boolean alreadyRefused = errors.stream().anyMatch(e -> e.path().equals(path(def.id())));
            if (!missing.isEmpty() && !alreadyRefused) {
                errors.add(new LoadError(path(def.id()), "needs content that did not load: " + String.join(", ", missing)));
            }
            return !missing.isEmpty();
        });
        tutorials = new LinkedHashMap<>(next);
        lastErrors = List.copyOf(errors);
        return lastErrors;
    }

    /**
     * The sandbox milestones (plot tutorials only: a world tutorial names the website's), items and blocks its steps
     * name that are not loaded. Tags and icons are not checked: an empty tag or a blank icon strands no one. Nor are tips:
     * each stands alone, and one about a missing item never shows.
     */
    static Set<String> missingContent(TutorialDef def, Content content) {
        Set<String> missing = new TreeSet<>();
        if (def.space().type() == TutorialSpace.Type.TIPS) {
            return missing;
        }
        for (TutorialStep step : def.steps()) {
            List<JsonObject> args = new ArrayList<>();
            args.add(step.completeWhen().args());
            for (List<TutorialAction> actions : List.of(step.onEnter(), step.onComplete(), step.solution())) {
                actions.forEach(action -> args.add(action.args()));
            }
            for (JsonObject arg : args) {
                String milestone = string(arg, "milestone");
                if (def.space().isInstanced() && milestone != null && !content.sandboxMilestone(milestone)) {
                    missing.add("sandbox milestone " + milestone);
                }
                checkId(arg, "item", content::item, missing);
                checkId(arg, "block", content::block, missing);
            }
        }
        return missing;
    }

    private static String string(JsonObject arg, String field) {
        return arg.has(field) && arg.get(field).isJsonPrimitive() ? arg.get(field).getAsString() : null;
    }

    private static void checkId(JsonObject arg, String field, Predicate<ResourceLocation> loaded, Set<String> missing) {
        String value = string(arg, field);
        ResourceLocation id = value == null || value.startsWith("#") ? null : ResourceLocation.tryParse(value);
        if (id != null && !loaded.test(id)) {
            missing.add(field + " " + value);
        }
    }

    /** For GameTests and the author's test command: puts tutorials in place without a data pack. */
    public static void put(TutorialDef def) {
        Map<ResourceLocation, TutorialDef> next = new LinkedHashMap<>(tutorials);
        next.put(def.id(), def);
        tutorials = next;
    }

    public static void remove(Set<ResourceLocation> ids) {
        Map<ResourceLocation, TutorialDef> next = new LinkedHashMap<>(tutorials);
        ids.forEach(next::remove);
        tutorials = next;
    }
}
