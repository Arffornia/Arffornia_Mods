package fr.thegostsniperfr.arffornia.client.jei;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Opens JEI from Arffornia's own screens; does nothing without JEI. */
public final class JeiLookup {
    private JeiLookup() {
    }

    /** Shows how to make {@code stack}. */
    public static void recipe(ItemStack stack) {
        if (!stack.isEmpty() && ModList.get().isLoaded("jei")) {
            Jei.recipe(stack);
        }
    }

    /** Touches JEI's classes, so it loads only with JEI. */
    private static final class Jei {
        private static void recipe(ItemStack stack) {
            var jei = ArfforniaJeiPlugin.RUNTIME;
            if (jei != null) {
                jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack));
            }
        }
    }
}
