package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the parts of each build phase stand, in local coordinates: {@code x} across the front (-5..5), {@code y} up
 * (0..31), {@code z} away from the front (0..10). The controller is at the origin, in the middle of the front row, and
 * faces the player who placed it; the console block sits above it. This is the vanilla-block placeholder: once the
 * GeckoLib model is picked, the cells stay (they give the collision) and only their look changes.
 */
public final class ElevatorLayout {
    public static final int HALF_WIDTH = 5;
    public static final int DEPTH = 11;
    public static final int HEIGHT = 32;
    /** The centre of the footprint, where the tether rises. */
    public static final int CENTRE_Z = 5;

    public record Cell(BlockPos local, PartLook look) {
    }

    private static final int LEG = 3;
    private static final int LEG_TOP = 24;
    private static final int[] BANDS = {8, 15, 22};
    private static final List<List<Cell>> PHASES = List.of(List.of(), foundation(), tower(), crown());

    private ElevatorLayout() {
    }

    /** The cells {@code phase} adds; empty for the kit. */
    public static List<Cell> cells(int phase) {
        return PHASES.get(phase);
    }

    /** Every cell of the finished Elevator, phase by phase. */
    public static List<Cell> all() {
        List<Cell> cells = new ArrayList<>();
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            cells.addAll(cells(phase));
        }
        return cells;
    }

    /** The block above the controller, placed with it. */
    public static BlockPos consoleLocal() {
        return new BlockPos(0, 1, 0);
    }

    public static BlockPos toWorld(BlockPos controller, Direction facing, BlockPos local) {
        Direction back = facing.getOpposite();
        Direction right = facing.getClockWise();
        return controller.relative(right, local.getX()).above(local.getY()).relative(back, local.getZ());
    }

    public static BlockPos toLocal(BlockPos controller, Direction facing, BlockPos world) {
        BlockPos d = world.subtract(controller);
        Direction back = facing.getOpposite();
        Direction right = facing.getClockWise();
        int x = d.getX() * right.getStepX() + d.getZ() * right.getStepZ();
        int z = d.getX() * back.getStepX() + d.getZ() * back.getStepZ();
        return new BlockPos(x, d.getY(), z);
    }

    /** What a block entity renderer drawing the whole Elevator from its controller must return as its render box. */
    public static AABB renderBox(BlockPos controller, Direction facing) {
        return AABB.of(footprint(controller, facing)).inflate(1);
    }

    /** The world box the finished Elevator of {@code controller} takes. */
    public static BoundingBox footprint(BlockPos controller, Direction facing) {
        return BoundingBox.fromCorners(toWorld(controller, facing, new BlockPos(-HALF_WIDTH, 0, 0)),
                toWorld(controller, facing, new BlockPos(HALF_WIDTH, HEIGHT - 1, DEPTH - 1)));
    }

    public static boolean inFootprint(BlockPos local) {
        return Math.abs(local.getX()) <= HALF_WIDTH && local.getZ() >= 0 && local.getZ() < DEPTH
                && local.getY() >= 0 && local.getY() < HEIGHT;
    }

    private static List<Cell> foundation() {
        List<Cell> cells = new ArrayList<>();
        for (int x = -HALF_WIDTH; x <= HALF_WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                if (x != 0 || z != 0) {
                    cells.add(cell(x, 0, z, PartLook.STONE_BRICKS));
                }
                boolean edge = Math.abs(x) == HALF_WIDTH || z == 0 || z == DEPTH - 1;
                boolean gate = z == 0 && Math.abs(x) <= 1;
                if (edge && !gate) {
                    boolean corner = Math.abs(x) == HALF_WIDTH && (z == 0 || z == DEPTH - 1);
                    cells.add(cell(x, 1, z, corner ? PartLook.IRON : PartLook.STONE_BRICKS));
                }
            }
        }
        for (int x : new int[]{-1, 1}) {
            for (int z : new int[]{CENTRE_Z - 1, CENTRE_Z + 1}) {
                cells.add(cell(x, 1, z, PartLook.IRON));
            }
        }
        return List.copyOf(cells);
    }

    private static List<Cell> tower() {
        List<Cell> cells = new ArrayList<>();
        for (int x : new int[]{-LEG, LEG}) {
            for (int z : new int[]{CENTRE_Z - LEG, CENTRE_Z + LEG}) {
                for (int y = 1; y <= LEG_TOP; y++) {
                    boolean joint = y == LEG_TOP || isBand(y);
                    cells.add(cell(x, y, z, joint ? PartLook.IRON : PartLook.STONE_BRICKS));
                }
            }
        }
        for (int y : BANDS) {
            for (BlockPos ring : ring(LEG)) {
                if (Math.abs(ring.getX()) != LEG || Math.abs(ring.getZ() - CENTRE_Z) != LEG) {
                    cells.add(cell(ring.getX(), y, ring.getZ(), PartLook.COPPER));
                }
            }
        }
        for (int y = 1; y <= 29; y++) {
            cells.add(cell(0, y, CENTRE_Z, PartLook.CHAIN));
        }
        return List.copyOf(cells);
    }

    private static List<Cell> crown() {
        List<Cell> cells = new ArrayList<>();
        for (BlockPos ring : ring(LEG)) {
            cells.add(cell(ring.getX(), 25, ring.getZ(), PartLook.SMOOTH_STONE));
        }
        for (BlockPos ring : ring(LEG + 1)) {
            boolean corner = Math.abs(ring.getX()) == LEG + 1 && Math.abs(ring.getZ() - CENTRE_Z) == LEG + 1;
            cells.add(cell(ring.getX(), 26, ring.getZ(), corner ? PartLook.IRON : PartLook.GLASS));
            cells.add(cell(ring.getX(), 27, ring.getZ(), PartLook.SMOOTH_STONE));
            if (corner) {
                cells.add(cell(ring.getX(), 28, ring.getZ(), PartLook.IRON));
            }
        }
        cells.add(cell(0, 30, CENTRE_Z, PartLook.REDSTONE));
        cells.add(cell(0, 31, CENTRE_Z, PartLook.ROD));
        return List.copyOf(cells);
    }

    private static boolean isBand(int y) {
        for (int band : BANDS) {
            if (band == y) {
                return true;
            }
        }
        return false;
    }

    /** The square ring {@code radius} out from the tether, at y 0. */
    private static List<BlockPos> ring(int radius) {
        List<BlockPos> ring = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int z = CENTRE_Z - radius; z <= CENTRE_Z + radius; z++) {
                if (Math.abs(x) == radius || Math.abs(z - CENTRE_Z) == radius) {
                    ring.add(new BlockPos(x, 0, z));
                }
            }
        }
        return ring;
    }

    private static Cell cell(int x, int y, int z, PartLook look) {
        return new Cell(new BlockPos(x, y, z), look);
    }
}
