package fr.thegostsniperfr.arffornia.gametest;

import com.refinedmods.refinedstorage.common.grid.CraftingGridBlockEntity;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_GRID;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_KEY;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.installTestRecipes;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.join;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.leave;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.progression;

/**
 * Refined Storage's crafting grid matches once for the block, with no player, and shows that result to every viewer:
 * the lock holds at the result slot. A GameTest pack mod kept out of the holder class.
 */
final class RefinedStorageGridScenarios {
    private static final BlockPos GRID = new BlockPos(2, 1, 2);

    private RefinedStorageGridScenarios() {
    }

    private record OpenGrid(CraftingGridBlockEntity grid, AbstractContainerMenu menu, Slot result) {
        List<Integer> counts() {
            List<Integer> counts = new ArrayList<>();
            for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
                counts.add(grid.getCraftingMatrix().getItem(slot).getCount());
            }
            return counts;
        }
    }

    private static void place(GameTestHelper helper) {
        helper.setBlock(GRID, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:crafting_grid")));
    }

    /** Runs {@code scenario} once the grid has joined its network (a few ticks after placement), logging any exception whole. */
    private static void afterPlacing(GameTestHelper helper, Runnable scenario) {
        place(helper);
        helper.runAfterDelay(5, () -> {
            try {
                scenario.run();
            } catch (RuntimeException e) {
                Arffornia.LOGGER.error("Refined Storage grid scenario failed", e);
                throw e;
            }
        });
    }

    private static OpenGrid open(GameTestHelper helper, ServerPlayer player) {
        CraftingGridBlockEntity grid = (CraftingGridBlockEntity) helper.getBlockEntity(GRID);
        for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
            grid.getCraftingMatrix().setItem(slot, MILESTONE_GRID.get(slot).copyWithCount(64));
        }
        AbstractContainerMenu menu = grid.createMenu(1, player.getInventory(), player);
        player.containerMenu = menu;
        Slot result = menu.slots.stream().filter(ResultSlot.class::isInstance).findFirst().orElseThrow();
        return new OpenGrid(grid, menu, result);
    }

    private static void close(ServerPlayer player) {
        player.containerMenu = player.inventoryMenu;
        leave(player);
    }

    static void lockedPlayerCannotTakeTheSharedResult(GameTestHelper helper) {
        afterPlacing(helper, () -> lockedPlayerCannotTakeTheSharedResultNow(helper));
    }

    private static void lockedPlayerCannotTakeTheSharedResultNow(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));
        OpenGrid open = open(helper, player);
        ItemStack shown = open.result().getItem().copy();

        open.menu().clicked(open.result().index, 0, ClickType.PICKUP, player);
        open.menu().clicked(open.result().index, 0, ClickType.QUICK_MOVE, player);
        ItemStack carried = open.menu().getCarried().copy();
        boolean anyEmerald = player.getInventory().contains(new ItemStack(Items.EMERALD));
        List<Integer> counts = open.counts();

        close(player);
        helper.assertTrue(shown.is(Items.EMERALD), "setup: the grid matched without a player and shows the emerald, got " + shown);
        helper.assertTrue(carried.isEmpty() && !anyEmerald && counts.stream().allMatch(count -> count == 64),
                "a locked player takes nothing and the grid keeps every ingredient, got carried " + carried + ", emerald in inventory " + anyEmerald + ", grid " + counts);
        helper.succeed();
    }

    static void unlockedPlayerTakesTheResult(GameTestHelper helper) {
        afterPlacing(helper, () -> unlockedPlayerTakesTheResultNow(helper));
    }

    private static void unlockedPlayerTakesTheResultNow(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        OpenGrid open = open(helper, player);

        open.menu().clicked(open.result().index, 0, ClickType.PICKUP, player);
        ItemStack carried = open.menu().getCarried().copy();
        List<Integer> counts = open.counts();

        close(player);
        helper.assertTrue(carried.is(Items.EMERALD) && counts.stream().allMatch(count -> count == 63),
                "the unlocked player takes one emerald for one of each, got " + carried + " " + counts);
        helper.succeed();
    }
}
