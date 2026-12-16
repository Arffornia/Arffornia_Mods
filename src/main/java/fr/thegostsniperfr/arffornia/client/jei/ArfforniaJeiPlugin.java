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
import fr.thegostsniperfr.arffornia.client.screen.MachineScreen;
import fr.thegostsniperfr.arffornia.client.screen.RecipeViewer;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@JeiPlugin
public class ArfforniaJeiPlugin implements IModPlugin {
    public static IJeiRuntime RUNTIME;
    @Nullable
    private MachineRecipeCategory assembler;
    @Nullable
    private MachineRecipeCategory smelter;

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "jei_plugin");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        RUNTIME = jeiRuntime;
        RecipeViewer.set(new JeiRecipeViewer(jeiRuntime));
    }

    @Override
    public void onRuntimeUnavailable() {
        RecipeViewer.set(RecipeViewer.NONE);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(MachineScreen.class, new IGuiContainerHandler<MachineScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(MachineScreen screen) {
                return screen.tabAreas().stream().map(a -> new Rect2i(a[0], a[1], a[2], a[3])).toList();
            }
        });
    }

    /** The machine screens' recipes tab: the machine's JEI category, when it has one. */
    private record JeiRecipeViewer(IJeiRuntime runtime) implements RecipeViewer {
        /** Machines whose recipes JEI shows under another id. */
        private static final Map<ResourceLocation, ResourceLocation> CATEGORIES = Map.of(
                MachineTypes.INJECTOR.id(), AcceleratorRecipeCategory.TYPE.getUid());

        private Optional<RecipeType<?>> type(ResourceLocation machine) {
            return runtime.getRecipeManager().getRecipeType(CATEGORIES.getOrDefault(machine, machine));
        }

        @Override
        public boolean has(ResourceLocation machine) {
            return type(machine).isPresent();
        }

        @Override
        public void show(ResourceLocation machine) {
            type(machine).ifPresent(type -> runtime.getRecipesGui().showTypes(List.of(type)));
        }
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new AcceleratorRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
        assembler = new MachineRecipeCategory(registration.getJeiHelpers().getGuiHelper(), MachineTypes.ASSEMBLER, ModBlocks.ASSEMBLER_CONTROLLER.get());
        registration.addRecipeCategories(assembler);
        smelter = new MachineRecipeCategory(registration.getJeiHelpers().getGuiHelper(), MachineTypes.SMELTER, ModBlocks.SMELTER_CONTROLLER.get());
        registration.addRecipeCategories(smelter);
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
        registration.addRecipes(AcceleratorRecipeCategory.TYPE,
                Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()));
        for (MachineRecipeCategory category : new MachineRecipeCategory[] {assembler, smelter}) {
            if (category != null) {
                registration.addRecipes(category.type(), Minecraft.getInstance().level.getRecipeManager()
                        .getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().filter(category::accepts).toList());
            }
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.INJECTOR_CONTROLLER.get()), AcceleratorRecipeCategory.TYPE);
        if (assembler != null) {
            registration.addRecipeCatalyst(new ItemStack(ModBlocks.ASSEMBLER_CONTROLLER.get()), assembler.type());
        }
        if (smelter != null) {
            registration.addRecipeCatalyst(new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()), smelter.type());
        }
    }
}