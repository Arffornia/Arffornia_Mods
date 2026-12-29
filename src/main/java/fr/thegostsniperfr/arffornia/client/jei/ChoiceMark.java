package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoice;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;
import java.util.function.Supplier;

/** On the recipe page itself, whatever mod draws it: how many ways there are, and on hover what each one saves. */
record ChoiceMark(Supplier<ChoicePages> pages) implements IRecipeCategoryDecorator<RecipeHolder<?>> {
    private static final int BADGE_HEIGHT = 12;

    private static Component label(List<RecipeChoice> choices) {
        return Component.translatable("jei.arffornia.choice.ways", choices.size() + 1);
    }

    private static int left(IRecipeCategory<?> category, List<RecipeChoice> choices) {
        return category.getWidth() - ArfKit.badgeWidth(label(choices));
    }

    private static int top(IRecipeCategory<?> category) {
        return category.getHeight() - BADGE_HEIGHT;
    }

    @Override
    public void draw(RecipeHolder<?> recipe, IRecipeCategory<RecipeHolder<?>> category, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        List<RecipeChoice> choices = pages.get().withRecipe(recipe.id());
        if (!choices.isEmpty()) {
            ArfKit.badge(g, label(choices), left(category, choices), top(category), ArfTokens.ACCENT);
        }
    }

    @Override
    public void decorateTooltips(ITooltipBuilder tooltip, RecipeHolder<?> recipe, IRecipeCategory<RecipeHolder<?>> category, IRecipeSlotsView slots, double mouseX, double mouseY) {
        List<RecipeChoice> choices = pages.get().withRecipe(recipe.id());
        if (choices.isEmpty() || mouseX < left(category, choices) || mouseX >= category.getWidth() || mouseY < top(category) || mouseY >= category.getHeight()) {
            return;
        }
        for (RecipeChoice choice : choices) {
            tooltip.add(Component.translatable("jei.arffornia.choice.way", ChoicePages.name(choice.other()), choice.saving().made()).withStyle(ChatFormatting.GOLD));
            tooltip.addAll(ChoicePages.verdict(choice.saving()));
        }
        tooltip.add(Component.translatable("jei.arffornia.choice.open", Component.translatable("jei.arffornia.choice")).withStyle(ChatFormatting.GRAY));
    }
}
