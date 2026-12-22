package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedDelegatingRecipe;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedShapedRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@JeiPlugin
public class ArfforniaJeiPlugin implements IModPlugin {
    public static IJeiRuntime RUNTIME;
    @Nullable
    private MachineRecipeCategory assembler;

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "jei_plugin");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        RUNTIME = jeiRuntime;
    }

    @Override
    public void onRuntimeUnavailable() {
        RUNTIME = null;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new AcceleratorRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
        assembler = new MachineRecipeCategory(registration.getJeiHelpers().getGuiHelper(), MachineTypes.ASSEMBLER, ModBlocks.ASSEMBLER_CONTROLLER.get());
        registration.addRecipeCategories(assembler);
        registration.addRecipeCategories(new StructureCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        StagedCraftingExtension staged = new StagedCraftingExtension();
        registration.getCraftingCategory().<StagedCraftingRecipe>addExtension(StagedShapedRecipe.class, staged);
        registration.getCraftingCategory().<StagedCraftingRecipe>addExtension(StagedDelegatingRecipe.class, staged);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(StructureCategory.TYPE, StructurePages.Jei.start());
        if (Minecraft.getInstance().level == null) {
            return;
        }
        registration.addRecipes(AcceleratorRecipeCategory.TYPE,
                Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()));
        if (assembler != null) {
            registration.addRecipes(assembler.type(), Minecraft.getInstance().level.getRecipeManager()
                    .getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().filter(assembler::accepts).toList());
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.INJECTOR_CONTROLLER.get()), AcceleratorRecipeCategory.TYPE);
        if (assembler != null) {
            registration.addRecipeCatalyst(new ItemStack(ModBlocks.ASSEMBLER_CONTROLLER.get()), assembler.type());
        }
    }
}