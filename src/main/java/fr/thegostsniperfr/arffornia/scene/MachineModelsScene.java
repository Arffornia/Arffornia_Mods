package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The machine models as a player on foot sees them: four sides and close by, at rest, at work and stopped by a full
 * output, by day and by night, then driven by Create.
 */
final class MachineModelsScene {
    private static final long NOON = 6_000;
    private static final long MIDNIGHT = 18_000;
    private static final double EYE = 1.62;
    /** Beyond the render distance of the other machines' shots. */
    private static final int APART = 160;
    /** One whole cycle of the Smelter's model, two ticks a frame. */
    private static final int CYCLE_FRAMES = 60;

    private MachineModelsScene() {
    }

    static List<Shot> smelter(MinecraftServer server, ServerLevel level, ServerPlayer player, BlockPos ground) {
        SceneBuilder.registerSmelterRecipe(server);
        BlockPos controller = ground.above(2);
        MultiblockMachineBlockEntity machine = formed(level, player, controller, ModBlocks.SMELTER_CONTROLLER.get());
        Vec3 floor = Vec3.atBottomCenterOf(controller.north().below());
        List<Shot> shots = new ArrayList<>(around("smelter_idle", floor, 5.2, NOON, ignored -> true, nothing()));
        Predicate<MinecraftServer> working = ignored -> machine(level, controller).working();
        Consumer<MinecraftServer> run = ignored -> {
            machine(level, controller).fuelSlot().setStackInSlot(0, new ItemStack(Items.COAL, 64));
            ItemHandlerHelper.insertItem(machine(level, controller).itemView(SideMode.INPUT), new ItemStack(Items.RAW_IRON, 64), false);
        };
        shots.add(frames("smelter_start", floor.add(3.2, EYE, 4.2), floor.add(0.4, 1, 0.6), NOON, working, run, 30));
        shots.addAll(around("smelter_working", floor, 5.2, NOON, working, nothing()));
        shots.add(frames("smelter_cast", floor.add(4.6, EYE, 1.2), floor.add(1.2, 1, 0), NOON, working, nothing(), CYCLE_FRAMES));
        shots.addAll(around("smelter_night", floor, 5.2, MIDNIGHT, working, nothing()));
        shots.add(frames("smelter_blocked", floor.add(4.6, EYE, 1.2), floor.add(1.2, 1, 0), NOON,
                ignored -> machine(level, controller).blocked(), ignored -> fillOutputs(machine(level, controller), new ItemStack(Items.IRON_INGOT, 64)), CYCLE_FRAMES + 15));

        BlockPos kinetic = controller.offset(APART, 0, 0);
        formed(level, player, kinetic, ModBlocks.SMELTER_CONTROLLER.get());
        // the same machine built again with a Create port in the firebox's place
        level.destroyBlock(kinetic, false);
        SceneBuilder.place(level, kinetic, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        if (HandBlocksScene.motorised(level, kinetic.below(), Direction.SOUTH, Direction.SOUTH)) {
            SceneBuilder.form(level, player, kinetic);
            ItemHandlerHelper.insertItem(machine(level, kinetic).itemView(SideMode.INPUT), new ItemStack(Items.RAW_IRON, 64), false);
            Vec3 base = Vec3.atBottomCenterOf(kinetic.north().below());
            shots.add(shot("smelter_kinetic", base.add(3.4, EYE, 4.2), base.add(0, 1.2, 0), NOON, ignored -> machine(level, kinetic).working(), nothing()));
        }
        return shots;
    }

    private static MultiblockMachineBlockEntity formed(ServerLevel level, ServerPlayer player, BlockPos controller, Block trigger) {
        for (BlockPos pos : BlockPos.betweenClosed(controller.offset(-12, -2, -12), controller.offset(12, -2, 12))) {
            level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        SceneBuilder.place(level, controller, trigger, Direction.SOUTH);
        SceneBuilder.fill(level, controller, Direction.SOUTH);
        return (MultiblockMachineBlockEntity) SceneBuilder.form(level, player, controller);
    }

    private static MultiblockMachineBlockEntity machine(ServerLevel level, BlockPos controller) {
        return (MultiblockMachineBlockEntity) level.getBlockEntity(controller);
    }

    private static void fillOutputs(MultiblockMachineBlockEntity machine, ItemStack full) {
        int outputs = machine.type().layout().outputs();
        for (int i = 0; i < outputs; i++) {
            machine.items().setStackInSlot(machine.type().layout().inputs() + i, full.copy());
        }
    }

    /** The four sides and two corners at a standing player's eye height, {@code away} blocks from the middle. */
    private static List<Shot> around(String name, Vec3 floor, double away, long time, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup) {
        Vec3 target = floor.add(0, 1.4, 0);
        double corner = away * 0.75;
        return List.of(
                shot(name + "_front", floor.add(0, EYE, away), target, time, ready, setup),
                shot(name + "_corner", floor.add(corner, EYE, corner), target, time, ready, nothing()),
                shot(name + "_right", floor.add(away, EYE, 0), target, time, ready, nothing()),
                shot(name + "_back", floor.add(-corner * 0.4, EYE, -away), target, time, ready, nothing()),
                shot(name + "_left", floor.add(-away, EYE, 0), target, time, ready, nothing()));
    }

    private static Consumer<MinecraftServer> nothing() {
        return server -> {
        };
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, long time, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup) {
        return frames(name, eye, target, time, ready, setup, 1);
    }

    private static Shot frames(String name, Vec3 eye, Vec3 target, long time, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup, int frames) {
        return new Shot(name, eye, target, Optional.empty(), ready, server -> {
            server.overworld().setDayTime(time);
            setup.accept(server);
        }, false, frames);
    }
}
