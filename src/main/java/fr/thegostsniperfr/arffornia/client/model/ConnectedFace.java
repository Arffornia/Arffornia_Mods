package fr.thegostsniperfr.arffornia.client.model;

import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;

import java.util.function.BooleanSupplier;

/**
 * Which of the five compact tiles each 8x8 quarter of a face shows, from the like blocks around it. A quarter only
 * depends on its two edge neighbours and the diagonal between them, so 5 tiles of 4 quarters cover every shape.
 */
final class ConnectedFace {
    static final int SINGLE = 0, VERTICAL = 1, HORIZONTAL = 2, INNER = 3, FULL = 4;
    static final int TILES = 5, QUARTERS = 4, KEYS = TILES * TILES * TILES * TILES;

    @FunctionalInterface
    interface At {
        boolean at(Vec3i offset);
    }

    private ConnectedFace() {
    }

    /**
     * The key of a face among its neighbours: a like block joins only while the same face of it is drawn, so a wall ends in
     * a frame where another block covers it. A face that is itself covered keeps key 0.
     */
    static int key(Direction face, At like, At covered) {
        return covered.at(Vec3i.ZERO) ? 0 : key(face, offset -> like.at(offset) && !covered.at(offset));
    }

    /** One base-5 digit per quarter: top left, top right, bottom left, bottom right as seen from outside. */
    static int key(Direction face, At joined) {
        Direction right = right(face);
        Direction down = down(face);
        boolean r = joined.at(right.getNormal());
        boolean l = joined.at(right.getOpposite().getNormal());
        boolean d = joined.at(down.getNormal());
        boolean u = joined.at(down.getOpposite().getNormal());
        int key = 0;
        for (int quarter = 0; quarter < QUARTERS; quarter++) {
            boolean onRight = (quarter & 1) == 1;
            boolean onBottom = quarter >= 2;
            boolean side = onRight ? r : l;
            boolean upright = onBottom ? d : u;
            key = key * TILES + tile(upright, side, () -> joined.at((onRight ? right : right.getOpposite()).getNormal()
                    .offset((onBottom ? down : down.getOpposite()).getNormal())));
        }
        return key;
    }

    static int tileOf(int key, int quarter) {
        for (int i = QUARTERS - 1; i > quarter; i--) {
            key /= TILES;
        }
        return key % TILES;
    }

    private static int tile(boolean upright, boolean side, BooleanSupplier diagonal) {
        if (upright && side) {
            return diagonal.getAsBoolean() ? FULL : INNER;
        }
        return upright ? VERTICAL : side ? HORIZONTAL : SINGLE;
    }

    /** Texture right and down of a face, in the default block model UV frame. */
    static Direction right(Direction face) {
        return switch (face) {
            case NORTH -> Direction.WEST;
            case SOUTH, UP, DOWN -> Direction.EAST;
            case WEST -> Direction.SOUTH;
            case EAST -> Direction.NORTH;
        };
    }

    static Direction down(Direction face) {
        return switch (face) {
            case UP -> Direction.SOUTH;
            case DOWN -> Direction.NORTH;
            default -> Direction.DOWN;
        };
    }
}
