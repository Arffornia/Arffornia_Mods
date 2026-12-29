package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoice;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;
import java.util.function.Supplier;

/** On the recipe page itself, whatever mod draws it: how many ways there are, and on hover what each one saves. */
record ChoiceMark(Supplier<ChoicePages> pages) implements IRecipeCategoryDecorator<RecipeHolder<?>> {
    private static final int BADGE_HEIGHT = 12;
    /** Clear of the crafting page's shapeless sign and of Mekanism's energy bar. */
    private static final int TOP_RIGHT = 14;

    /** Our machines' cards and the crafting page have room at the bottom, except beside a locked craft's padlock. */
    private static boolean isAtBottom(RecipeHolder<?> recipe, IRecipeCategory<?> category) {
        return category instanceof MachineRecipeCategory || recipe.value() instanceof CraftingRecipe && !(recipe.value() instanceof StagedCraftingRecipe);
    }

    private static ScreenRectangle area(RecipeHolder<?> recipe, IRecipeCategory<?> category, List<RecipeChoice> choices) {
        int width = ArfKit.badgeWidth(label(choices));
        return isAtBottom(recipe, category) ? new ScreenRectangle(category.getWidth() - width, category.getHeight() - BADGE_HEIGHT, width, BADGE_HEIGHT)
                : new ScreenRectangle(category.getWidth() - TOP_RIGHT - width, 0, width, BADGE_HEIGHT);
    }

    private static Component label(List<RecipeChoice> choices) {
        return Component.translatable("jei.arffornia.choice.ways", choices.size() + 1);
    }

    @Override
    public void draw(RecipeHolder<?> recipe, IRecipeCategory<RecipeHolder<?>> category, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        List<RecipeChoice> choices = pages.get().withRecipe(recipe.id());
        if (!choices.isEmpty()) {
            ScreenRectangle area = area(recipe, category, choices);
            ArfKit.badge(g, label(choices), area.left(), area.top(), ArfTokens.ACCENT);
        }
    }

    @Override
    public void decorateTooltips(ITooltipBuilder tooltip, RecipeHolder<?> recipe, IRecipeCategory<RecipeHolder<?>> category, IRecipeSlotsView slots, double mouseX, double mouseY) {
        List<RecipeChoice> choices = pages.get().withRecipe(recipe.id());
        if (choices.isEmpty() || !area(recipe, category, choices).containsPoint((int) Math.floor(mouseX), (int) Math.floor(mouseY))) {
            return;
        }
        for (RecipeChoice choice : choices) {
            tooltip.add(Component.translatable("jei.arffornia.choice.to_make", choice.saving().made(), ChoicePages.name(choice.other())).withStyle(ChatFormatting.GOLD));
            tooltip.addAll(ChoicePages.verdict(choice.saving()));
            ChoicePages.need(choice).ifPresent(tooltip::add);
            pages.get().lock(choice.other()).filter(lock -> !lock.isOpen()).ifPresent(lock -> tooltip.add(lock.requirement().copy().withStyle(ChatFormatting.RED)));
        }
        tooltip.add(Component.translatable("jei.arffornia.choice.open", Component.translatable("jei.arffornia.choice")).withStyle(ChatFormatting.GRAY));
    }
}
