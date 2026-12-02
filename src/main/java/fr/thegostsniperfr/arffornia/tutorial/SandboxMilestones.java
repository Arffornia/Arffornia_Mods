package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The milestones a plot's sandbox progression can deliver, {@code data/<namespace>/arffornia_tutorial_milestone/<key>.json}:
 * a title in English and French, the stage and what to deliver. The tour plays without the website (D2), so a
 * sandbox milestone cannot be read from it.
 */
public final class SandboxMilestones extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "arffornia_tutorial_milestone";

    public record Milestone(String key, Map<String, String> title, int stage, List<ItemStack> deliver, List<ItemStack> unlocks) {
        public String title(@Nullable String language) {
            String code = language == null ? "en" : language.toLowerCase(Locale.ROOT);
            return title.getOrDefault(code.length() > 2 ? code.substring(0, 2) : code, title.getOrDefault("en", key));
        }

        public ArfforniaApiDtos.MilestoneDetails details(@Nullable String language) {
            List<ArfforniaApiDtos.MilestoneRequirement> requirements = deliver.stream()
                    .map(stack -> new ArfforniaApiDtos.MilestoneRequirement(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                            stack.getHoverName().getString(), stack.getCount()))
                    .toList();
            List<ArfforniaApiDtos.MilestoneUnlock> unlocked = unlocks.stream()
                    .map(stack -> new ArfforniaApiDtos.MilestoneUnlock(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                            stack.getHoverName().getString(), null))
                    .toList();
            return new ArfforniaApiDtos.MilestoneDetails(0, key, title(language), "", 0, stage, 0, unlocked, requirements);
        }
    }

    private static volatile Map<String, Milestone> milestones = Map.of();

    public SandboxMilestones() {
        super(new com.google.gson.Gson(), DIRECTORY);
    }

    public static Optional<Milestone> get(@Nullable String key) {
        return key == null ? Optional.empty() : Optional.ofNullable(milestones.get(key));
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        Map<String, Milestone> loaded = new HashMap<>();
        files.forEach((id, json) -> {
            try {
                loaded.put(id.getPath(), parse(id.getPath(), json.getAsJsonObject()));
            } catch (RuntimeException e) {
                Arffornia.LOGGER.error("Sandbox milestone {} refused: {}", id, e.getMessage());
            }
        });
        milestones = Map.copyOf(loaded);
    }

    static Milestone parse(String key, JsonObject json) {
        Map<String, String> title = new HashMap<>();
        json.getAsJsonObject("title").entrySet().forEach(e -> title.put(e.getKey(), e.getValue().getAsString()));
        List<ItemStack> deliver = stacks(json, "deliver");
        if (deliver.isEmpty()) {
            throw new IllegalArgumentException("deliver is empty");
        }
        return new Milestone(key, Map.copyOf(title), json.has("stage") ? json.get("stage").getAsInt() : 1, deliver, stacks(json, "unlocks"));
    }

    private static List<ItemStack> stacks(JsonObject json, String field) {
        List<ItemStack> stacks = new ArrayList<>();
        if (!json.has(field)) {
            return stacks;
        }
        for (JsonElement entry : json.getAsJsonArray(field)) {
            JsonObject item = entry.getAsJsonObject();
            ResourceLocation itemId = ResourceLocation.parse(item.get("item").getAsString());
            Optional<net.minecraft.world.item.Item> found = BuiltInRegistries.ITEM.getOptional(itemId);
            if (found.isEmpty()) {
                throw new IllegalArgumentException("unknown item " + itemId);
            }
            stacks.add(new ItemStack(found.get(), item.has("count") ? item.get("count").getAsInt() : 1));
        }
        return List.copyOf(stacks);
    }
}
