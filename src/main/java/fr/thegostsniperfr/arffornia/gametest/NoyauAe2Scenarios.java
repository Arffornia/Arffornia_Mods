package fr.thegostsniperfr.arffornia.gametest;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageCells;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.parts.automation.ExportBusPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** AE2 is a GameTest pack mod; its types stay out of the holder class, which also loads in runs without AE2. */
final class NoyauAe2Scenarios {
    private NoyauAe2Scenarios() {
    }

    /** A powered network with {@code count} of {@code item} in a drive, and an export bus set to it against {@code port}. */
    static void exportInto(ServerLevel level, BlockPos port, Direction out, Item item, int count) {
        BlockPos bus = port.relative(out);
        BlockPos drive = bus.relative(out);
        ItemStack cell = AEItems.ITEM_CELL_1K.stack();
        StorageCells.getCellInventory(cell, null).insert(AEItemKey.of(item), count, Actionable.MODULATE, IActionSource.empty());
        level.setBlockAndUpdate(drive, AEBlocks.DRIVE.block().defaultBlockState());
        ((DriveBlockEntity) level.getBlockEntity(drive)).getInternalInventory().setItemDirect(0, cell);
        level.setBlockAndUpdate(bus.above(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        PartHelper.setPart(level, bus, null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        ExportBusPart exporter = PartHelper.setPart(level, bus, out.getOpposite(), null, AEParts.EXPORT_BUS.get());
        exporter.getConfig().setStack(0, new GenericStack(AEItemKey.of(item), 1));
    }

    static long stored(ServerLevel level, BlockPos port, Direction out, Item item) {
        ItemStack cell = ((DriveBlockEntity) level.getBlockEntity(port.relative(out, 2))).getInternalInventory().getStackInSlot(0);
        return StorageCells.getCellInventory(cell, null).getAvailableStacks().get(AEItemKey.of(item));
    }
}
