package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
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
    /** Two passes of a slat of the belt. */
    private static final int BELT_FRAMES = 10;
    /** One step of the Assembler's line, from a stop to the same stop of the next part. */
    private static final int LINE_FRAMES = 50;

    private MachineModelsScene() {
    }

    static List<Shot> smelter(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos controller = ground.above(2);
        MultiblockMachineBlockEntity machine = formed(level, player, controller, ModBlocks.SMELTER_CONTROLLER.get());
        Vec3 floor = Vec3.atBottomCenterOf(controller.north().below());
        List<Shot> shots = new ArrayList<>(around("smelter_idle", floor, 5.2, NOON, ignored -> true, nothing()));
        Predicate<MinecraftServer> working = ignored -> machine(level, controller).working();
        Consumer<MinecraftServer> run = ignored -> {
            machine(level, controller).fuelSlot().setStackInSlot(0, new ItemStack(Items.COAL, 64));
            SceneBuilder.chargeSmelter(machine(level, controller).itemView(SideMode.INPUT));
        };
        shots.add(frames("smelter_start", floor.add(3.2, EYE, 4.2), floor.add(0.4, 1, 0.6), NOON, working, run, 30));
        shots.addAll(around("smelter_working", floor, 5.2, NOON, working, nothing()));
        shots.add(frames("smelter_cast", floor.add(4.6, EYE, 1.2), floor.add(1.2, 1, 0), NOON, working, nothing(), CYCLE_FRAMES));
        // the belt runs in the crown, seen from a block as high as the machine
        shots.add(frames("smelter_belt", floor.add(0.8, 3 + EYE, 2.4), floor.add(0, 2.8, 0), NOON, working, nothing(), BELT_FRAMES));
        shots.addAll(around("smelter_night", floor, 5.2, MIDNIGHT, working, nothing()));
        shots.add(frames("smelter_blocked", floor.add(4.6, EYE, 1.2), floor.add(1.2, 1, 0), NOON,
                ignored -> machine(level, controller).blocked(), ignored -> fillOutputs(machine(level, controller), new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 64)), CYCLE_FRAMES + 15));
        shots.add(frames("smelter_belt_stopped", floor.add(0.8, 3 + EYE, 2.4), floor.add(0, 2.8, 0), NOON, ignored -> machine(level, controller).blocked(), nothing(), BELT_FRAMES));

        BlockPos kinetic = controller.offset(APART, 0, 0);
        formed(level, player, kinetic, ModBlocks.SMELTER_CONTROLLER.get());
        // the same machine built again with a Create port in the firebox's place
        level.destroyBlock(kinetic, false);
        SceneBuilder.place(level, kinetic, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        if (HandBlocksScene.motorised(level, kinetic.below(), Direction.SOUTH, Direction.SOUTH)) {
            SceneBuilder.form(level, player, kinetic);
            SceneBuilder.chargeSmelter(machine(level, kinetic).itemView(SideMode.INPUT));
            Vec3 base = Vec3.atBottomCenterOf(kinetic.north().below());
            shots.add(shot("smelter_kinetic", base.add(3.4, EYE, 4.2), base.add(0, 1.2, 0), NOON, ignored -> machine(level, kinetic).working(), nothing()));
        }
        return shots;
    }

    /** What a player hears of each machine alone, from its start to a full output, then of twenty of them in one room. */
    static List<Shot> sound(ServerLevel level, ServerPlayer player, BlockPos ground) {
        List<Shot> shots = new ArrayList<>();
        for (boolean isSmelter : new boolean[] {true, false}) {
            BlockPos controller = isSmelter ? ground.above(2) : ground.offset(APART, 1, 0);
            add(level, player, controller, isSmelter);
            Vec3 floor = Vec3.atBottomCenterOf(controller);
            Vec3 eye = floor.add(1, EYE, 4);
            String name = RocketScene.SOUND + (isSmelter ? "smelter_" : "assembler_");
            shots.add(heard(level, name + "1_rest", eye, floor, 3, nothing()));
            shots.add(heard(level, name + "2_start", eye, floor, 40, ignored -> run(machine(level, controller), isSmelter)));
            shots.add(heard(level, name + "3_full", eye, floor, 8, ignored -> fillOutputs(machine(level, controller),
                    new ItemStack(isSmelter ? ModItems.BLISTER_STEEL_INGOT.get() : ModItems.TARRED_PLANK.get(), 64))));
        }
        BlockPos room = ground.offset(2 * APART, 0, 0);
        List<BlockPos> machines = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            BlockPos controller = room.offset(7 * (i % 5) - 14, i % 2 == 0 ? 2 : 1, 7 * (i / 5) - 10);
            add(level, player, controller, i % 2 == 0);
            machines.add(controller);
        }
        Vec3 middle = Vec3.atBottomCenterOf(room.offset(3, 1, 0));
        shots.add(heard(level, RocketScene.SOUND + "room_1_rest", middle.add(0, EYE, 0), middle.add(3, 1, -8), 3, nothing()));
        shots.add(heard(level, RocketScene.SOUND + "room_2_start", middle.add(0, EYE, 0), middle.add(3, 1, -8), 25, ignored -> {
            for (int i = 0; i < machines.size(); i++) {
                run(machine(level, machines.get(i)), i % 2 == 0);
            }
        }));
        return shots;
    }

    private static void add(ServerLevel level, ServerPlayer player, BlockPos controller, boolean isSmelter) {
        if (isSmelter) {
            formed(level, player, controller, ModBlocks.SMELTER_CONTROLLER.get());
        } else {
            assemblerDriven(level, player, controller, PortKind.FIREBOX);
        }
    }

    private static void run(MultiblockMachineBlockEntity machine, boolean isSmelter) {
        if (!isSmelter) {
            assemble(machine);
            return;
        }
        machine.fuelSlot().setStackInSlot(0, new ItemStack(Items.COAL, 64));
        SceneBuilder.chargeSmelter(machine.itemView(SideMode.INPUT));
    }

    /** The picture is taken after that many seconds of listening. */
    private static Shot heard(ServerLevel level, String name, Vec3 eye, Vec3 target, int seconds, Consumer<MinecraftServer> setup) {
        AtomicLong from = new AtomicLong();
        return shot(name, eye, target, NOON, ignored -> level.getGameTime() - from.get() >= seconds * 20L, server -> {
            from.set(level.getGameTime());
            setup.accept(server);
        });
    }

    /** The brick a player lays beside the brick of the finished machine, close by and from fifteen blocks, by day and by night. */
    static List<Shot> brick(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos controller = ground.above(2);
        MultiblockMachineBlockEntity finished = formed(level, player, controller, ModBlocks.SMELTER_CONTROLLER.get());
        finished.fuelSlot().setStackInSlot(0, new ItemStack(Items.COAL, 64));
        SceneBuilder.chargeSmelter(finished.itemView(SideMode.INPUT));
        BlockPos started = controller.west(5);
        SceneBuilder.place(level, started, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        SceneBuilder.fill(level, started, Direction.SOUTH);
        BlockPos top = started.north().above();
        BlockPos.betweenClosed(top.offset(-1, 0, 0), top.offset(1, 0, 1)).forEach(pos -> level.removeBlock(pos, false));

        Vec3 machine = Vec3.atBottomCenterOf(controller.north().below());
        Vec3 site = Vec3.atBottomCenterOf(started.north().below());
        Vec3 between = machine.add(site).scale(0.5);
        Predicate<MinecraftServer> working = ignored -> machine(level, controller).working();
        List<Shot> shots = new ArrayList<>();
        for (long time : new long[]{NOON, MIDNIGHT}) {
            String when = time == NOON ? "day" : "night";
            shots.add(shot("brick_finished_close_" + when, machine.add(-1.9, EYE, 3), machine.add(0, 1.4, 0), time, working, nothing()));
            shots.add(shot("brick_started_close_" + when, site.add(-1.9, EYE, 3), site.add(0, 1.4, 0), time, working, nothing()));
            shots.add(shot("brick_both_" + when, between.add(0, EYE, 6), between.add(0, 1.4, 0), time, working, nothing()));
            shots.add(shot("brick_both_far_" + when, between.add(-8.6, EYE, 12.3), between.add(0, 1.4, 0), time, working, nothing()));
        }
        return shots;
    }

    static List<Shot> assembler(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos controller = ground.above();
        List<Shot> shots = new ArrayList<>();
        assemblerDriven(level, player, controller, PortKind.FIREBOX);
        Vec3 floor = Vec3.atBottomCenterOf(controller).add(0, 0, -0.5);
        Predicate<MinecraftServer> working = ignored -> machine(level, controller).working();
        shots.addAll(around("assembler_idle", floor, 6.2, NOON, ignored -> true, nothing()));
        shots.add(frames("assembler_start", floor.add(0.6, EYE, 5), floor.add(0, 1.4, 0), NOON, working, ignored -> assemble(machine(level, controller)), 2 * LINE_FRAMES));
        shots.addAll(around("assembler_working", floor, 6.2, NOON, working, nothing()));
        shots.add(frames("assembler_line", floor.add(0.6, EYE + 0.3, 3.6), floor.add(0.2, 1.2, 0), NOON, working, nothing(), 2 * LINE_FRAMES));
        shots.add(frames("assembler_exit", floor.add(3.2, EYE, 3.2), floor.add(1.7, 0.7, 0.4), NOON, working, nothing(), 2 * LINE_FRAMES));
        shots.addAll(around("assembler_night", floor, 6.2, MIDNIGHT, working, nothing()));
        shots.add(frames("assembler_blocked", floor.add(3.2, EYE, 3.2), floor.add(1.7, 0.7, 0.4), NOON,
                ignored -> machine(level, controller).blocked(), ignored -> fillOutputs(machine(level, controller), new ItemStack(ModItems.TARRED_PLANK.get(), 64)), 4 * LINE_FRAMES));

        BlockPos powered = controller.offset(APART, 0, 0);
        assemblerDriven(level, player, powered, PortKind.ENERGY_INPUT);
        Vec3 there = Vec3.atBottomCenterOf(powered).add(0, 0, -0.5);
        shots.add(shot("assembler_energy", there.add(-5, EYE, 3), there.add(-1, 1.3, 0), NOON, ignored -> machine(level, powered).working(), ignored -> {
            machine(level, powered).energy().setEnergy(machine(level, powered).energy().getMaxEnergyStored());
            assemble(machine(level, powered));
        }));
        BlockPos kinetic = controller.offset(2 * APART, 0, 0);
        if (assemblerOnCreate(level, player, kinetic)) {
            Vec3 base = Vec3.atBottomCenterOf(kinetic).add(0, 0, -0.5);
            shots.add(shot("assembler_kinetic", base.add(-5, EYE, 3), base.add(-1, 1.3, 0), NOON, ignored -> machine(level, kinetic).working(), ignored -> assemble(machine(level, kinetic))));
        }
        return shots;
    }

    static void assemblerDriven(ServerLevel level, ServerPlayer player, BlockPos controller, PortKind drive) {
        pave(level, controller.below());
        SceneBuilder.place(level, controller, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.SOUTH);
        SceneBuilder.fill(level, controller, Direction.SOUTH);
        level.setBlockAndUpdate(drive(controller), PortBlock.of(drive, Direction.WEST));
        SceneBuilder.form(level, player, controller);
    }

    private static boolean assemblerOnCreate(ServerLevel level, ServerPlayer player, BlockPos controller) {
        pave(level, controller.below());
        SceneBuilder.place(level, controller, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.SOUTH);
        SceneBuilder.fill(level, controller, Direction.SOUTH);
        level.removeBlock(drive(controller), false);
        if (!HandBlocksScene.motorised(level, drive(controller), Direction.WEST, Direction.WEST)) {
            return false;
        }
        SceneBuilder.form(level, player, controller);
        return true;
    }

    /** The drive of a south-facing Assembler: the back corner on the left of a player who faces it. */
    private static BlockPos drive(BlockPos controller) {
        return controller.offset(-2, 0, -1);
    }

    static void assemble(MultiblockMachineBlockEntity machine) {
        if (machine.fireboxes() > 0) {
            machine.fuelSlot().setStackInSlot(0, new ItemStack(Items.COAL, 64));
        }
        ((AssemblerBlockEntity) machine).fluidInput().fill(new FluidStack(ModFluids.WOOD_TAR.get(), 4_000), IFluidHandler.FluidAction.EXECUTE);
        ItemHandlerHelper.insertItem(machine.itemView(SideMode.INPUT), new ItemStack(Items.OAK_PLANKS, 64), false);
    }

    static void pave(ServerLevel level, BlockPos ground) {
        for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-12, 0, -12), ground.offset(12, 0, 12))) {
            level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static MultiblockMachineBlockEntity formed(ServerLevel level, ServerPlayer player, BlockPos controller, Block trigger) {
        pave(level, controller.below(2));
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
