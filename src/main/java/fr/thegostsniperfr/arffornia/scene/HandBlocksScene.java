package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
        BlockPos wall = origin.above();
        cube(level, wall, casing, port);
        set(level, wall.offset(5, 0, 0), casing);
        for (BlockPos arm : List.of(new BlockPos(7, 0, 0), new BlockPos(8, 0, 0), new BlockPos(7, 1, 0))) {
            set(level, wall.offset(arm), casing);
        }
        for (int i = 0; i < 3; i++) {
            set(level, wall.offset(-2, i, 0), casing);
        }

        List<Shot> shots = new ArrayList<>();
        Vec3 middle = Vec3.atCenterOf(wall.offset(2, 1, 0));
        shots.add(shot("hand_blocks_front", middle.add(1, 1.2, -8), middle));
        shots.add(shot("hand_blocks_close", Vec3.atCenterOf(wall).add(-1.5, 2.2, -3.5), Vec3.atCenterOf(wall.offset(1, 1, 0))));
        shots.add(shot("hand_blocks_top", middle.add(-3, 6, -4), middle));
        shots.add(field(level, origin.offset(0, 0, FIELD_APART), casing, port, "hand_blocks_casings"));
        shots.add(field(level, origin.offset(FIELD_APART, 0, FIELD_APART), Blocks.STONE, Blocks.STONE, "hand_blocks_stone"));
        return shots;
    }

    private static Shot field(ServerLevel level, BlockPos corner, Block casing, Block port, String name) {
        for (int x = 0; x < FIELD; x++) {
            for (int z = 0; z < FIELD; z++) {
                cube(level, corner.offset(x * FIELD_STEP, 1, z * FIELD_STEP), casing, port);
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
