package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.create.KineticInputPortBlock;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Casings joined in every shape (wall, hole, corner, L, single) with a port set in them, then the same view timed over
 * a field of casing blocks and over the same field in vanilla stone, to price the block models.
 */
final class HandBlocksScene {
    private static final int FIELD = 12;
    private static final int FIELD_STEP = 4;
    private static final int FIELD_APART = 160;

    private HandBlocksScene() {
    }

    static List<Shot> build(ServerLevel level, BlockPos origin) {
        Block casing = ModBlocks.MACHINE_CASING.get();
        Block port = ModBlocks.ITEM_INPUT_PORT.get();
        BlockPos wall = origin;
        cube(level, wall, casing, port);
        set(level, wall.offset(5, 0, 0), casing);
        for (BlockPos arm : List.of(new BlockPos(7, 0, 0), new BlockPos(8, 0, 0), new BlockPos(7, 1, 0))) {
            set(level, wall.offset(arm), casing);
        }
        for (int i = 0; i < 3; i++) {
            set(level, wall.offset(-2, i, 0), casing);
        }

        List<Shot> shots = new ArrayList<>();
        BlockPos bench = origin.offset(0, 0, -FIELD_APART);
        List<Block> set = List.of(casing, port, ModBlocks.ITEM_OUTPUT_PORT.get(), ModBlocks.FLUID_INPUT_PORT.get(), ModBlocks.FLUID_OUTPUT_PORT.get(),
                ModBlocks.ENERGY_INPUT_PORT.get(), ModBlocks.FIREBOX.get(), ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.ASSEMBLER_CONTROLLER.get());
        for (int i = 0; i < set.size(); i++) {
            onStone(level, bench.offset(2 * (i % 5), i / 5 * 2, i / 5 * 3), set.get(i));
        }
        BlockPos gear = bench.offset(8, 3, 3);
        Vec3 benchCentre = Vec3.atCenterOf(bench.offset(4, 2, 1));
        BlockPos turning = bench.offset(40, 1, 0);
        boolean withCreate = motorised(level, gear) && motorised(level, turning);
        if (withCreate) {
            shots.add(frames("hand_blocks_gear", Vec3.atCenterOf(turning), 40));
        }
        shots.add(shot("hand_blocks_set", benchCentre.add(-2, 2, -6), benchCentre));
        Vec3 middle = Vec3.atCenterOf(wall.offset(2, 1, 0));
        shots.add(shot("hand_blocks_front", middle.add(1, 1.2, -8), middle));
        shots.add(shot("hand_blocks_close", Vec3.atCenterOf(wall).add(-1.5, 2.2, -3.5), Vec3.atCenterOf(wall.offset(1, 1, 0))));
        shots.add(shot("hand_blocks_top", middle.add(-3, 6, -4), middle));
        shots.add(field(level, origin.offset(0, 0, FIELD_APART), casing, port, "hand_blocks_casings"));
        shots.add(field(level, origin.offset(FIELD_APART, 0, FIELD_APART), Blocks.STONE, Blocks.STONE, "hand_blocks_stone"));
        if (withCreate) {
            shots.add(row(level, origin.offset(-FIELD_APART, 0, FIELD_APART), false, "hand_blocks_gears_still"));
            shots.add(row(level, origin.offset(-FIELD_APART, 0, 0), true, "hand_blocks_gears_turning"));
        }
        return shots;
    }

    private static Shot frames(String name, Vec3 block, int count) {
        return new Shot(name, block.add(-0.9, 0.8, -1.7), block, Optional.empty(), server -> true, server -> {
        }, false, count);
    }

    private static void onStone(ServerLevel level, BlockPos pos, Block block) {
        set(level, pos, Blocks.SMOOTH_STONE);
        set(level, pos.above(), block);
    }

    /** The rotation port with a Create motor behind it; false without Create. */
    private static boolean motorised(ServerLevel level, BlockPos pos) {
        return motorised(level, pos, Direction.NORTH, Direction.SOUTH);
    }

    /** The rotation port facing {@code front} with a Create motor on its {@code motorSide}; false without Create. */
    static boolean motorised(ServerLevel level, BlockPos pos, Direction front, Direction motorSide) {
        Optional<Block> port = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "kinetic_input_port"));
        Optional<Block> motor = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("create", "creative_motor"));
        if (port.isEmpty() || motor.isEmpty()) {
            return false;
        }
        level.setBlock(pos, KineticInputPortBlock.withFront(port.get().defaultBlockState(), front), Block.UPDATE_ALL);
        level.setBlock(pos.relative(motorSide), motor.get().defaultBlockState().setValue(BlockStateProperties.FACING, motorSide.getOpposite()), Block.UPDATE_ALL);
        return true;
    }

    /** As many rotation ports as the casing field has cubes, all turning or all without a motor. */
    private static Shot row(ServerLevel level, BlockPos corner, boolean turning, String name) {
        for (int x = 0; x < FIELD; x++) {
            for (int z = 0; z < FIELD; z++) {
                BlockPos pos = corner.offset(x * FIELD_STEP, 0, z * FIELD_STEP);
                motorised(level, pos);
                if (!turning) {
                    set(level, pos.south(), Blocks.STONE);
                }
            }
        }
        double side = FIELD * FIELD_STEP;
        Vec3 centre = Vec3.atCenterOf(corner).add(side / 2, 0, side / 2);
        return shot(name + Shot.FPS_SUFFIX, centre.add(0, 16, -side * 0.75), centre);
    }

    private static Shot field(ServerLevel level, BlockPos corner, Block casing, Block port, String name) {
        for (int x = 0; x < FIELD; x++) {
            for (int z = 0; z < FIELD; z++) {
                cube(level, corner.offset(x * FIELD_STEP, 0, z * FIELD_STEP), casing, port);
            }
        }
        double side = FIELD * FIELD_STEP;
        Vec3 centre = Vec3.atCenterOf(corner).add(side / 2, 0, side / 2);
        return shot(name + Shot.FPS_SUFFIX, centre.add(0, 16, -side * 0.75), centre);
    }

    private static void cube(ServerLevel level, BlockPos corner, Block casing, Block port) {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(2, 2, 2))) {
            set(level, pos, casing);
        }
        set(level, corner.offset(1, 1, 0), port);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target) {
        return new Shot(name, eye, target, Optional.empty(), server -> true);
    }
}
