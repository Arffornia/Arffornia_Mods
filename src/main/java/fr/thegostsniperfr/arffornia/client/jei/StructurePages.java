package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import mezz.jei.api.recipe.IRecipeManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Keeps JEI's structure pages equal to the definitions the server sent, which may arrive after JEI has started. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StructurePages {
    private static List<MultiblockDefinition> shown = List.of();

    private StructurePages() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (ModList.get().isLoaded("jei")) {
            Jei.refresh();
        }
    }

    /** Touches JEI's classes, so it loads only with JEI. */
    static final class Jei {
        private static List<MultiblockPlan> pages = List.of();

        private Jei() {
        }

        /** The pages JEI starts with. JEI reads its bookmarks right after, so a page added later would lose its bookmark. */
        static List<MultiblockPlan> start() {
            shown = MultiblockDefinitions.client();
            pages = plans(shown);
            return pages;
        }

        private static List<MultiblockPlan> plans(List<MultiblockDefinition> definitions) {
            List<MultiblockPlan> plans = new ArrayList<>();
            for (MultiblockDefinition definition : definitions) {
                try {
                    plans.add(MultiblockPlan.of(definition));
                } catch (RuntimeException e) {
                    Arffornia.LOGGER.error("No JEI page for the structure {}: the server sent a definition that has no plan", definition.id(), e);
                }
            }
            plans.sort(Comparator.comparingInt(plan -> plan.blocks().size()));
            return List.copyOf(plans);
        }

        private static void refresh() {
            List<MultiblockDefinition> known = MultiblockDefinitions.client();
            if (ArfforniaJeiPlugin.RUNTIME == null || known == shown) {
                return;
            }
            IRecipeManager recipes = ArfforniaJeiPlugin.RUNTIME.getRecipeManager();
            if (!pages.isEmpty()) {
                recipes.hideRecipes(StructureCategory.TYPE, pages);
            }
            pages = plans(known);
            shown = known;
            if (!pages.isEmpty()) {
                recipes.addRecipes(StructureCategory.TYPE, pages);
            }
        }
    }
}
