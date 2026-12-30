package fr.thegostsniperfr.arffornia.mixin.compat.mekanism;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import mekanism.common.tile.machine.TileEntityElectricPump;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import org.spongepowered.asm.mixin.Mixin;

/** The electric pump follows the claim rule for machines ({@link MachineClaims}). */
@Mixin(TileEntityElectricPump.class)
abstract class ElectricPumpMixin {
    @WrapMethod(method = "suck(Lnet/minecraft/core/BlockPos;ZZ)Z")
    private boolean arffornia$staysOutOfClaims(BlockPos pos, boolean hasFilter, boolean addRecurring, Operation<Boolean> original) {
        TileEntityElectricPump pump = (TileEntityElectricPump) (Object) this;
        return MachineClaims.mayReach(pump.getLevel(), GlobalPos.of(pump.getLevel().dimension(), pump.getBlockPos()), pump.getOwnerUUID(), pos, pos)
                && original.call(pos, hasFilter, addRecurring);
    }
}
