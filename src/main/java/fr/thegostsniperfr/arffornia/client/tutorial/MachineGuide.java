package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The short tour of a machine's screen, the step target {@code widget: machine}: the slot to fill now and what goes in
 * it, read from the menu's slots, so it follows every machine screen whatever it draws.
 */
final class MachineGuide {
    static final String WIDGET = "machine";

    enum Stage {
        FUEL,
        INPUT,
        WORKING,
        OUTPUT;

        Component hint() {
            return Component.translatable("gui.arffornia.tutorial.machine." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private MachineGuide() {
    }

    /** What is left in the player's inventory says what they have not done yet: the fire first, then the recipe. */
    static Stage stage(boolean carriesFuel, boolean carriesIngredients, boolean hasResult) {
        if (hasResult) {
            return Stage.OUTPUT;
        }
        return carriesFuel ? Stage.FUEL : carriesIngredients ? Stage.INPUT : Stage.WORKING;
    }

    static TutorialWidgetHost.Guidance guide(AbstractContainerScreen<?> screen, MachineMenu menu) {
        int inputs = menu.layout().inputs();
        int outputs = menu.layout().outputs();
        List<Slot> results = menu.slots.subList(inputs, inputs + outputs);
        List<Slot> fuelSlot = menu.hasFuel() ? menu.slots.subList(inputs + outputs, inputs + outputs + 1) : List.of();
        Predicate<ItemStack> ingredient = ingredientOf(menu);
        List<Slot> fuel = menu.hasFuel() ? carried(menu, stack -> MachineBlockEntity.isFuel(stack) && !ingredient.test(stack)) : List.of();
        List<Slot> ingredients = carried(menu, ingredient);
        Stage stage = stage(!fuel.isEmpty(), !ingredients.isEmpty(), results.stream().anyMatch(Slot::hasItem));
        List<Slot> outlined = new ArrayList<>(switch (stage) {
            case FUEL -> fuelSlot;
            case INPUT -> menu.slots.subList(0, inputs);
            case WORKING, OUTPUT -> results;
        });
        if (stage == Stage.FUEL) {
            outlined.addAll(fuel);
        } else if (stage == Stage.INPUT) {
            outlined.addAll(ingredients);
        }
        List<int[]> boxes = outlined.stream()
                .map(slot -> new int[] {screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, 18, 18}).toList();
        return new TutorialWidgetHost.Guidance(boxes, stage.hint());
    }

    private static List<Slot> carried(MachineMenu menu, Predicate<ItemStack> wanted) {
        return menu.slots.stream().filter(slot -> slot.container instanceof Inventory && slot.hasItem() && wanted.test(slot.getItem())).toList();
    }

    private static Predicate<ItemStack> ingredientOf(MachineMenu menu) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getBlockEntity(menu.pos()) instanceof MachineBlockEntity machine)) {
            return stack -> false;
        }
        return stack -> level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().map(RecipeHolder::value)
                .filter(recipe -> recipe.machine().equals(machine.type().id()))
                .anyMatch(recipe -> recipe.ingredients().stream().anyMatch(needed -> needed.ingredient().test(stack)));
    }
}
