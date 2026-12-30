package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import appeng.parts.automation.FluidPlacementStrategy;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.UUID;

/** The formation plane follows the claim rule for machines ({@link MachineClaims}). {@code side} points back at the plane. */
@Mixin(FluidPlacementStrategy.class)
abstract class FluidPlacementMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Shadow
    @Final
    private BlockPos pos;

    @Shadow
    @Final
    private Direction side;

    @Shadow
    @Final
    private UUID owningPlayerId;

    @WrapMethod(method = "placeInWorld")
    private long arffornia$staysOutOfClaims(AEKey what, long amount, Actionable type, boolean asEntity, Operation<Long> original) {
        return MachineClaims.mayReach(level, GlobalPos.of(level.dimension(), pos.relative(side)), owningPlayerId, pos, pos)
                ? original.call(what, amount, type, asEntity) : 0L;
    }
}
