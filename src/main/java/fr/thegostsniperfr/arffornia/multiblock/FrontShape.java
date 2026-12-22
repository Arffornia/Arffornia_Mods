package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * The shape of a block whose front carries a mechanism: a cube half a texel short on that side. With a full cube, the game
 * would light the straight faces of the mechanism from inside the next block and draw them black. Light passes
 * through, so the block must be asked to stay solid for the rest: it carries torches and redstone on every side, conducts,
 * suffocates, and mobs walk around it. Only what vanilla reads from the collision shape differs, such as snow not settling.
 */
public final class FrontShape {
    private static final double GAP = 0.5;
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction front : Direction.values()) {
            SHAPES.put(front, Block.box(front == Direction.WEST ? GAP : 0, front == Direction.DOWN ? GAP : 0, front == Direction.NORTH ? GAP : 0,
                    front == Direction.EAST ? 16 - GAP : 16, front == Direction.UP ? 16 - GAP : 16, front == Direction.SOUTH ? 16 - GAP : 16));
        }
    }

    private FrontShape() {
    }

    public static BlockBehaviour.Properties solid(BlockBehaviour.Properties properties) {
        return properties.noOcclusion().isRedstoneConductor((state, level, pos) -> true).isSuffocating((state, level, pos) -> true)
                .isViewBlocking((state, level, pos) -> true);
    }

    public static VoxelShape of(Direction front) {
        return SHAPES.get(front);
    }
}
