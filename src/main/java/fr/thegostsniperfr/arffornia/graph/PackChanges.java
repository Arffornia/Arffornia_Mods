package fr.thegostsniperfr.arffornia.graph;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.WithConditions;

import java.io.IOException;
import java.io.Reader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * The recipe files one data pack wins, read from the resource stacks: per recipe id, whether the game loaded the
 * pack's file and the recipe the pack below had at that id. Used for the website recipe pack, so a dump tells a ban
 * from a recipe that never existed and keeps the original a staged recipe replaced.
 *
 * @param written recipe ids the pack wrote and the game loaded, each with the recipe it replaced, if any
 * @param banned  recipe ids the pack wrote that the game did not load, each with the recipe it disabled, if any
 */
public record PackChanges(Map<ResourceLocation, Change> written, Map<ResourceLocation, Change> banned) {

    private static final FileToIdConverter RECIPES = FileToIdConverter.json("recipe");

    /**
     * @param original the recipe the pack below wins with at this id, empty when none loads there
     * @param reason   for a ban, {@code banned} (the pack's conditions fail) or {@code unreadable}; empty otherwise
     */
    public record Change(Optional<Recipe<?>> original, String reason) {
    }

    public static PackChanges read(ResourceManager resources, String packId, Set<ResourceLocation> loaded, RegistryOps<JsonElement> ops) {
        Map<ResourceLocation, Change> written = new TreeMap<>();
        Map<ResourceLocation, Change> banned = new TreeMap<>();
        RECIPES.listMatchingResourceStacks(resources).forEach((file, stack) -> {
            Resource top = stack.getLast();
            if (!top.sourcePackId().equals(packId)) {
                return;
            }
            ResourceLocation id = RECIPES.fileToId(file);
            // Only the top file of a stack loads: without the pack, the file just below it would.
            Optional<Recipe<?>> original = stack.size() < 2 ? Optional.empty() : decode(stack.get(stack.size() - 2), id, ops);
            if (loaded.contains(id)) {
                written.put(id, new Change(original, ""));
            } else {
                banned.put(id, new Change(original, disabled(top, id, ops) ? "banned" : "unreadable"));
            }
        });
        return new PackChanges(written, banned);
    }

    private static boolean disabled(Resource resource, ResourceLocation id, RegistryOps<JsonElement> ops) {
        Optional<JsonElement> json = parse(resource, id);
        try {
            return json.isPresent() && !ICondition.conditionsMatched(ops, json.get());
        } catch (RuntimeException e) {
            // An unknown condition type throws; the game skipped the file the same way, so it is unreadable, not banned.
            Arffornia.LOGGER.warn("Recipe graph dump: cannot read the conditions of {} from pack {}: {}", id, resource.sourcePackId(), e.getMessage());
            return false;
        }
    }

    private static Optional<Recipe<?>> decode(Resource resource, ResourceLocation id, RegistryOps<JsonElement> ops) {
        return parse(resource, id).flatMap(json -> Recipe.CONDITIONAL_CODEC.parse(ops, json).result()
                .flatMap(conditional -> conditional.map(WithConditions::carrier)));
    }

    private static Optional<JsonElement> parse(Resource resource, ResourceLocation id) {
        try (Reader reader = resource.openAsReader()) {
            return Optional.of(JsonParser.parseReader(reader));
        } catch (IOException | JsonParseException e) {
            Arffornia.LOGGER.warn("Recipe graph dump: cannot read {} from pack {}: {}", id, resource.sourcePackId(), e.getMessage());
            return Optional.empty();
        }
    }

    public static List<String> ids(Map<ResourceLocation, Change> changes) {
        return changes.keySet().stream().map(ResourceLocation::toString).toList();
    }
}
