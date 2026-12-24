package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The Smelter and the Assembler (on fire, then on energy) as a player meets them: each block placed from the item in hand,
 * ports faced from outside, then formed, at work, and back to blocks after one is broken.
 */
final class HandMachinesScene {
    private static final int APART = 24;
    private static final int WORK_FRAMES = 24;

    private HandMachinesScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos ground) {
        List<Shot> shots = new ArrayList<>();
        shots.addAll(machine(level, player, ground.above(), ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.FIREBOX.get(), "smelter"));
        shots.addAll(machine(level, player, ground.offset(APART, 1, 0), ModBlocks.ASSEMBLER_CONTROLLER.get(), ModBlocks.FIREBOX.get(), "assembler_fire"));
        shots.addAll(machine(level, player, ground.offset(2 * APART, 1, 0), ModBlocks.ASSEMBLER_CONTROLLER.get(), ModBlocks.ENERGY_INPUT_PORT.get(), "assembler_energy"));
        return shots;
    }

    private static List<Shot> machine(ServerLevel level, ServerPlayer player, BlockPos trigger, Block controller, PortBlock drive, String name) {
        Vec3 middle = Vec3.atCenterOf(trigger.north()).add(0, 0.4, 0);
        double away = controller == ModBlocks.ASSEMBLER_CONTROLLER.get() ? 1.5 : 1;
        Vec3 front = middle.add(2.6 * away, 1.4, 3.4 * away);
        Vec3 back = middle.add(3 * away, 1.6, -3.2 * away);
        Predicate<MinecraftServer> always = server -> true;
        Predicate<MinecraftServer> working = server -> level.getBlockEntity(trigger) instanceof MultiblockMachineBlockEntity machine && machine.working();
        return List.of(
                shot(name + "_built_front", front, middle, always, server -> buildByHand(level, player, trigger, controller, drive), 1),
                shot(name + "_built_back", back, middle, always, nothing(), 1),
                shot(name + "_formed_idle", front, middle, always, server -> SceneBuilder.form(level, player, trigger), 1),
                shot(name + "_formed_idle_back", back, middle, always, nothing(), 1),
                shot(name + "_working", front, middle, working, server -> run(level, trigger, drive), WORK_FRAMES),
                shot(name + "_working_back", back, middle, working, nothing(), WORK_FRAMES),
                shot(name + "_one_broken", front, middle, always, server -> breakOne(level, player, trigger), 1));
    }

    private static Consumer<MinecraftServer> nothing() {
        return server -> {
        };
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup, int frames) {
        return new Shot("hand_machines_" + name, eye, target, Optional.empty(), ready, setup, false, frames);
    }

    private static void buildByHand(ServerLevel level, ServerPlayer player, BlockPos trigger, Block controller, PortBlock drive) {
        placeByHand(level, player, trigger, controller, Direction.SOUTH);
        var shape = MultiblockDefinitions.forTrigger(level, controller).orElseThrow().shape();
        List<BlockPlacement> plan = shape.missing(level, trigger, Direction.SOUTH).stream()
                .sorted(Comparator.comparingInt(placement -> placement.pos().getY())).toList();
        for (BlockPlacement placement : plan) {
            Block block = placement.state().is(ModBlocks.ENERGY_INPUT_PORT.get()) ? drive : placement.state().getBlock();
            Direction front = placement.state().getOptionalValue(PortBlock.FACING).orElse(Direction.SOUTH);
            placeByHand(level, player, placement.pos(), block, front);
        }
        if (!shape.missing(level, trigger, Direction.SOUTH).isEmpty()) {
            throw new IllegalStateException("The machine at " + trigger + " still misses blocks after the player placed the plan");
        }
    }

    /** From three blocks ahead of the side that will be the front, looking at it. */
    private static void placeByHand(ServerLevel level, ServerPlayer player, BlockPos pos, Block block, Direction front) {
        Vec3 target = Vec3.atCenterOf(pos);
        Vec3 eye = target.add(Vec3.atLowerCornerOf(front.getNormal()).scale(3));
        player.setPos(eye.x, eye.y - player.getEyeHeight(), eye.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        ItemStack stack = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(target, front, pos, false));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        if (!level.getBlockState(pos).is(block)) {
            throw new IllegalStateException("The player could not place " + block + " at " + pos);
        }
    }

    private static void run(ServerLevel level, BlockPos trigger, PortBlock drive) {
        MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) level.getBlockEntity(trigger);
        if (drive == ModBlocks.FIREBOX.get()) {
            BlockPos firebox = machine.parts().stream().filter(pos -> level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.original().is(drive)).findFirst().orElseThrow();
            IItemHandler fuel = level.getCapability(Capabilities.ItemHandler.BLOCK, firebox, Direction.SOUTH);
            if (fuel == null || !fuel.insertItem(0, new ItemStack(Items.COAL, 16), false).isEmpty()) {
                throw new IllegalStateException("The firebox refused coal at " + firebox);
            }
        }
        if (machine instanceof AssemblerBlockEntity assembler) {
            assembler.fluidInput().fill(new FluidStack(ModFluids.WOOD_TAR.get(), 4_000), IFluidHandler.FluidAction.EXECUTE);
        }
        if (!(machine instanceof AssemblerBlockEntity)) {
            SceneBuilder.chargeSmelter(machine.itemView(SideMode.INPUT));
            return;
        }
        ItemStack input = new ItemStack(Items.OAK_PLANKS, 64);
        if (drive == ModBlocks.ENERGY_INPUT_PORT.get()) {
            SceneBuilder.feed(machine, input);
        } else if (!ItemHandlerHelper.insertItem(machine.itemView(SideMode.INPUT), input, false).isEmpty()) {
            throw new IllegalStateException("The machine refused " + input);
        }
    }

    private static void breakOne(ServerLevel level, ServerPlayer player, BlockPos trigger) {
        MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) level.getBlockEntity(trigger);
        BlockPos corner = machine.parts().stream().max(Comparator.comparingInt((BlockPos pos) -> pos.getY())
                .thenComparingInt(BlockPos::getZ).thenComparingInt(pos -> -pos.getX())).orElseThrow();
        player.gameMode.destroyBlock(corner);
        if (level.getBlockEntity(trigger) instanceof MultiblockMachineBlockEntity) {
            throw new IllegalStateException("The machine at " + trigger + " is still formed without the block at " + corner);
        }
    }
}
