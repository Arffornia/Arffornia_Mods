package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.screen.CrafterScreen;
import fr.thegostsniperfr.arffornia.recipe.CrafterRecipes;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedDelegatingRecipe;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedShapedRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public class ArfforniaJeiPlugin implements IModPlugin {
    public static IJeiRuntime RUNTIME;

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "jei_plugin");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        RUNTIME = jeiRuntime;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new CrafterRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new AcceleratorRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        StagedCraftingExtension staged = new StagedCraftingExtension();
        registration.getCraftingCategory().<StagedCraftingRecipe>addExtension(StagedShapedRecipe.class, staged);
        registration.getCraftingCategory().<StagedCraftingRecipe>addExtension(StagedDelegatingRecipe.class, staged);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        registration.addRecipes(CrafterRecipeCategory.CRAFTER_RECIPE_TYPE, CrafterRecipes.all(Minecraft.getInstance().level.getRecipeManager()).stream()
                .filter(holder -> holder.value().stage().filter(stage -> stage.startsWith(Stages.TUTORIAL_PREFIX)).isEmpty())
                .toList());
        registration.addRecipes(AcceleratorRecipeCategory.TYPE,
                Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.CRAFTER_BLOCK.get()), CrafterRecipeCategory.CRAFTER_RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.INJECTOR_CONTROLLER.get()), AcceleratorRecipeCategory.TYPE);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(
                CrafterScreen.class,
                80 + 76,
                35,
                24,
                16,
                CrafterRecipeCategory.CRAFTER_RECIPE_TYPE
        );
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new CrafterRecipeTransferHandler(), CrafterRecipeCategory.CRAFTER_RECIPE_TYPE);
    }
}