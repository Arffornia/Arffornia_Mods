package fr.thegostsniperfr.arffornia.gametest;

import mekanism.common.content.qio.QIOCraftingWindow;
import mekanism.common.inventory.container.QIOItemViewerContainer;
import mekanism.common.inventory.container.item.PortableQIODashboardContainer;
import mekanism.common.inventory.container.slot.VirtualInventoryContainerSlot;
import mekanism.common.inventory.container.tile.QIODashboardContainer;
import mekanism.common.network.to_client.qio.BulkQIOData;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.qio.TileEntityQIODashboard;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Mekanism's QIO crafting windows driven through their real menus; kept apart so the GameTest holder loads without Mekanism. */
final class QioCraftingScenarios {
    private static final byte WINDOW = 0;
    private static final int OUTPUT = 9;

    private QioCraftingScenarios() {
    }

    /** One open QIO menu with crafting window 0 filled. */
    record Grid(QIOItemViewerContainer menu, QIOCraftingWindow window) {
        int outputSlot() {
            return menu.getCraftingWindowSlot(WINDOW, OUTPUT).index;
        }

        boolean outputMayBePicked(Player player) {
            return menu.getCraftingWindowSlot(WINDOW, OUTPUT).mayPickup(player);
        }

        /** What the window holds without a player: what a computer reads with {@code getCraftingOutput}. */
        ItemStack outputWithoutPlayer() {
            return window.getOutputSlot().getStack().copy();
        }

        List<ItemStack> inputs() {
            List<ItemStack> inputs = new ArrayList<>();
            for (int slot = 0; slot < OUTPUT; slot++) {
                inputs.add(window.getInputSlot(slot).getStack().copy());
            }
            return inputs;
        }

        ItemStack click(Player player) {
            menu.clicked(outputSlot(), 0, ClickType.PICKUP, player);
            ItemStack carried = menu.getCarried().copy();
            menu.setCarried(ItemStack.EMPTY);
            return carried;
        }

        void shiftClick(Player player) {
            menu.quickMoveStack(player, outputSlot());
        }

        /** Number key 1 on the output: swaps it into the first hotbar slot. */
        void swapToHotbar(Player player) {
            menu.clicked(outputSlot(), 0, ClickType.SWAP, player);
        }

        void close(Player player) {
            menu.removed(player);
        }
    }

    static Grid dashboard(GameTestHelper helper, BlockPos pos, ServerPlayer player, List<ItemStack> grid) {
        helper.setBlock(pos, MekanismBlocks.QIO_DASHBOARD.defaultState());
        TileEntityQIODashboard tile = (TileEntityQIODashboard) helper.getBlockEntity(pos);
        QIODashboardContainer menu = new QIODashboardContainer(1, player.getInventory(), tile, false, BulkQIOData.INITIAL_SERVER);
        return fill(menu, tile.getCraftingWindows()[WINDOW], grid);
    }

    static Grid portable(ServerPlayer player, List<ItemStack> grid) {
        ItemStack dashboard = new ItemStack(MekanismItems.PORTABLE_QIO_DASHBOARD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, dashboard);
        PortableQIODashboardContainer menu = new PortableQIODashboardContainer(1, player.getInventory(), InteractionHand.MAIN_HAND, dashboard, false,
                BulkQIOData.INITIAL_SERVER);
        return fill(menu, menu.getCraftingWindow(WINDOW), grid);
    }

    private static Grid fill(QIOItemViewerContainer menu, QIOCraftingWindow window, List<ItemStack> grid) {
        for (int slot = 0; slot < grid.size(); slot++) {
            window.getInputSlot(slot).setStack(grid.get(slot).copy());
        }
        return new Grid(menu, window);
    }

    static boolean outputSlotIsVirtual(Grid grid) {
        return grid.menu().getCraftingWindowSlot(WINDOW, OUTPUT) instanceof VirtualInventoryContainerSlot;
    }
}
