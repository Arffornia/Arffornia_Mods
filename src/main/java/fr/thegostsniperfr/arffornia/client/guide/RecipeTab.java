package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.jei.JeiLookup;
import fr.thegostsniperfr.arffornia.client.multiblock.PartNames;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** What the machine makes: one square per product, then what goes in and what it costs with the drive the player chose. */
final class RecipeTab {
    private static final int TILE = 24;
    private static final int TILE_GAP = 3;
    private static final int SLOT = 18;
    /** The name, the line of the recipe and its cost, under the squares. */
    private static final int DETAIL = 86;
    private static final int TICKS_PER_SECOND = 20;

    private RecipeTab() {
    }

    /** The quickest recipe of each product, in the order of their names in the data. */
    static List<MachineRecipe> recipes(MachineSheet sheet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return List.of();
        }
        Map<Item, MachineRecipe> byProduct = new LinkedHashMap<>();
        minecraft.level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(sheet.plan().definition().id()) && !holder.value().results().isEmpty())
                .sorted(Comparator.comparing(RecipeHolder::id))
                .forEach(holder -> byProduct.merge(holder.value().mainResult().getItem(), holder.value(), (known, other) -> other.time() < known.time() ? other : known));
        return List.copyOf(byProduct.values());
    }

    static Component number(int value) {
        String code = Minecraft.getInstance().options.languageCode;
        // the thin space French numbers use is missing from the font
        return Component.translatable("gui.arffornia.plan.count", NumberFormat.getIntegerInstance(Locale.forLanguageTag(code.replace('_', '-'))).format(value).replace('\u202F', '\u00A0'));
    }

    static int craftsPerCoal(MachineRecipe recipe) {
        return coalTicks() / recipe.time();
    }

    private static int coalTicks() {
        return new ItemStack(Items.COAL).getBurnTime(RecipeType.SMELTING);
    }

    /** A tag nothing fills and some custom ingredients have no item to show. */
    static ItemStack first(ItemStack[] items) {
        return items.length == 0 ? ItemStack.EMPTY : items[0];
    }

    private static Component cost(MachineSheet sheet, MachineRecipe recipe) {
        Component time = number(Math.ceilDiv(recipe.time(), TICKS_PER_SECOND));
        Optional<Block> drive = sheet.drive();
        if (drive.isEmpty() || !(drive.get() instanceof PortBlock port)) {
            return Component.translatable("gui.arffornia.guide.cost.rotation", time, KineticDrive.MIN_RPM);
        }
        if (port.kind() != PortKind.FIREBOX) {
            return Component.translatable("gui.arffornia.guide.cost.energy", time, number(recipe.energy()));
        }
        return recipe.time() <= coalTicks() ? Component.translatable("gui.arffornia.guide.cost.fire", time, craftsPerCoal(recipe))
                : Component.translatable("gui.arffornia.guide.cost.fire_long", time, Math.ceilDiv(recipe.time(), coalTicks()));
    }

    static void add(MachineSheetScreen screen, int chosen) {
        List<MachineRecipe> recipes = recipes(screen.sheet());
        int x = screen.sideX();
        int columns = (screen.sideWidth() + TILE_GAP) / (TILE + TILE_GAP);
        int rows = Math.max(1, (screen.bodyBottom() - screen.bodyY() - DETAIL) / (TILE + TILE_GAP));
        int shown = Math.min(recipes.size(), columns * rows);
        for (int i = 0; i < shown; i++) {
            int index = i;
            screen.add(MachineSheetScreen.slot(x + i % columns * (TILE + TILE_GAP), screen.bodyY() + i / columns * (TILE + TILE_GAP), TILE, recipes.get(i).mainResult(), 1,
                    i == chosen, () -> screen.showRecipe(index)));
        }
        if (shown == 0) {
            return;
        }
        MachineRecipe recipe = recipes.get(Math.min(chosen, shown - 1));
        int y = screen.bodyY() + Math.ceilDiv(shown, columns) * (TILE + TILE_GAP) + 5;
        screen.draw((g, mouseX, mouseY, partialTick) -> {
            ArfKit.text(g, ArfKit.fit(recipe.mainResult().getHoverName(), ArfKit.Font.DISPLAY, 11, screen.sideWidth()), ArfKit.Font.DISPLAY, 11, x, y, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
            ArfKit.text(g, cost(screen.sheet(), recipe), ArfKit.Font.TEXT, ArfKit.CAPTION, x, y + 45, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
        });
        int left = x;
        int line = y + 16;
        for (SizedIngredient ingredient : recipe.ingredients()) {
            ItemStack stack = first(ingredient.getItems());
            left = put(screen, left, line, SLOT, stack, ingredient.count());
        }
        for (var ingredient : recipe.fluidIngredients()) {
            if (ingredient.getFluids().length > 0) {
                left = putFluid(screen, left, line, ingredient.getFluids()[0].copyWithAmount(ingredient.amount()));
            }
        }
        int arrow = left + 2;
        screen.draw((g, mouseX, mouseY, partialTick) -> ArfPlate.arrow(g, arrow, line + TILE / 2F));
        left += 8;
        for (ItemStack result : recipe.results()) {
            left = put(screen, left, line, TILE, result, result.getCount());
        }
        for (FluidStack result : recipe.fluidResults()) {
            left = putFluid(screen, left, line, result);
        }
        List<Component> notes = new ArrayList<>();
        // the machine never starts such a recipe without the port, even to throw the fluid away
        if (!recipe.fluidResults().isEmpty() && screen.sheet().extras().contains(ModBlocks.FLUID_OUTPUT_PORT.get())) {
            notes.add(Component.translatable("gui.arffornia.guide.needs_too", PartNames.of(ModBlocks.FLUID_OUTPUT_PORT.get())));
        }
        if (shown < recipes.size()) {
            notes.add(Component.translatable("gui.arffornia.guide.more_in_jei"));
        }
        screen.draw((g, mouseX, mouseY, partialTick) -> {
            for (int i = 0; i < notes.size(); i++) {
                ArfKit.text(g, notes.get(i), ArfKit.Font.TEXT, ArfKit.CAPTION, x, y + 57 + 12 * i, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
            }
        });
    }

    private static int put(MachineSheetScreen screen, int x, int y, int size, ItemStack stack, int count) {
        screen.add(MachineSheetScreen.slot(x, y + (TILE - size) / 2, size, stack, count, false, () -> JeiLookup.recipe(stack)));
        return x + size + 3;
    }

    /** A fluid shown as its bucket, with the real amount in its tip. */
    private static int putFluid(MachineSheetScreen screen, int x, int y, FluidStack fluid) {
        ItemStack bucket = new ItemStack(fluid.getFluid().getBucket());
        screen.add(MachineSheetScreen.slot(x, y + (TILE - SLOT) / 2, SLOT, bucket, 1, false, () -> JeiLookup.recipe(bucket))
                .tip(Component.translatable("gui.arffornia.guide.fluid", fluid.getHoverName(), number(fluid.getAmount())), SheetButton.TipSide.ABOVE));
        return x + SLOT + 3;
    }
}
