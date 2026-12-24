package fr.thegostsniperfr.arffornia.machine.accelerator;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * A lost beam (spec 022): it leaves the ring along one line, travels at most {@code range} blocks ({@link #CODE_CAP} at
 * most) and stops at the first block in its way. No beam ever breaks a block; at most it hurts a player who stands in it,
 * never a mob (owner decision 2026-12-24, spec 037 L1). It never reads or loads an unloaded chunk. Blocks without
 * collision, like the beam's own line rules, let it through.
 */
public final class BeamLoss {
    public static final int CODE_CAP = 16;
    public static final float DAMAGE = 6.0F;

    public enum End { STOPPED, DISSIPATED, UNLOADED }

    /** How the beam ended, where, and how many cells it crossed. */
    public record Outcome(End end, @Nullable BlockPos at, int cells) {
    }

    private BeamLoss() {
    }

    /** Fires a beam from {@code from} in the direction of {@code toward}. */
    public static Outcome fire(ServerLevel level, BlockPos from, BlockPos toward, int range) {
        int reach = Math.clamp(range, 0, CODE_CAP);
        int dx = toward.getX() - from.getX();
        int dy = toward.getY() - from.getY();
        int dz = toward.getZ() - from.getZ();
        int steps = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        if (steps == 0) {
            return new Outcome(End.DISSIPATED, null, 0);
        }
        for (int k = 1; k <= reach; k++) {
            BlockPos cell = cell(from, toward, k);
            if (!level.isLoaded(cell)) {
                return new Outcome(End.UNLOADED, cell, k - 1);
            }
            for (Player player : level.getEntitiesOfClass(Player.class, new AABB(cell))) {
                player.hurt(level.damageSources().magic(), DAMAGE);
            }
            BlockState state = level.getBlockState(cell);
            if (!state.getCollisionShape(level, cell).isEmpty()) {
                return new Outcome(End.STOPPED, cell, k);
            }
        }
        return new Outcome(End.DISSIPATED, null, reach);
    }

    /** The {@code k}-th cell of the line from {@code from} toward {@code toward}, the one the beam crosses at step {@code k}. */
    public static BlockPos cell(BlockPos from, BlockPos toward, int k) {
        int dx = toward.getX() - from.getX();
        int dy = toward.getY() - from.getY();
        int dz = toward.getZ() - from.getZ();
        int steps = Math.max(1, Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))));
        return from.offset((int) Math.round((double) dx * k / steps), (int) Math.round((double) dy * k / steps),
                (int) Math.round((double) dz * k / steps));
    }
}
