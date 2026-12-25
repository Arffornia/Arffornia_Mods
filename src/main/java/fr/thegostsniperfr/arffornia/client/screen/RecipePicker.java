package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The recipes of a machine as a grid of what they make, over the machine's half of its screen. In the panel's own pixels. */
final class RecipePicker {
    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final int X = 8;
    /** With more recipes than the grid shows, it moves left to leave its bar inside the panel. */
    private static final int SCROLLED_X = 5;
    private static final int Y = MachineMenu.SLOTS_Y;
    private static final int VEIL = 0xA0000000 | ArfTokens.SURFACE & 0xFFFFFF;

    private final ScrollList rows = new ScrollList();
    private List<MachineRecipe> recipes = List.of();
    private boolean isOpen;

    boolean isOpen() {
        return isOpen;
    }

    void open(List<RecipeHolder<MachineRecipe>> choices) {
        recipes = choices.stream().map(RecipeHolder::value).toList();
        rows.place(X, Y, COLUMNS * ArfKit.SLOT, ROWS, ArfKit.SLOT, (recipes.size() + COLUMNS - 1) / COLUMNS);
        if (rows.scrolls()) {
            rows.place(SCROLLED_X, Y, COLUMNS * ArfKit.SLOT + ScrollList.BAR_W + 1, ROWS, ArfKit.SLOT, (recipes.size() + COLUMNS - 1) / COLUMNS);
        }
        isOpen = true;
    }

    void close() {
        isOpen = false;
    }

    ScrollList rows() {
        return rows;
    }

    private int left() {
        return rows.scrolls() ? SCROLLED_X : X;
    }

    /** The place of the recipe under the mouse, or -1. */
    int at(double x, double y) {
        int column = (int) Math.floor((x - left()) / ArfKit.SLOT), row = (int) Math.floor((y - Y) / ArfKit.SLOT);
        int place = (rows.first() + row) * COLUMNS + column;
        return column < 0 || column >= COLUMNS || row < 0 || row >= ROWS || place >= recipes.size() ? -1 : place;
    }

    boolean isUnlocked(int place) {
        return MachineHints.isUnlocked(recipes.get(place));
    }

    void render(GuiGraphics g, double mouseX, double mouseY) {
        int hovered = at(mouseX, mouseY);
        for (int place = rows.first() * COLUMNS; place < Math.min(recipes.size(), rows.end() * COLUMNS); place++) {
            int x = left() + place % COLUMNS * ArfKit.SLOT, y = rows.rowY(place / COLUMNS);
            ItemStack made = recipes.get(place).mainResult();
            ArfKit.slot(g, x, y);
            if (place == hovered && isUnlocked(place)) {
                ArfKit.slotPlate(g, x, y, ArfTokens.PLUM_700);
            }
            g.renderItem(made, x, y);
            g.renderItemDecorations(Minecraft.getInstance().font, made, x, y);
            if (!isUnlocked(place)) {
                g.pose().pushPose();
                // over the item and its count (z 200)
                g.pose().translate(0, 0, 210);
                ArfKit.slotPlate(g, x, y, VEIL);
                g.pose().popPose();
            }
        }
        rows.renderBar(g);
    }

    List<Component> tooltip(int place) {
        MachineRecipe recipe = recipes.get(place);
        ItemStack made = recipe.mainResult();
        List<Component> lines = new ArrayList<>();
        lines.add(made.getCount() > 1 ? need(made.getCount(), made.getHoverName()) : made.getHoverName());
        recipe.ingredients().forEach(ingredient -> Arrays.stream(ingredient.getItems()).findFirst()
                .ifPresent(stack -> lines.add(need(ingredient.count(), stack.getHoverName()).withStyle(ChatFormatting.GRAY))));
        recipe.fluidIngredients().forEach(fluid -> Arrays.stream(fluid.getFluids()).findFirst().ifPresent(stack -> lines.add(
                Component.translatable("gui.arffornia.machine.recipe.fluid", fluid.amount(), stack.getHoverName()).withStyle(ChatFormatting.GRAY))));
        if (!isUnlocked(place)) {
            lines.add(Component.translatable("gui.arffornia.machine.recipe.not_unlocked").withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    private static MutableComponent need(int count, Component name) {
        return Component.translatable("gui.arffornia.machine.need", count, name);
    }
}
