package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** What a player has at hand for a tutorial step: the inventory, the cursor and an open crafting grid. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class HeldItems {
    /** A route asks several times a second, and a scan of the pack's recipes is long. */
    private static final Map<ResourceLocation, Optional<RecipeHolder<CraftingRecipe>>> RECIPES = new HashMap<>();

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

    static int count(ServerPlayer player, Predicate<ItemStack> wanted) {
        return of(player).stream().filter(wanted).mapToInt(ItemStack::getCount).sum();
    }

    static boolean coversRecipe(ServerPlayer player, ResourceLocation item) {
        Optional<RecipeHolder<CraftingRecipe>> recipe = RECIPES.computeIfAbsent(item, wanted -> recipeOf(player, wanted));
        List<ItemStack> held = of(player);
        return recipe.isPresent() && recipe.get().value().getIngredients().stream().filter(ingredient -> !ingredient.isEmpty())
                .allMatch(ingredient -> takeOne(held, ingredient));
    }

    private static Optional<RecipeHolder<CraftingRecipe>> recipeOf(ServerPlayer player, ResourceLocation item) {
        return player.serverLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> BuiltInRegistries.ITEM.getKey(RecipeResults.of(holder, player.registryAccess()).getItem()).equals(item)).findFirst();
    }

    /** A reload may have changed the recipes. */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            RECIPES.clear();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RECIPES.clear();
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

    /** The whole party counts: each member can put their share in the Elevator. */
    static boolean coversDelivery(ServerPlayer player, String milestoneKey) {
        Optional<SandboxMilestones.Milestone> milestone = SandboxMilestones.get(milestoneKey);
        if (milestone.isEmpty()) {
            return false;
        }
        List<ServerPlayer> party = Tutorials.sessionOf(player.getUUID()).map(session -> session.online(player.server)).orElse(List.of(player));
        Optional<SpaceElevatorBlockEntity> elevator = plotElevator(player);
        return milestone.get().deliver().stream().allMatch(need -> party.stream().mapToInt(member -> count(member, stack -> stack.is(need.getItem()))).sum()
                + elevator.map(placed -> placed.countItems(need.getItem())).orElse(0) >= need.getCount());
    }

    /** The Elevator a done step placed: those of a plot are not in {@code PlacedElevators}. */
    private static Optional<SpaceElevatorBlockEntity> plotElevator(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).filter(session -> session.plot() != null).flatMap(session -> session.def().steps().stream()
                .flatMap(step -> step.completeWhen().requiredPos(session.origin()).stream()).map(player.level()::getBlockEntity)
                .filter(SpaceElevatorBlockEntity.class::isInstance).map(SpaceElevatorBlockEntity.class::cast).findFirst());
    }
}
