package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.create.QuayLine;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** What a player sees of the side a port works by: at the mouth, at a closed side, then once the Wrench opened it. */
final class PortFacesScene {
    private static final int APART = 48;
    private static final int WAIT_TICKS = 200;

    private PortFacesScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos ground) {
        List<Shot> shots = new ArrayList<>();
        shots.addAll(line(level, player, ground, "mouth", Direction.SOUTH, false));
        shots.addAll(line(level, player, ground.offset(APART, 0, 0), "side", Direction.WEST, false));
        shots.addAll(line(level, player, ground.offset(2 * APART, 0, 0), "opened", Direction.WEST, true));
        shots.addAll(pipes(level, player, ground.offset(3 * APART, 0, 0)));
        shots.addAll(smelterOutput(level, player, ground.offset(4 * APART, 0, 0)));
        return shots;
    }

    private static MultiblockMachineBlockEntity machine(ServerLevel level, ServerPlayer player, BlockPos ground, Block controller) {
        MachineModelsScene.pave(level, ground);
        BlockPos trigger = ground.above(controller == ModBlocks.SMELTER_CONTROLLER.get() ? 2 : 1);
        SceneBuilder.place(level, trigger, controller, Direction.SOUTH);
        SceneBuilder.fill(level, trigger, Direction.SOUTH);
        return (MultiblockMachineBlockEntity) SceneBuilder.form(level, player, trigger);
    }

    private static BlockPos port(ServerLevel level, MultiblockMachineBlockEntity machine, PortKind kind) {
        return machine.parts().stream().filter(pos -> level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.original().getBlock() instanceof PortBlock port && port.kind() == kind)
                .findFirst().orElseThrow();
    }

    private static void open(ServerLevel level, BlockPos port, Direction side) {
        ((MultiblockPartBlockEntity) level.getBlockEntity(port)).cycleSide(side);
    }

    /** The line of Create the owner built: a belt whose funnel gives into the input of an Assembler, here from {@code out}. */
    private static List<Shot> line(ServerLevel level, ServerPlayer player, BlockPos ground, String name, Direction out, boolean isOpened) {
        MultiblockMachineBlockEntity machine = machine(level, player, ground, ModBlocks.ASSEMBLER_CONTROLLER.get());
        BlockPos input = port(level, machine, PortKind.ITEM_INPUT);
        if (isOpened) {
            open(level, input, out);
        }
        QuayLine line = new QuayLine(input, out, out.getClockWise());
        line.build(level);
        long[] since = {-1};
        Predicate<MinecraftServer> ready = server -> {
            line.keepTurning(level);
            since[0] = since[0] < 0 ? level.getGameTime() : since[0];
            boolean isFed = !machine.items().getStackInSlot(0).isEmpty();
            return level.getGameTime() - since[0] > WAIT_TICKS && isFed == (out == Direction.SOUTH || isOpened);
        };
        Consumer<MinecraftServer> load = server -> ((ChestBlockEntity) level.getBlockEntity(line.chest())).setItem(0, new ItemStack(Items.OAK_PLANKS, 16));
        load.accept(level.getServer());
        Vec3 at = Vec3.atCenterOf(input.relative(out));
        Direction across = out.getAxis() == Direction.Axis.Z ? Direction.WEST : Direction.SOUTH;
        return List.of(new Shot("port_faces_belt_" + name, at.add(Vec3.atLowerCornerOf(across.getNormal()).scale(4.5)).add(Vec3.atLowerCornerOf(out.getNormal()).scale(1.5)).add(0, 1.8, 0), at,
                Optional.empty(), ready, noon(level), false));
    }

    private static List<Shot> pipes(ServerLevel level, ServerPlayer player, BlockPos ground) {
        MultiblockMachineBlockEntity machine = machine(level, player, ground, ModBlocks.ASSEMBLER_CONTROLLER.get());
        BlockPos fluid = port(level, machine, PortKind.FLUID_INPUT);
        BlockPos energy = port(level, machine, PortKind.ENERGY_INPUT);
        pipe(level, "mekanism", "basic_mechanical_pipe", fluid.north(), Direction.NORTH);
        pipe(level, "mekanism", "basic_mechanical_pipe", fluid.east(), Direction.EAST);
        pipe(level, "mekanism", "basic_universal_cable", energy.north(), Direction.NORTH);
        pipe(level, "mekanism", "basic_universal_cable", energy.west(), Direction.WEST);
        Vec3 valve = Vec3.atCenterOf(fluid);
        Vec3 plug = Vec3.atCenterOf(energy);
        return List.of(shot(level, "port_faces_pipe_fluid", valve.add(3.2, 2, -3.2), valve, false),
                shot(level, "port_faces_pipe_energy", plug.add(-3.2, 2, -3.2), plug, false));
    }

    private static List<Shot> smelterOutput(ServerLevel level, ServerPlayer player, BlockPos ground) {
        MultiblockMachineBlockEntity machine = machine(level, player, ground.above(), ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos port = port(level, machine, PortKind.ITEM_OUTPUT);
        Direction mouth = Direction.stream().filter(side -> ((MultiblockPartBlockEntity) level.getBlockEntity(port)).side(side) != SideMode.NONE).findFirst().orElseThrow();
        for (BlockPos below : BlockPos.betweenClosed(port.offset(-3, -3, -3), port.offset(3, -1, 3))) {
            level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        Vec3 middle = Vec3.atCenterOf(port);
        Vec3 out = Vec3.atLowerCornerOf(mouth.getNormal());
        Vec3 front = middle.add(out.scale(0.5));
        Vec3 under = middle.add(0, -0.5, 0);
        Consumer<MinecraftServer> hold = server -> player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));
        return List.of(shot(level, "port_faces_look_open", front.add(out.scale(2.2)).add(0, 0.7, 0.9), front, true),
                shot(level, "port_faces_look_closed", under.add(out.scale(1.4)).add(0, -1.6, 0.5), under, true),
                new Shot("port_faces_look_opened", under.add(out.scale(1.4)).add(0, -1.6, 0.5), under, Optional.empty(), server -> true, noon(level).andThen(hold).andThen(server -> {
                    open(level, port, Direction.DOWN);
                }), true),
                new Shot("port_faces_look_hopper", under.add(out.scale(2)).add(0, 0.6, 1.4), under.add(0, -0.4, 0), Optional.empty(), server -> true, noon(level).andThen(server -> {
                    open(level, port, Direction.DOWN);
                    level.setBlockAndUpdate(port.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
                }), true));
    }

    private static void pipe(ServerLevel level, String mod, String id, BlockPos from, Direction away) {
        for (int i = 0; i < 3; i++) {
            level.setBlock(from.relative(away, i), BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(mod, id)).defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static Consumer<MinecraftServer> noon(ServerLevel level) {
        return server -> level.setDayTime(6_000);
    }

    private static Shot shot(ServerLevel level, String name, Vec3 eye, Vec3 target, boolean gui) {
        return new Shot(name, eye, target, Optional.empty(), server -> true, noon(level), gui);
    }
}
