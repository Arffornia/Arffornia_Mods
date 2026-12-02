package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Either;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * The tutorials the server knows, read from data packs. A file that fails is refused with its path and the error,
 * and the version loaded before stays active (spec 023 Tutorial definition). Read and replaced on the server thread.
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
        tutorials = new LinkedHashMap<>(next);
        lastErrors = List.copyOf(errors);
        return lastErrors;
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
