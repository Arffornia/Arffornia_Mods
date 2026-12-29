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
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterScreen;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.Rect2i;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

@JeiPlugin
public class ArfforniaJeiPlugin implements IModPlugin {
    public static IJeiRuntime RUNTIME;
    private List<MachineRecipeCategory> machines = List.of();
    @Nullable
    private MachineRecipeCategory smelter;
    private ChoicePages choices = ChoicePages.NONE;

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
        IGuiHelper helper = registration.getJeiHelpers().getGuiHelper();
        smelter = new MachineRecipeCategory(helper, MachineTypes.SMELTER, ModBlocks.SMELTER_CONTROLLER.get());
        machines = List.of(smelter, new MachineRecipeCategory(helper, MachineTypes.ASSEMBLER, ModBlocks.ASSEMBLER_CONTROLLER.get()),
                new MachineRecipeCategory(helper, MachineTypes.ALLOY_FURNACE, ModBlocks.ALLOY_CRUCIBLE.get()),
                new MachineRecipeCategory(helper, MachineTypes.TUNNEL_KILN, ModBlocks.TUNNEL_KILN_ENTRY.get()));
        machines.forEach(registration::addRecipeCategories);
        // here and not with the recipes: JEI asks for the decorators in between
        choices = Minecraft.getInstance().level == null ? ChoicePages.NONE : ChoicePages.of(Minecraft.getInstance().level);
        registration.addRecipeCategories(new ChoiceCategory(helper, () -> choices));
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
        registration.addRecipes(ChoiceCategory.TYPE, choices.all());
        for (MachineRecipeCategory machine : machines) {
            registration.addRecipes(machine.type(), Minecraft.getInstance().level.getRecipeManager()
                    .getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().filter(machine::accepts).toList());
        }
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        ChoiceMark mark = new ChoiceMark(() -> choices);
        choices.all().stream().flatMap(choice -> Stream.of(choice.usual(), choice.other())).map(ChoicePages::pageOf).distinct()
                .forEach(page -> registration.addRecipeCategoryDecorator(page, mark));
    }

    /** The Smelter screen's bath read-out shows the Smelter's recipes on a click, as a furnace's arrow does. */
    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(SmelterScreen.class, new IGuiContainerHandler<>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(SmelterScreen screen, double guiMouseX, double guiMouseY) {
                if (smelter == null) {
                    return List.of();
                }
                Rect2i area = screen.recipeArea();
                return List.of(IGuiClickableArea.createBasic(area.getX(), area.getY(), area.getWidth(), area.getHeight(), smelter.type()));
            }
        });
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.INJECTOR_CONTROLLER.get()), AcceleratorRecipeCategory.TYPE);
        machines.forEach(machine -> registration.addRecipeCatalyst(machine.controller(), machine.type()));
    }
}