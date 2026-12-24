package fr.thegostsniperfr.arffornia.client.jei;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.guide.MachineSheetScreen;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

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

    /**
     * JEI's uses key on a controller, in an inventory or in JEI's own lists, opens the machine's sheet, or its plan when
     * it has none. JEI alone would open on the crafting tab, because it puts first what the player can craft on the
     * spot. The same key on the plan's own slots still lists every use.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (ModList.get().isLoaded("jei") && event.getScreen() instanceof AbstractContainerScreen<?> screen && !isTyping(screen)
                && Jei.openPlan(screen.getSlotUnderMouse(), event.getKeyCode(), event.getScanCode())) {
            event.setCanceled(true);
        }
    }

    /** The creative search box is focused without the screen knowing, so the boxes themselves are asked. */
    private static boolean isTyping(AbstractContainerScreen<?> screen) {
        return screen.children().stream().anyMatch(child -> child instanceof EditBox box && box.canConsumeInput());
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

        private static boolean openPlan(@Nullable Slot slot, int keyCode, int scanCode) {
            IJeiRuntime jei = ArfforniaJeiPlugin.RUNTIME;
            if (jei == null || jei.getIngredientListOverlay().hasKeyboardFocus()
                    || !jei.getKeyMappings().getShowUses().isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
                return false;
            }
            ItemStack stack = slot != null ? slot.getItem() : listed(jei);
            List<MultiblockPlan> plans = pages.stream().filter(plan -> stack.is(plan.definition().trigger().asItem())).toList();
            if (plans.isEmpty()) {
                return false;
            }
            if (MachineSheetScreen.open(plans.getFirst().definition().id().getPath(), Minecraft.getInstance().screen)) {
                return true;
            }
            jei.getRecipesGui().showRecipes(jei.getRecipeManager().getRecipeCategory(StructureCategory.TYPE), plans, List.of());
            return true;
        }

        /** The item under the mouse in JEI's list or bookmarks, where a player looks up a controller they do not own yet. */
        private static ItemStack listed(IJeiRuntime jei) {
            ItemStack inList = jei.getIngredientListOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
            ItemStack stack = inList != null ? inList : jei.getBookmarkOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
            return stack != null ? stack : ItemStack.EMPTY;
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
