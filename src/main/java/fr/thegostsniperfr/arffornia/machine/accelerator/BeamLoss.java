package fr.thegostsniperfr.arffornia.machine.accelerator;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * A lost beam (spec 022, D5 and D9): it leaves the ring along one line and travels at most {@code range} blocks
 * ({@link #CODE_CAP} at most). It breaks the first block in its way, keeping its drops, then stops: one block per
 * loss, no chain reaction. It never breaks an unbreakable block, an accelerator block, or a block whose break event is
 * cancelled for the ring's owner (claims); it stops there. It never reads or loads an unloaded chunk. Blocks without
 * collision, like the beam's own line rules, let it through. Living entities on its way are hurt.
 */
public final class BeamLoss {
    public static final int CODE_CAP = 16;
    public static final float DAMAGE = 6.0F;
    private static final UUID UNOWNED = UUID.nameUUIDFromBytes("arffornia:accelerator".getBytes(StandardCharsets.UTF_8));

    public enum End { BROKE, STOPPED, DISSIPATED, UNLOADED }

    /** How the beam ended, where, and how many cells it crossed. */
    public record Outcome(End end, @Nullable BlockPos at, int cells) {
    }

    private BeamLoss() {
    }

    /** Fires a beam from {@code from} in the direction of {@code toward}. */
    public static Outcome fire(ServerLevel level, BlockPos from, BlockPos toward, int range, @Nullable UUID owner) {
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
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(cell))) {
                entity.hurt(level.damageSources().magic(), DAMAGE);
            }
            BlockState state = level.getBlockState(cell);
            if (state.isAir() || state.getCollisionShape(level, cell).isEmpty()) {
                continue;
            }
            if (state.getDestroySpeed(level, cell) < 0 || isAcceleratorPart(level, cell, state)) {
                return new Outcome(End.STOPPED, cell, k);
            }
            GameProfile profile = new GameProfile(owner != null ? owner : UNOWNED, "[Arffornia Accelerator]");
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, cell, state, FakePlayerFactory.get(level, profile));
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                return new Outcome(End.STOPPED, cell, k);
            }
            level.destroyBlock(cell, true);
            return new Outcome(End.BROKE, cell, k);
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

    private static boolean isAcceleratorPart(ServerLevel level, BlockPos cell, BlockState state) {
        if (state.getBlock() instanceof PylonBlock || state.getBlock() instanceof InjectorBlock || state.getBlock() instanceof DetectorBlock) {
            return true;
        }
        return level.getBlockEntity(cell) instanceof MultiblockPartBlockEntity part
                && (part.machine() instanceof InjectorBlockEntity || part.machine() instanceof DetectorBlockEntity);
    }
}
