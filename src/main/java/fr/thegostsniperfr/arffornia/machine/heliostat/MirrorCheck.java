package fr.thegostsniperfr.arffornia.machine.heliostat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;
import java.util.function.Predicate;

/**
 * Whether one mirror sends heat to its receiver (spec 022): loaded, within {@link #MAX_DISTANCE} blocks, still linked
 * to this receiver's field, open to the sky and with a clear line to the receiver. At most {@link #MAX_READS} block
 * reads; a position in an unloaded chunk is never read and makes the mirror not valid.
 */
public final class MirrorCheck {
    public static final int MAX_DISTANCE = 16;
    /** The mirror's block entity, its sky, and at most 15 cells between it and the receiver. */
    public static final int MAX_READS = 2 + MAX_DISTANCE - 1;

    public enum Result {
        VALID, UNLOADED, TOO_FAR, NOT_LINKED, NO_SKY, BLOCKED;

        public String translationKey() {
            return "chat.arffornia.heliostat.reason." + name().toLowerCase(Locale.ROOT);
        }
    }

    public record Outcome(Result result, int reads) {
    }

    private MirrorCheck() {
    }

    public static boolean withinReach(BlockPos receiver, BlockPos mirror) {
        return receiver.distSqr(mirror) <= MAX_DISTANCE * MAX_DISTANCE;
    }

    public static Outcome check(LevelReader level, Predicate<BlockPos> loaded, BlockPos receiver, long fieldId, BlockPos mirror) {
        if (!loaded.test(mirror)) {
            return new Outcome(Result.UNLOADED, 0);
        }
        if (!withinReach(receiver, mirror)) {
            return new Outcome(Result.TOO_FAR, 0);
        }
        int reads = 1;
        if (!(level.getBlockEntity(mirror) instanceof MirrorBlockEntity entity) || !entity.servesField(receiver, fieldId)) {
            return new Outcome(Result.NOT_LINKED, reads);
        }
        reads++;
        if (!level.canSeeSky(mirror.above())) {
            return new Outcome(Result.NO_SKY, reads);
        }
        int dx = receiver.getX() - mirror.getX();
        int dy = receiver.getY() - mirror.getY();
        int dz = receiver.getZ() - mirror.getZ();
        int steps = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int step = 1; step < steps; step++) {
            double t = (double) step / steps;
            cell.set(mirror.getX() + Math.round(dx * t), mirror.getY() + Math.round(dy * t), mirror.getZ() + Math.round(dz * t));
            if (!loaded.test(cell)) {
                return new Outcome(Result.UNLOADED, reads);
            }
            reads++;
            if (blocksLight(level.getBlockState(cell))) {
                return new Outcome(Result.BLOCKED, reads);
            }
        }
        return new Outcome(Result.VALID, reads);
    }

    /** Glass, leaves, other mirrors and anything else that lets light through do not block the beam. */
    private static boolean blocksLight(BlockState state) {
        return !state.isAir() && state.canOcclude();
    }
}
