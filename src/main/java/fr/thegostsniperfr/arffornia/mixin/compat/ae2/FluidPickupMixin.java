package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.api.behaviors.PickupSink;
import appeng.api.behaviors.PickupStrategy;
import appeng.api.networking.energy.IEnergySource;
import appeng.parts.automation.FluidPickupStrategy;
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

/** The annihilation plane follows the claim rule for machines ({@link MachineClaims}). {@code side} points back at the plane. */
@Mixin(FluidPickupStrategy.class)
abstract class FluidPickupMixin {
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

    @WrapMethod(method = "tryPickup")
    private PickupStrategy.Result arffornia$staysOutOfClaims(IEnergySource energy, PickupSink sink, Operation<PickupStrategy.Result> original) {
        return MachineClaims.mayReach(level, GlobalPos.of(level.dimension(), pos.relative(side)), owningPlayerId, pos, pos) ? original.call(energy, sink) : PickupStrategy.Result.CANT_PICKUP;
    }
}
