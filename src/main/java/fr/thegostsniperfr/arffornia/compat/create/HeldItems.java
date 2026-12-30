package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.fluids.drain.ItemDrainBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlockEntity;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.chute.ChuteBlockEntity;
import com.simibubi.create.content.logistics.depot.EjectorBlockEntity;
import com.simibubi.create.content.logistics.packagePort.PackagePortBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.content.logistics.tunnel.BrassTunnelBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * What a block of a contraption holds. The block entity has no level here and must not get one: Create's belts and tunnels
 * would then answer for the real blocks at that place. So each kind that can be read alone is named.
 */
public final class HeldItems {
    private HeldItems() {
    }

    public static List<ItemStack> of(Level level, StructureBlockInfo block) {
        if (block.nbt() == null) {
            return List.of();
        }
        HolderLookup.Provider registries = level.registryAccess();
        return switch (BlockEntity.loadStatic(BlockPos.ZERO, block.state(), block.nbt(), registries)) {
            case Container container -> in(new InvWrapper(container));
            case MechanicalCrafterBlockEntity crafter -> join(in(crafter.getInventory()),
                    block.nbt().getCompound("GroupedItems").getList("Grid", Tag.TAG_COMPOUND).stream().map(cell -> ItemStack.parseOptional(registries, ((CompoundTag) cell).getCompound("item"))));
            case SawBlockEntity saw -> in(saw.inventory);
            case ItemDrainBlockEntity drain -> List.of(drain.getHeldItemStack());
            case ChuteBlockEntity chute -> List.of(chute.getItem());
            case PackagerBlockEntity packager -> join(List.of(packager.heldBox),
                    packager.queuedExitingPackages.stream().flatMap(queued -> Stream.generate(queued.stack::copy).limit(queued.count)));
            case PackagePortBlockEntity port -> in(port.inventory);
            case BeltBlockEntity belt when belt.isController() -> belt.getInventory().getTransportedItems().stream().map(moving -> moving.stack).toList();
            case ArmBlockEntity arm -> List.of(ItemStack.parseOptional(registries, block.nbt().getCompound("HeldItem")));
            case DeployerBlockEntity deployer -> join(saved(block, "Inventory", registries), saved(block, "Overflow", registries).stream());
            case BasinBlockEntity basin -> join(byCapability(level, block, basin), saved(block, "Overflow", registries).stream());
            case MillstoneBlockEntity millstone -> byCapability(level, block, millstone);
            case StockTickerBlockEntity ticker -> byCapability(level, block, ticker);
            case BrassTunnelBlockEntity tunnel -> byCapability(level, block, tunnel);
            case EjectorBlockEntity ejector -> byCapability(level, block, ejector);
            case null, default -> List.of();
        };
    }

    public static List<ItemStack> in(IItemHandler contents) {
        return IntStream.range(0, contents.getSlots()).mapToObj(contents::getStackInSlot).toList();
    }

    private static List<ItemStack> byCapability(Level level, StructureBlockInfo block, BlockEntity machine) {
        return in(level.getCapability(Capabilities.ItemHandler.BLOCK, BlockPos.ZERO, block.state(), machine, null));
    }

    private static List<ItemStack> saved(StructureBlockInfo block, String list, HolderLookup.Provider registries) {
        return block.nbt().getList(list, Tag.TAG_COMPOUND).stream().map(item -> ItemStack.parseOptional(registries, (CompoundTag) item)).toList();
    }

    private static List<ItemStack> join(List<ItemStack> held, Stream<ItemStack> moving) {
        return Stream.concat(held.stream(), moving).toList();
    }
}
