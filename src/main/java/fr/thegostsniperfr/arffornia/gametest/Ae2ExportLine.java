package fr.thegostsniperfr.arffornia.gametest;

import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import appeng.items.storage.CreativeCellItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;

/** A small ME network whose export bus feeds one block. In its own class, so AE2 is only touched by the test that asks. */
final class Ae2ExportLine {
    private Ae2ExportLine() {
    }

    /** The bus at {@code at} looks at its neighbour on {@code side}; an endless store of {@code item} and power stand above it. */
    static void build(ServerLevel level, BlockPos at, Direction side, Item item) {
        PartHelper.setPart(level, at, null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        var bus = PartHelper.setPart(level, at, side, null, AEParts.EXPORT_BUS.asItem());
        bus.getConfig().setStack(0, new GenericStack(AEItemKey.of(item), 1));
        level.setBlockAndUpdate(at.above(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(at.above(2), AEBlocks.ME_CHEST.block().defaultBlockState());
        ((MEChestBlockEntity) level.getBlockEntity(at.above(2))).setCell(CreativeCellItem.ofItems(item));
    }
}
