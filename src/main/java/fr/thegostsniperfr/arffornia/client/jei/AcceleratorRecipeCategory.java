package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.Arrays;
import java.util.List;

/**
 * Particle Accelerator recipes in JEI (spec 022): beam material and medium, what one collision gives, and what the ring
 * needs: beam energy, focus pylons and the detector. The detector's core is shown as a catalyst slot.
 */
public class AcceleratorRecipeCategory implements IRecipeCategory<RecipeHolder<AcceleratorRecipe>> {
    public static final RecipeType<RecipeHolder<AcceleratorRecipe>> TYPE =
            RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "accelerator"));

    private static final int WIDTH = 170;
    private static final int HEIGHT = 74;
    private static final int TEXT = 0xFF404040;

    private final IDrawable icon;
    private final IDrawable slot;
    private final IDrawable arrow;

    public AcceleratorRecipeCategory(IGuiHelper helper) {
        icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(ModBlocks.INJECTOR_CONTROLLER.get()));
        slot = helper.getSlotDrawable();
        arrow = helper.getRecipeArrow();
    }

    @Override
    public RecipeType<RecipeHolder<AcceleratorRecipe>> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.arffornia.accelerator");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<AcceleratorRecipe> holder, IFocusGroup focuses) {
        AcceleratorRecipe recipe = holder.value();
        int x = 1;
        for (SizedIngredient ingredient : recipe.ingredients()) {
            builder.addSlot(RecipeIngredientRole.INPUT, x, 1).addItemStacks(Arrays.asList(ingredient.getItems()));
            x += 18;
        }
        recipe.fluid().ifPresent(fluid -> builder.addSlot(RecipeIngredientRole.INPUT, recipe.ingredients().size() * 18 + 1, 1)
                .addIngredients(NeoForgeTypes.FLUID_STACK, Arrays.asList(fluid.getFluids())).setFluidRenderer(fluid.amount(), false, 16, 16));
        for (int i = 0; i < recipe.results().size(); i++) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, 117 + i * 18, 1).addItemStack(recipe.results().get(i));
        }
        detectorCore(recipe).ifPresent(core -> builder.addSlot(RecipeIngredientRole.CATALYST, 151, 37).addItemStack(core));
    }

    private static java.util.Optional<ItemStack> detectorCore(AcceleratorRecipe recipe) {
        ResourceLocation coreId = recipe.detector().withSuffix("_core");
        return BuiltInRegistries.BLOCK.getOptional(coreId).map(Block::asItem).map(ItemStack::new);
    }

    @Override
    public void draw(RecipeHolder<AcceleratorRecipe> holder, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        AcceleratorRecipe recipe = holder.value();
        int inputs = recipe.ingredients().size() + (recipe.fluid().isPresent() ? 1 : 0);
        for (int i = 0; i < inputs; i++) {
            slot.draw(graphics, i * 18, 0);
        }
        for (int i = 0; i < recipe.results().size(); i++) {
            slot.draw(graphics, 116 + i * 18, 0);
        }
        slot.draw(graphics, 150, 36);
        arrow.draw(graphics, 84, 1);
        Font font = Minecraft.getInstance().font;
        Component detector = BuiltInRegistries.BLOCK.getOptional(recipe.detector()).map(Block::getName)
                .orElse(Component.translatable("jei.arffornia.accelerator.detector_unknown"));
        List<Component> lines = List.of(
                Component.translatable("jei.arffornia.accelerator.per_collision"),
                Component.translatable("jei.arffornia.accelerator.energy", recipe.energy()),
                Component.translatable("jei.arffornia.accelerator.focus", recipe.focus()),
                Component.translatable("jei.arffornia.accelerator.detector", detector));
        int y = 22;
        for (Component line : lines) {
            graphics.drawString(font, line, 0, y, TEXT, false);
            y += font.lineHeight + 1;
        }
    }
}
