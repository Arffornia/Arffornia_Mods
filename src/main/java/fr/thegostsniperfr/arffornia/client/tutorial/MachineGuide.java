package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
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
        FLUID,
        WORKING,
        OUTPUT;

        Component hint() {
            return Component.translatable("gui.arffornia.tutorial.machine." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private MachineGuide() {
    }

    /** What the machine lacks says what to do next: the fire first, then the recipe. {@code lacksFluid}: only its fluid is missing. */
    static Stage stage(boolean hasResult, boolean running, boolean lacksFire, boolean lacksFluid) {
        if (hasResult) {
            return Stage.OUTPUT;
        }
        return running ? Stage.WORKING : lacksFire ? Stage.FUEL : lacksFluid ? Stage.FLUID : Stage.INPUT;
    }

    static TutorialWidgetHost.Guidance guide(AbstractContainerScreen<?> screen, MachineMenu menu) {
        int inputs = menu.layout().inputs();
        int outputs = menu.layout().outputs();
        List<Slot> results = menu.slots.subList(inputs, inputs + outputs);
        List<Slot> fuelSlot = menu.hasFuel() ? menu.slots.subList(inputs + outputs, inputs + outputs + 1) : List.of();
        Predicate<ItemStack> ingredient = ingredientOf(menu);
        boolean running = MachineStatus.byOrdinal(menu.data().get(MachineData.STATUS)) == MachineStatus.RUNNING;
        boolean lacksFire = menu.hasFuel() && menu.data().get(MachineData.BURN) == 0 && fuelSlot.stream().noneMatch(Slot::hasItem);
        Stage stage = stage(results.stream().anyMatch(Slot::hasItem), running, lacksFire, lacksFluid(menu));
        List<Slot> outlined = new ArrayList<>(switch (stage) {
            case FUEL -> fuelSlot;
            case INPUT -> menu.slots.subList(0, inputs);
            case FLUID -> List.of();
            case WORKING, OUTPUT -> results;
        });
        if (stage == Stage.FUEL) {
            outlined.addAll(offered(menu, stack -> MachineBlockEntity.isFuel(stack) && !ingredient.test(stack)));
        } else if (stage == Stage.INPUT) {
            outlined.addAll(carried(menu, ingredient));
        }
        List<int[]> boxes = outlined.stream()
                .map(slot -> new int[] {screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, 18, 18}).toList();
        return new TutorialWidgetHost.Guidance(boxes, stage.hint());
    }

    /** The fuel the player holds, or has put among the ingredients by mistake. */
    private static List<Slot> offered(MachineMenu menu, Predicate<ItemStack> fuel) {
        List<Slot> found = new ArrayList<>(carried(menu, fuel));
        menu.slots.subList(0, menu.layout().inputs()).stream().filter(slot -> slot.hasItem() && fuel.test(slot.getItem())).forEach(found::add);
        return found;
    }

    private static List<Slot> carried(MachineMenu menu, Predicate<ItemStack> wanted) {
        return menu.slots.stream().filter(slot -> slot.container instanceof Inventory && slot.hasItem() && wanted.test(slot.getItem())).toList();
    }

    /** The slots hold the ingredients of a recipe whose fluid the tank does not have. */
    private static boolean lacksFluid(MachineMenu menu) {
        List<Slot> inputs = menu.slots.subList(0, menu.layout().inputs());
        return recipesOf(menu).stream().anyMatch(recipe -> recipe.fluidIngredients().stream().anyMatch(fluid -> fluid.amount() > menu.data().get(MachineData.FLUID_AMOUNT))
                && recipe.ingredients().stream().allMatch(needed -> inputs.stream().anyMatch(slot -> needed.test(slot.getItem()))));
    }

    private static List<MachineRecipe> recipesOf(MachineMenu menu) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getBlockEntity(menu.pos()) instanceof MachineBlockEntity machine)) {
            return List.of();
        }
        return level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream().map(RecipeHolder::value)
                .filter(recipe -> recipe.machine().equals(machine.type().id())).toList();
    }

    private static Predicate<ItemStack> ingredientOf(MachineMenu menu) {
        List<MachineRecipe> recipes = recipesOf(menu);
        return stack -> recipes.stream().anyMatch(recipe -> recipe.ingredients().stream().anyMatch(needed -> needed.ingredient().test(stack)));
    }
}
