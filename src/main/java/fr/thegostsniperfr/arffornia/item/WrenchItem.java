package fr.thegostsniperfr.arffornia.item;

import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorLinks;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlock;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonConfig;
import fr.thegostsniperfr.arffornia.machine.heliostat.HeliostatLinks;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.FormsInPlace;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PortMouth;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Forms a structure when used on its trigger block, links a heliostat mirror to a receiver (mirror first), links the
 * nodes of a Particle Accelerator ring (sneaking: opens a pylon's screen, or checks the Injector's ring), and switches
 * a formed port's or a single-block machine's face. Sneaking with it picks an unformed multiblock block back up, and changes nothing on a formed one. Runs before the block's own interaction, so wrenching a formed part
 * does not open the machine. It also flattens iron at a crafting table, and stays in the grid.
 */
public class WrenchItem extends Item {
    public WrenchItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return stack.copy();
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (level.getBlockEntity(pos) instanceof MirrorBlockEntity) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                HeliostatLinks.selectMirror(stack, player, pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (level.getBlockEntity(pos) instanceof ReceiverBlockEntity receiver) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                HeliostatLinks.linkTo(stack, player, receiver);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (level.getBlockState(pos).getBlock() instanceof PylonBlock) {
            BlockPos head = PylonBlock.headOf(level.getBlockState(pos), pos);
            if (context.getPlayer() instanceof ServerPlayer player && level.getBlockEntity(head) instanceof PylonBlockEntity pylon) {
                if (context.isSecondaryUseActive()) {
                    PylonConfig.open(player, pylon);
                } else {
                    AcceleratorLinks.use(stack, player, head);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        InjectorBlockEntity injector = injectorAt(level, pos);
        if (injector != null) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                if (!context.isSecondaryUseActive()) {
                    AcceleratorLinks.use(stack, player, injector.getBlockPos());
                } else if (Multiblocks.mayConfigure(player, injector)) {
                    AcceleratorLinks.checkRing(player, injector);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (context.isSecondaryUseActive() && Multiblocks.isLoosePart(level, pos)) {
            if (context.getPlayer() instanceof ServerPlayer player && level instanceof ServerLevel serverLevel) {
                pickUp(serverLevel, pos, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (context.isSecondaryUseActive() && context.getPlayer() != null
                && (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity || level.getBlockEntity(pos) instanceof FormsInPlace
                || level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity)) {
            Multiblocks.explainFormed(context.getPlayer());
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.port().isPresent()) {
            if (context.getPlayer() instanceof ServerPlayer player && Multiblocks.mayConfigure(player, part)) {
                switchSide(player, part, context.getClickedFace());
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (level.getBlockState(pos).getBlock() instanceof PortMouth port) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                wrenchPort(level, pos, player, port, context.getClickedFace());
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (level.getBlockEntity(pos) instanceof MachineBlockEntity machine && machine.hasSides()) {
            if (context.getPlayer() instanceof ServerPlayer player && Multiblocks.mayConfigure(player, machine)) {
                machine.cycleSide(context.getClickedFace()).ifPresent(mode -> player.displayClientMessage(Component.translatable(
                        "chat.arffornia.machine.side",
                        Component.translatable("gui.arffornia.machine.face." + context.getClickedFace().getSerializedName()),
                        Component.translatable(mode.translationKey())), true));
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (MultiblockDefinitions.forTrigger(level, level.getBlockState(pos).getBlock()).isPresent()) {
            if (context.getPlayer() instanceof ServerPlayer player && level instanceof ServerLevel serverLevel) {
                Multiblocks.tryForm(serverLevel, pos, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        // the block against a port can hide the side to open: a hopper under an output leaves no room to aim at it
        Optional<Direction> toPort = context.isSecondaryUseActive() ? Optional.empty() : MultiblockPartBlockEntity.closedPortBeside(level, pos);
        if (toPort.isPresent() && level.getBlockEntity(pos.relative(toPort.get())) instanceof MultiblockPartBlockEntity part) {
            if (context.getPlayer() instanceof ServerPlayer player && Multiblocks.mayConfigure(player, part)) {
                switchSide(player, part, toPort.get().getOpposite());
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return InteractionResult.PASS;
    }

    /** A loose port turns its mouth to the side clicked, or away from it; one that stayed itself in a machine opens or closes that side. */
    private static void wrenchPort(Level level, BlockPos pos, ServerPlayer player, PortMouth port, Direction side) {
        if (!Multiblocks.isLoosePart(level, pos)) {
            if (level.getBlockEntity(pos) instanceof FormsInPlace part && Multiblocks.mayConfigure(player, part)) {
                port.cycleSide(level, pos, side).ifPresent(mode -> sideSwitched(player, level.getBlockState(pos).getBlock(), pos, side, mode));
            }
            return;
        }
        if (level.mayInteract(player, pos)) {
            port.turn(level, pos, port.mouth(level.getBlockState(pos)) == side ? side.getOpposite() : side);
        }
    }

    private static void switchSide(ServerPlayer player, MultiblockPartBlockEntity part, Direction side) {
        part.cycleSide(side).ifPresent(mode -> sideSwitched(player, part.original().getBlock(), part.getBlockPos(), side, mode));
    }

    private static void sideSwitched(ServerPlayer player, Block port, BlockPos pos, Direction side, SideMode mode) {
        if (mode != SideMode.NONE) {
            TriggerBus.fire(player, TriggerEvent.of("port_opened", Map.of("block", BuiltInRegistries.BLOCK.getKey(port).toString())).at(pos));
        }
        player.displayClientMessage(Component.translatable("chat.arffornia.multiblock.port_side",
                Component.translatable("gui.arffornia.machine.face." + side.getSerializedName()), Component.translatable(mode.translationKey())), true);
    }

    /** Breaks the block like a player would, so protections have their say, and hands it over. */
    private static void pickUp(ServerLevel level, BlockPos pos, ServerPlayer player) {
        BlockState state = level.getBlockState(pos);
        if (!level.mayInteract(player, pos) || CommonHooks.fireBlockBreak(level, player.gameMode.getGameModeForPlayer(), player, pos, state).isCanceled()) {
            return;
        }
        List<ItemStack> drops = player.isCreative() ? List.of() : Block.getDrops(state, level, pos, level.getBlockEntity(pos), player, player.getMainHandItem());
        if (level.destroyBlock(pos, false, player)) {
            drops.forEach(player.getInventory()::placeItemBackInInventory);
        }
    }

    /** The formed Injector at {@code pos}, or whose casing is at {@code pos}; its ports keep their own Wrench use. */
    @Nullable
    private static InjectorBlockEntity injectorAt(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof InjectorBlockEntity injector) {
            return injector.isFormed() ? injector : null;
        }
        if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.port().isEmpty()
                && part.machine() instanceof InjectorBlockEntity injector) {
            return injector;
        }
        return null;
    }
}
