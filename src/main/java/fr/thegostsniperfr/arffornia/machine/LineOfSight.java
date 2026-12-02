package fr.thegostsniperfr.arffornia.machine;

import net.minecraft.core.BlockPos;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The cells strictly between two block positions, stepped along their longest axis (spec 022: heliostat mirrors and
 * accelerator segments). A cell in an unloaded chunk is never read: the walk stops there and reports it.
 */
public final class LineOfSight {
    public enum Stop { CLEAR, UNLOADED, BLOCKED }

    /** Where the walk stopped, at which cell, and how many cells were read before stopping. */
    public record Walk(Stop stop, BlockPos at, int reads) {
    }

    /** Decides, for one loaded cell, whether the line goes through it. */
    @FunctionalInterface
    public interface CellTest {
        boolean passes(BlockPos cell);
    }

    private LineOfSight() {
    }

    /** How many cells lie strictly between {@code from} and {@code to}. */
    public static int cellsBetween(BlockPos from, BlockPos to) {
        return Math.max(0, steps(from, to) - 1);
    }

    public static Walk walk(BlockPos from, BlockPos to, Predicate<BlockPos> loaded, CellTest passes) {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();
        int steps = steps(from, to);
        int reads = 0;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int step = 1; step < steps; step++) {
            double t = (double) step / steps;
            cell.set(from.getX() + Math.round(dx * t), from.getY() + Math.round(dy * t), from.getZ() + Math.round(dz * t));
            if (!loaded.test(cell)) {
                return new Walk(Stop.UNLOADED, cell.immutable(), reads);
            }
            reads++;
            if (!passes.passes(cell)) {
                return new Walk(Stop.BLOCKED, cell.immutable(), reads);
            }
        }
        return new Walk(Stop.CLEAR, to, reads);
    }

    /** Calls {@code visitor} with every cell strictly between {@code from} and {@code to}, without reading the world. */
    public static void forEachCell(BlockPos from, BlockPos to, Consumer<BlockPos> visitor) {
        walk(from, to, cell -> true, cell -> {
            visitor.accept(cell.immutable());
            return true;
        });
    }

    private static int steps(BlockPos from, BlockPos to) {
        return Math.max(Math.abs(to.getX() - from.getX()), Math.max(Math.abs(to.getY() - from.getY()), Math.abs(to.getZ() - from.getZ())));
    }
}
