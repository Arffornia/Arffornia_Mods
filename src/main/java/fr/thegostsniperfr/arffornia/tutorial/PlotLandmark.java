package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The finished Space Elevator on its own islet behind a tutorial plot. The plot has no room for the rocket,
 * so the console the player places there stays alone: this is what theirs becomes at home. It stands outside the plot's
 * box, out of reach and never cleared, and serves no progression.
 */
final class PlotLandmark {
    private static final int ISLET_EDGE = 2;
    private static final int ISLET_DEPTH = 3;

    private PlotLandmark() {
    }

    static void build(ServerLevel level, BlockPos controller) {
        if (level.getBlockEntity(controller) instanceof SpaceElevatorBlockEntity standing && standing.isPowered()) {
            return;
        }
        islet(level, controller);
        BlockState console = ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, Direction.SOUTH);
        level.setBlock(controller, console, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(controller.above(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (level.getBlockEntity(controller) instanceof SpaceElevatorBlockEntity elevator) {
            elevator.assumeBuilt(ElevatorPhases.LAST);
        }
    }

    /** Plays the tower's launch for the players around it; false while its rocket is still out. */
    static boolean launch(ServerLevel level, BlockPos controller) {
        if (!(level.getBlockEntity(controller) instanceof SpaceElevatorBlockEntity elevator)) {
            return false;
        }
        boolean leaves = elevator.pad().launch(RocketShow.Size.ORDINARY, level.getGameTime()) >= 0;
        elevator.flightChanged();
        return leaves;
    }

    /** The walking level of the islet, a square around the site. */
    static BoundingBox isletBox(BlockPos controller) {
        BoundingBox site = ElevatorLayout.footprint(controller, Direction.SOUTH, 0);
        BlockPos centre = new BlockPos((site.minX() + site.maxX()) / 2, controller.getY(), (site.minZ() + site.maxZ()) / 2);
        int half = Math.max(site.getXSpan(), site.getZSpan()) / 2 + ISLET_EDGE;
        return BoundingBox.fromCorners(centre.offset(-half, 0, -half), centre.offset(half, 0, half));
    }

    private static void islet(ServerLevel level, BlockPos controller) {
        BoundingBox box = isletBox(controller);
        BlockPos centre = box.getCenter();
        int half = box.getXSpan() / 2;
        for (int layer = 1; layer <= ISLET_DEPTH; layer++) {
            int reach = half - 2 * (layer - 1);
            Block block = layer == 1 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE;
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    if (Math.abs(x) + Math.abs(z) <= 2 * reach - 3) {
                        level.setBlock(centre.offset(x, -layer, z), block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
    }
}
