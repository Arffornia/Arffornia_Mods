package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.help.HelpSearch.Entry;
import fr.thegostsniperfr.arffornia.client.help.HelpSearch.Kind;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What {@link HelpSearch} looks through on this client, in its language: topics, our guide, and every item with a recipe. */
public final class HelpIndex {
    private static final String GUIDE = "guides/arffornia/guide";

    /** A question newcomers ask, {@code gui.arffornia.howto.<id>}, with the words it is asked in ({@code .words}). */
    public record Topic(String id, Show show, String arg) {
    }

    /** The {@code arg} of a {@link Show#WORLD} topic that opens the keys to know. */
    static final String KEYS = "keys";
    /** The {@code arg} of a {@link Show#WORLD} topic that opens the players to team up with. */
    static final String FRIEND = "friend";
    /** The {@code arg} of a {@link Show#WORLD} topic that opens the chat with the team command typed. */
    static final String TEAM_CHAT = "team_chat";
    /** The {@code arg} of a {@link Show#WORLD} topic that opens the sound sliders. */
    static final String SOUND = "sound";
    private static final String PACK_BASICS = "getting-started/pack-basics.md";

    public static final List<Topic> TOPICS = List.of(
            new Topic("power", Show.GUIDE, "getting-started/electricity.md"),
            new Topic("steel", Show.RECIPE, "arffornia:crucible_steel_ingot"),
            new Topic("machine", Show.GUIDE, "multiblocks/index.md"),
            new Topic("line", Show.TUTORIAL, "arffornia:first_line"),
            new Topic("elevator", Show.RECIPE, "arffornia:space_elevator"),
            new Topic("deliver", Show.GUIDE, "getting-started/rules.md"),
            new Topic("goals", Show.GOALS, ""),
            new Topic("recipe", Show.WORLD, KEYS),
            new Topic("claim", Show.GUIDE, "getting-started/building.md"),
            new Topic("team", Show.WORLD, FRIEND),
            new Topic("tour", Show.TUTORIAL, "arffornia:new_player"),
            new Topic("paths", Show.PATHS, ""),
            new Topic("keys", Show.WORLD, KEYS),
            new Topic("map", Show.GUIDE, PACK_BASICS),
            new Topic("grave", Show.GUIDE, PACK_BASICS),
            new Topic("chat", Show.WORLD, TEAM_CHAT),
            new Topic("slow", Show.GUIDE, PACK_BASICS),
            new Topic("size", Show.GUIDE, PACK_BASICS),
            new Topic("rewards", Show.GUIDE, PACK_BASICS),
            new Topic("sound", Show.WORLD, SOUND),
            new Topic("home", Show.GUIDE, "getting-started/home.md"),
            new Topic("ores", Show.GUIDE, "getting-started/new-ores.md"),
            new Topic("turning", Show.GUIDE, "getting-started/turning.md"),
            new Topic("cables", Show.GUIDE, "getting-started/cables.md"),
            new Topic("network", Show.GUIDE, "getting-started/first-network.md"),
            new Topic("doubling", Show.GUIDE, "getting-started/ore-doubling.md"),
            new Topic("pipes", Show.GUIDE, "getting-started/pipes.md"),
            new Topic("running", Show.GUIDE, "getting-started/keep-running.md"),
            new Topic("essence", Show.GUIDE, "getting-started/green-thumb.md"),
            new Topic("tidy", Show.GUIDE, PACK_BASICS),
            new Topic("food", Show.RECIPE, "minecraft:bread"));

    /** Topics whose doing fits in one sentence, the one their tip already says. */
    private static final Map<String, String> HOW = Map.of(
            "claim", "tutorial.arffornia.field_guide.claim.text",
            "map", "tutorial.arffornia.field_guide.map.text",
            "grave", "tutorial.arffornia.field_guide.grave.text",
            "home", "gui.arffornia.howto.home.how",
            "size", "gui.arffornia.howto.size.how",
            "rewards", "gui.arffornia.howto.rewards.how");

    private HelpIndex() {
    }

    /** What to do about {@code answer}, in a sentence, or null when only its page says it. */
    @Nullable
    static Component how(Entry answer) {
        return answer.kind() != Kind.TOPIC ? null : TOPICS.stream().filter(topic -> HOW.containsKey(topic.id()) && I18n.get("gui.arffornia.howto." + topic.id()).equals(answer.title()))
                .findFirst().map(topic -> Component.translatable(HOW.get(topic.id()))).orElse(null);
    }

    static List<Entry> topics() {
        return TOPICS.stream().map(topic -> new Entry(Kind.TOPIC, I18n.get("gui.arffornia.howto." + topic.id()),
                I18n.get("gui.arffornia.howto." + topic.id() + ".words"), "", topic.show(), topic.arg())).toList();
    }

    /** Everything but the goals, which the server names. */
    static List<HelpSearch.Indexed> build() {
        List<Entry> entries = new ArrayList<>(topics());
        entries.addAll(pages(Minecraft.getInstance().options.languageCode));
        entries.addAll(recipes());
        return HelpSearch.index(entries);
    }

    static List<HelpSearch.Indexed> goals(Map<String, String> titles) {
        return HelpSearch.index(titles.entrySet().stream().map(goal -> new Entry(Kind.GOAL, goal.getValue(), "", "", Show.GOALS, goal.getKey())).toList());
    }

    private static List<Entry> pages(String language) {
        String translated = "_" + language + "/";
        Map<String, String> pages = new TreeMap<>();
        Minecraft.getInstance().getResourceManager().listResources(GUIDE, id -> id.getNamespace().equals(Arffornia.MODID) && id.getPath().endsWith(".md"))
                .forEach((id, resource) -> {
                    String path = id.getPath().substring(GUIDE.length() + 1);
                    boolean isTranslated = path.startsWith(translated);
                    if (!isTranslated && path.startsWith("_")) {
                        return;
                    }
                    try (var in = resource.open()) {
                        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        if (isTranslated) {
                            pages.put(path.substring(translated.length()), text);
                        } else {
                            pages.putIfAbsent(path, text);
                        }
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
        return pages.entrySet().stream().map(page -> HelpSearch.page(page.getKey(), page.getValue())).toList();
    }

    private static List<Entry> recipes() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return List.of();
        }
        return RecipeResults.madeBy(level.getRecipeManager().getRecipes(), level.registryAccess()).stream().map(HelpIndex::recipe).toList();
    }

    private static Entry recipe(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return new Entry(Kind.RECIPE, new ItemStack(item).getHoverName().getString(), "", "", Show.RECIPE, id.toString());
    }
}
