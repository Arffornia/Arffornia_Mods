package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialGuide;
import fr.thegostsniperfr.arffornia.multiblock.MachineWork;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import guideme.compiler.PageCompiler;
import guideme.compiler.ParsedGuidePage;
import guideme.internal.GuideRegistry;
import guideme.internal.MutableGuide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Keeps out of the guide the machines that are of no use with the loaded recipes ({@link MachineWork#useful}, the rule of
 * the machine sheets) and the sentences about mods that are not there. GuideME has no public way to do it, so this sets
 * the pages of its own guide object: the index, the search and the item links all follow. Loaded only with GuideME.
 */
final class GuidePages {
    private static final ResourceLocation GUIDE = ResourceLocation.parse(TutorialGuide.GUIDE);

    /** The guide GuideME built at the last resource reload, and all its pages. */
    @Nullable
    private static MutableGuide guide;
    private static List<ParsedGuidePage> all = List.of();
    /** The machines the pages were last chosen for. */
    @Nullable
    private static List<MultiblockDefinition> machines;

    private GuidePages() {
    }

    static void recipesChanged() {
        machines = null;
    }

    static boolean has(ResourceLocation page) {
        MutableGuide current = GuideRegistry.getById(GUIDE);
        return current != null && current.pageExists(page);
    }

    /** Cheap when nothing changed: a reload, other recipes and other machines arrive in any order. */
    static void tick() {
        MutableGuide current = GuideRegistry.getById(GUIDE);
        ClientLevel level = Minecraft.getInstance().level;
        if (current == null || level == null || current == guide && machines == MultiblockDefinitions.client()) {
            return;
        }
        if (current != guide) {
            guide = current;
            all = List.copyOf(current.getPages());
        }
        machines = MultiblockDefinitions.client();
        Map<ResourceLocation, ParsedGuidePage> shown = shown(level);
        guide.setPages(shown);
        Arffornia.LOGGER.info("Guide: {} of {} pages are about something this pack has", shown.size(), all.size());
    }

    private static Map<ResourceLocation, ParsedGuidePage> shown(ClientLevel level) {
        Set<String> idle = new HashSet<>(controllers(machines));
        idle.removeAll(controllers(MachineWork.useful(machines, level.getRecipeManager(), level.registryAccess())));
        List<ParsedGuidePage> kept = all.stream().filter(page -> itemIds(page).noneMatch(idle::contains)).toList();
        Set<String> hidden = all.stream().filter(page -> !kept.contains(page)).flatMap(GuidePages::itemIds).collect(Collectors.toSet());
        Map<ResourceLocation, ParsedGuidePage> pages = new HashMap<>();
        kept.forEach(page -> pages.put(page.getId(), forPack(page, hidden)));
        return pages;
    }

    private static Set<String> controllers(List<MultiblockDefinition> definitions) {
        return definitions.stream().map(machine -> BuiltInRegistries.BLOCK.getKey(machine.trigger()).toString()).collect(Collectors.toSet());
    }

    private static Stream<String> itemIds(ParsedGuidePage page) {
        return page.getFrontmatter().additionalProperties().get("item_ids") instanceof List<?> ids ? ids.stream().map(String::valueOf) : Stream.empty();
    }

    private static ParsedGuidePage forPack(ParsedGuidePage page, Set<String> hidden) {
        String folder = guide.getDefaultLanguage().equals(page.getLanguage()) ? "" : "_" + page.getLanguage() + "/";
        ResourceLocation file = page.getId().withPrefix(guide.getContentRootFolder() + "/" + folder);
        Resource resource = Minecraft.getInstance().getResourceManager().getResource(file).orElse(null);
        if (resource == null) {
            return page;
        }
        try (InputStream in = resource.open()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            String kept = GuideText.forPack(text, ModList.get()::isLoaded, id -> !hidden.contains(id));
            return kept.equals(text) ? page : PageCompiler.parse(page.getSourcePack(), page.getLanguage(), page.getId(), kept);
        } catch (IOException e) {
            Arffornia.LOGGER.warn("Guide page {} is shown whole: {}", page.getId(), e.getMessage());
            return page;
        }
    }
}
