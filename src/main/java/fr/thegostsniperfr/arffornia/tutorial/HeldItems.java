package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** What a player has at hand for a tutorial step: the inventory, the cursor and an open crafting grid. */
final class HeldItems {
    private HeldItems() {
    }

    private static List<ItemStack> of(ServerPlayer player) {
        List<ItemStack> held = new ArrayList<>();
        player.getInventory().items.forEach(stack -> held.add(stack.copy()));
        held.add(player.getOffhandItem().copy());
        held.add(player.containerMenu.getCarried().copy());
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container instanceof CraftingContainer) {
                held.add(slot.getItem().copy());
            }
        }
        held.removeIf(ItemStack::isEmpty);
        return held;
    }

    static boolean coversRecipe(ServerPlayer player, ResourceLocation item) {
        for (RecipeHolder<?> holder : player.serverLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (BuiltInRegistries.ITEM.getKey(holder.value().getResultItem(player.registryAccess()).getItem()).equals(item)) {
                List<ItemStack> held = of(player);
                return holder.value().getIngredients().stream().filter(ingredient -> !ingredient.isEmpty()).allMatch(ingredient -> takeOne(held, ingredient));
            }
        }
        return false;
    }

    private static boolean takeOne(List<ItemStack> held, Ingredient ingredient) {
        for (ItemStack stack : held) {
            if (!stack.isEmpty() && ingredient.test(stack)) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    static boolean coversDelivery(ServerPlayer player, String milestoneKey) {
        Optional<SandboxMilestones.Milestone> milestone = SandboxMilestones.get(milestoneKey);
        if (milestone.isEmpty()) {
            return false;
        }
        List<ItemStack> held = of(player);
        Optional<SpaceElevatorBlockEntity> elevator = plotElevator(player);
        return milestone.get().deliver().stream().allMatch(need -> held.stream().filter(stack -> stack.is(need.getItem())).mapToInt(ItemStack::getCount).sum()
                + elevator.map(placed -> placed.countItems(need.getItem())).orElse(0) >= need.getCount());
    }

    /** The Elevator a done step placed: those of a plot are not in {@code PlacedElevators}. */
    private static Optional<SpaceElevatorBlockEntity> plotElevator(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).filter(session -> session.plot() != null).flatMap(session -> session.def().steps().stream()
                .flatMap(step -> step.completeWhen().requiredPos(session.origin()).stream()).map(player.level()::getBlockEntity)
                .filter(SpaceElevatorBlockEntity.class::isInstance).map(SpaceElevatorBlockEntity.class::cast).findFirst());
    }
}
