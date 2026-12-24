package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The ports and controllers as a player meets them: placed in a row, by day and by night, close by and from 10 blocks,
 * in hand, then on formed machines with the pipes and cables of Mekanism against them.
 */
final class PortsScene {
    private static final long NOON = 6_000;
    private static final long MIDNIGHT = 18_000;
    private static final double EYE = 1.62;
    /** Beyond the render distance of the other shots. */
    private static final int APART = 160;
    /** One loop of a controller's window, 16 drawings of 2 ticks. */
    private static final int WINDOW_FRAMES = 16;

    private PortsScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos ground) {
        List<Shot> shots = new ArrayList<>(placed(level, player, ground));
        shots.addAll(assembler(level, player, ground.offset(APART, 0, 0)));
        shots.addAll(settlingTank(level, player, ground.offset(2 * APART, 0, 0)));
        return shots;
    }

    private static List<Shot> placed(ServerLevel level, ServerPlayer player, BlockPos ground) {
        MachineModelsScene.pave(level, ground);
        List<Block> row = List.of(ModBlocks.ITEM_INPUT_PORT.get(), ModBlocks.ENERGY_INPUT_PORT.get(), ModBlocks.FLUID_INPUT_PORT.get(),
                ModBlocks.FLUID_OUTPUT_PORT.get(), gasPort("input"), gasPort("output"), ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.ASSEMBLER_CONTROLLER.get(), ModBlocks.FIREBOX.get());
        BlockPos first = ground.offset(-row.size() + 1, 1, 0);
        for (int i = 0; i < row.size(); i++) {
            level.setBlock(first.offset(2 * i, 0, 0), facingSouth(row.get(i)), Block.UPDATE_CLIENTS);
        }
        Vec3 middle = Vec3.atCenterOf(ground.above());
        List<Shot> shots = new ArrayList<>();
        for (boolean night : new boolean[]{false, true}) {
            String when = night ? "night" : "day";
            long time = night ? MIDNIGHT : NOON;
            shots.add(shot("ports_far_" + when, middle.add(0, EYE - 0.5, 10), middle, time));
            for (int i = 0; i < row.size(); i++) {
                Vec3 block = Vec3.atCenterOf(first.offset(2 * i, 0, 0));
                shots.add(shot("ports_near_" + when + "_" + name(row.get(i)), block.add(1.1, EYE - 0.5, 2.1), block, time));
            }
        }
        for (Block controller : List.of(ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.ASSEMBLER_CONTROLLER.get())) {
            Vec3 block = Vec3.atCenterOf(first.offset(2 * row.indexOf(controller), 0, 0));
            shots.add(new Shot("ports_window_" + name(controller), block.add(0.4, 0.4, 1.6), block, Optional.empty(), server -> true, at(NOON), false, WINDOW_FRAMES));
        }
        for (Block block : row) {
            shots.add(new Shot("ports_hand_" + name(block), middle.add(0, EYE - 0.5, 24), middle.add(0, 1, 40), Optional.empty(), server -> true,
                    at(NOON).andThen(server -> player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block))), true));
        }
        return shots;
    }

    private static List<Shot> assembler(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos controller = ground.above();
        MachineModelsScene.assemblerDriven(level, player, controller, PortKind.ENERGY_INPUT);
        pipe(level, "basic_universal_cable", controller.offset(-3, 0, -1), Direction.WEST);
        pipe(level, "basic_mechanical_pipe", controller.offset(2, 0, -2), Direction.NORTH);
        pipe(level, "basic_mechanical_pipe", controller.offset(3, 0, -1), Direction.EAST);
        Vec3 floor = Vec3.atBottomCenterOf(controller);
        Predicate<MinecraftServer> working = server -> ((MultiblockMachineBlockEntity) level.getBlockEntity(controller)).working();
        Consumer<MinecraftServer> run = server -> {
            MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) level.getBlockEntity(controller);
            machine.energy().setEnergy(machine.energy().getMaxEnergyStored());
            MachineModelsScene.assemble(machine);
        };
        return List.of(
                new Shot("ports_assembler_energy", floor.add(-5, EYE, 2), floor.add(-2, 0.6, -1), Optional.empty(), working, at(NOON).andThen(run), false),
                new Shot("ports_assembler_fluid", floor.add(5, EYE, -4), floor.add(2, 0.6, -1), Optional.empty(), working, at(NOON), false),
                new Shot("ports_assembler_energy_night", floor.add(-5, EYE, 2), floor.add(-2, 0.6, -1), Optional.empty(), working, at(MIDNIGHT), false),
                new Shot("ports_assembler_far", floor.add(-5, EYE, 9), floor.add(0, 1, 0), Optional.empty(), working, at(NOON), false));
    }

    private static List<Shot> settlingTank(ServerLevel level, ServerPlayer player, BlockPos ground) {
        MachineModelsScene.pave(level, ground);
        SceneBuilder.settlingTank(level, player, ground, Map.of(
                new BlockPos(1, 3, -2), gasPort("input").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH),
                new BlockPos(-2, 3, 1), gasPort("output").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST)));
        pipe(level, "basic_mechanical_pipe", ground.offset(0, 3, -3), Direction.NORTH);
        pipe(level, "basic_mechanical_pipe", ground.offset(-3, 3, 0), Direction.WEST);
        pipe(level, "basic_pressurized_tube", ground.offset(1, 3, -3), Direction.NORTH);
        pipe(level, "basic_pressurized_tube", ground.offset(-3, 3, 1), Direction.WEST);
        Vec3 in = Vec3.atCenterOf(ground.offset(0, 3, -2));
        Vec3 out = Vec3.atCenterOf(ground.offset(-2, 3, 0));
        return List.of(
                shot("ports_tank_input", in.add(2.2, 0.8, -3), in, NOON),
                shot("ports_tank_output", out.add(-3, 0.8, 2.2), out, NOON),
                shot("ports_tank_corner_far", Vec3.atCenterOf(ground.offset(-8, 2, -8)), Vec3.atCenterOf(ground.offset(0, 2, 0)), NOON),
                shot("ports_tank_corner_night", Vec3.atCenterOf(ground.offset(-8, 2, -8)), Vec3.atCenterOf(ground.offset(0, 2, 0)), MIDNIGHT));
    }

    /** Three lengths of a Mekanism pipe or cable leading away from a port. */
    private static void pipe(ServerLevel level, String id, BlockPos from, Direction away) {
        Block pipe = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("mekanism", id))
                .orElseThrow(() -> new IllegalStateException("The ports scene needs Mekanism's " + id));
        for (int i = 0; i < 3; i++) {
            level.setBlock(from.relative(away, i), pipe.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static Block gasPort(String direction) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "gas_" + direction + "_port"))
                .orElseThrow(() -> new IllegalStateException("The ports scene needs Mekanism"));
    }

    private static BlockState facingSouth(Block block) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, Direction.SOUTH)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
    }

    private static String name(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    private static Consumer<MinecraftServer> at(long time) {
        return server -> server.overworld().setDayTime(time);
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, long time) {
        return new Shot(name, eye, target, Optional.empty(), server -> true, at(time), false);
    }
}
