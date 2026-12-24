package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.jei.JeiLookup;
import fr.thegostsniperfr.arffornia.client.multiblock.PartNames;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanIcons;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Optional;

/** One block of the plan: how many to place, how to craft it, and what may stand in its place. */
final class BlockCard {
    private static final int GRID = 3;
    /** Cells side by side share one border line, as the slots of a crafting table do. */
    private static final int PITCH = 17;
    private static final int CELL = PITCH + 1;
    private static final int RESULT = 24;

    private BlockCard() {
    }

    /** What the cell of the grid holds; a recipe one column wide stands in the middle, as a player would lay it. */
    private static Ingredient cell(CraftingRecipe recipe, int column, int row) {
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : GRID;
        int x = column - (width == 1 ? 1 : 0);
        int index = row * width + x;
        List<Ingredient> ingredients = recipe.getIngredients();
        return x < 0 || x >= width || index >= ingredients.size() ? Ingredient.EMPTY : ingredients.get(index);
    }

    static void add(MachineSheetScreen screen, Block block) {
        int x = screen.sideX();
        int y = screen.bodyY();
        Component back = Component.translatable("gui.arffornia.guide.back");
        screen.add(MachineSheetScreen.link(x, y, back, () -> screen.select(null)));
        y += 17;
        int head = y;
        int needed = screen.sheet().needs(0).getOrDefault(block, 0);
        boolean isExtra = screen.sheet().extras().contains(block);
        Stock.Need need = Stock.Need.of(block.asItem(), needed);
        int carried = need.carried();
        Component have = need.needsChests() ? Component.translatable("gui.arffornia.guide.stock", carried, need.inChests())
                : carried == 0 ? Component.translatable("gui.arffornia.plan.have_none") : Component.translatable("gui.arffornia.plan.have", carried);
        screen.draw((g, mouseX, mouseY, partialTick) -> {
            float icon = PlanIcons.itemSize(28);
            TutorialPaint.item(g, new ItemStack(block), x + icon / 2, head + 17, icon);
            float left = x + icon + 5;
            ArfKit.text(g, ArfKit.fit(PartNames.of(block), ArfKit.Font.DISPLAY, 11, screen.sideWidth() - icon - 5), ArfKit.Font.DISPLAY, 11, left, head, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
            ArfKit.text(g, isExtra ? ConnectTab.optional(screen.sheet(), block)
                    : Component.translatable("gui.arffornia.guide.to_place", needed), ArfKit.Font.TEXT, ArfKit.CAPTION, left, head + 13, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
            ArfKit.text(g, have, ArfKit.Font.TEXT, ArfKit.CAPTION, left, head + 24, need.lacking() == 0 ? MachineSheetScreen.ENOUGH : MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
        });
        y += 40;
        Optional<CraftingRecipe> recipe = Stock.recipe(block);
        if (recipe.isPresent()) {
            addGrid(screen, recipe.get(), block, x, y);
            y += GRID * PITCH + 5;
        } else {
            screen.add(MachineSheetScreen.link(x, y, Component.translatable("gui.arffornia.guide.in_jei"), () -> JeiLookup.recipe(new ItemStack(block))));
            y += 19;
        }
        if (isExtra) {
            int top = y;
            screen.draw((g, mouseX, mouseY, partialTick) -> TutorialPaint.lines(g, ArfKit.wrap(ConnectTab.about(screen.sheet(), block), ArfKit.Font.TEXT, ArfKit.CAPTION, screen.sideWidth(), 4),
                    ArfKit.CAPTION, 11, x, top, ArfPlate.TEXT, TutorialPaint.Align.LEFT));
        }
        addOptions(screen, block, x, y);
    }

    private static void addGrid(MachineSheetScreen screen, CraftingRecipe recipe, Block block, int x, int y) {
        for (int row = 0; row < GRID; row++) {
            for (int column = 0; column < GRID; column++) {
                Ingredient ingredient = cell(recipe, column, row);
                int left = x + column * PITCH, top = y + row * PITCH;
                if (ingredient.isEmpty()) {
                    screen.draw((g, mouseX, mouseY, partialTick) -> ArfPlate.gridCell(g, left, top, CELL, false));
                } else {
                    ItemStack shown = RecipeTab.first(ingredient.getItems());
                    screen.add(MachineSheetScreen.gridCell(left, top, CELL, shown, () -> JeiLookup.recipe(shown)));
                }
            }
        }
        int right = x + GRID * PITCH + 4;
        int middle = y + (GRID * PITCH - 1) / 2;
        screen.draw((g, mouseX, mouseY, partialTick) -> ArfPlate.arrow(g, right + 3, middle));
        ItemStack result = new ItemStack(block);
        int made = recipe.getResultItem(Minecraft.getInstance().level.registryAccess()).getCount();
        screen.add(MachineSheetScreen.slot(right + 10, middle - RESULT / 2, RESULT, result, made, false, () -> JeiLookup.recipe(result)));
    }

    private static void addOptions(MachineSheetScreen screen, Block block, int x, int y) {
        List<Block> options = screen.sheet().options(block);
        if (options.isEmpty()) {
            return;
        }
        if (!screen.isTall()) {
            Component or = Component.translatable("gui.arffornia.guide.or");
            float width = ArfKit.width(or, ArfKit.Font.TEXT, ArfKit.CAPTION);
            screen.draw((g, mouseX, mouseY, partialTick) -> ArfKit.centredText(g, or, ArfKit.Font.TEXT, ArfKit.CAPTION, x, y, 20, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT));
            int left = x + (int) Math.ceil(width) + 5;
            for (Block option : options) {
                if (option != block) {
                    screen.add(MachineSheetScreen.slot(left, y, 20, new ItemStack(option), 1, false, () -> screen.choose(option)));
                    left += 23;
                }
            }
            return;
        }
        screen.draw((g, mouseX, mouseY, partialTick) ->
                ArfKit.text(g, Component.translatable("gui.arffornia.guide.instead"), ArfKit.Font.TEXT, ArfKit.CAPTION, x, y, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT));
        int top = y + 13;
        for (Block option : options) {
            screen.add(new SheetButton(x, top, screen.sideWidth(), 17, PartNames.of(option), (g, button, isLit) -> {
                MachineSheetScreen.row(g, button, new ItemStack(option), isLit || option == block, button.getX() + button.getWidth() - 3);
                if (option == block) {
                    ArfPlate.frame(g, button.getX(), button.getY(), button.getWidth(), button.getHeight(), ArfPlate.LACKING);
                }
            }, () -> screen.choose(option)));
            top += 18;
        }
    }
}
