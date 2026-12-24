package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.machine.MachineType;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.Arrays;
import java.util.List;

/**
 * The {@code arffornia:machine} recipes of one machine (spec 028: the Assembler): item inputs, the fluid, the results
 * and the time, with the machine's controller as catalyst.
 */
public class MachineRecipeCategory implements IRecipeCategory<RecipeHolder<MachineRecipe>> {
    private static final int WIDTH = 144;
    private static final int HEIGHT = 44;
    private static final int OUTPUT_X = 108;
    private static final int TEXT = 0xFF404040;

    private final RecipeType<RecipeHolder<MachineRecipe>> type;
    private final MachineType machine;
    private final ItemStack controller;
    private final IDrawable icon;
    private final IDrawable slot;
    private final IDrawable arrow;

    public MachineRecipeCategory(IGuiHelper helper, MachineType machine, Block controller) {
        this.type = RecipeType.createRecipeHolderType(machine.id());
        this.machine = machine;
        this.controller = new ItemStack(controller);
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(controller));
        this.slot = helper.getSlotDrawable();
        this.arrow = helper.getRecipeArrow();
    }

    public RecipeType<RecipeHolder<MachineRecipe>> type() {
        return type;
    }

    public ItemStack controller() {
        return controller;
    }

    public boolean accepts(RecipeHolder<MachineRecipe> holder) {
        return holder.value().machine().equals(machine.id());
    }

    @Override
    public RecipeType<RecipeHolder<MachineRecipe>> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return Component.translatable(machine.titleKey());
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
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<MachineRecipe> holder, IFocusGroup focuses) {
        MachineRecipe recipe = holder.value();
        List<SizedIngredient> ingredients = recipe.ingredients();
        for (int i = 0; i < ingredients.size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, 1 + (i % 2) * 18, 1 + (i / 2) * 18)
                    .addItemStacks(Arrays.asList(ingredients.get(i).getItems()));
        }
        List<SizedFluidIngredient> fluids = recipe.fluidIngredients();
        for (int i = 0; i < fluids.size(); i++) {
            SizedFluidIngredient fluid = fluids.get(i);
            builder.addSlot(RecipeIngredientRole.INPUT, 41 + i * 18, 1)
                    .addIngredients(NeoForgeTypes.FLUID_STACK, Arrays.asList(fluid.getFluids())).setFluidRenderer(fluid.amount(), false, 16, 16);
        }
        for (int i = 0; i < recipe.results().size(); i++) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X + 1 + i * 18, 1).addItemStack(recipe.results().get(i));
        }
        for (int i = 0; i < recipe.fluidResults().size(); i++) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X + 1 + i * 18, 19).addFluidStack(recipe.fluidResults().get(i).getFluid(),
                    recipe.fluidResults().get(i).getAmount());
        }
    }

    @Override
    public void draw(RecipeHolder<MachineRecipe> holder, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        MachineRecipe recipe = holder.value();
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            slot.draw(graphics, (i % 2) * 18, (i / 2) * 18);
        }
        for (int i = 0; i < recipe.fluidIngredients().size(); i++) {
            slot.draw(graphics, 40 + i * 18, 0);
        }
        for (int i = 0; i < recipe.results().size(); i++) {
            slot.draw(graphics, OUTPUT_X + i * 18, 0);
        }
        for (int i = 0; i < recipe.fluidResults().size(); i++) {
            slot.draw(graphics, OUTPUT_X + i * 18, 18);
        }
        arrow.draw(graphics, 80, 1);
        graphics.drawString(Minecraft.getInstance().font, Component.translatable("jei.arffornia.machine.time", recipe.time() / 20.0F),
                40, 26, TEXT, false);
    }

    /** Laid out once per card, as reading the machine's sheet at every frame would cost too much. */
    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<MachineRecipe> holder, IFocusGroup focuses) {
        if (MachineSheet.definition(machine.id().getPath()).map(definition -> MachineSheet.of(definition).takesEnergy()).orElse(true)) {
            builder.addText(Component.translatable("jei.arffornia.machine.energy", holder.value().energy()), WIDTH - 40, 10).setPosition(40, 36).setColor(TEXT);
        }
    }
}
