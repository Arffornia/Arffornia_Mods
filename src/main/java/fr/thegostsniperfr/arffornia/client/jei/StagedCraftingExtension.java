package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.client.recipe.Padlock;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

import java.util.Arrays;
import java.util.List;

/** Staged recipes in JEI's crafting category: the wrapped recipe's grid, the requirement on the output and a padlock under it. */
final class StagedCraftingExtension implements ICraftingCategoryExtension<StagedCraftingRecipe> {
    private static final int PADLOCK_X = 98;
    private static final int PADLOCK_Y = 40;

    @Override
    public void setRecipe(RecipeHolder<StagedCraftingRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        StagedCraftingRecipe recipe = holder.value();
        List<List<ItemStack>> inputs = recipe.inner().getIngredients().stream().map(Ingredient::getItems).map(Arrays::asList).toList();
        grid.createAndSetInputs(builder, inputs, getWidth(holder), getHeight(holder));
        ItemStack result = recipe.inner().getResultItem(Minecraft.getInstance().level.registryAccess());
        grid.createAndSetOutputs(builder, List.of(result))
                .addRichTooltipCallback((view, tooltip) -> tooltip.addAll(requirementLines(recipe)));
    }

    @Override
    public int getWidth(RecipeHolder<StagedCraftingRecipe> holder) {
        return holder.value().inner() instanceof ShapedRecipe shaped ? shaped.getWidth() : 0;
    }

    @Override
    public int getHeight(RecipeHolder<StagedCraftingRecipe> holder) {
        return holder.value().inner() instanceof ShapedRecipe shaped ? shaped.getHeight() : 0;
    }

    @Override
    public void drawInfo(RecipeHolder<StagedCraftingRecipe> holder, int recipeWidth, int recipeHeight, GuiGraphics g, double mouseX, double mouseY) {
        Padlock.draw(g, PADLOCK_X, PADLOCK_Y, !holder.value().isUnlockedFor(SyncedProgressionState.get()));
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<StagedCraftingRecipe> holder, double mouseX, double mouseY) {
        if (mouseX >= PADLOCK_X - 1 && mouseX < PADLOCK_X + 8 && mouseY >= PADLOCK_Y - 1 && mouseY < PADLOCK_Y + 9) {
            tooltip.addAll(requirementLines(holder.value()));
        }
    }

    private static List<Component> requirementLines(StagedCraftingRecipe recipe) {
        String language = Minecraft.getInstance().options.languageCode;
        boolean unlocked = recipe.isUnlockedFor(SyncedProgressionState.get());
        return List.of(recipe.requirement(language).copy().withStyle(ChatFormatting.GOLD),
                Component.translatable(unlocked ? "gui.arffornia.staged.unlocked" : "gui.arffornia.staged.locked")
                        .withStyle(unlocked ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
