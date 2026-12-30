package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.fluids.OpenEndedPipe;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** The open end of a pipe follows the claim rule for machines ({@link MachineClaims}). */
@Mixin(OpenEndedPipe.class)
abstract class OpenEndedPipeMixin {
    @Shadow
    private Level world;

    @Shadow
    private BlockPos pos;

    @Shadow
    private BlockPos outputPos;

    @WrapMethod(method = "removeFluidFromSpace")
    private FluidStack arffornia$drainsOutsideClaims(boolean simulate, Operation<FluidStack> original) {
        return arffornia$mayReach() ? original.call(simulate) : FluidStack.EMPTY;
    }

    @WrapMethod(method = "provideFluidToSpace")
    private boolean arffornia$poursOutsideClaims(FluidStack fluid, boolean simulate, Operation<Boolean> original) {
        return arffornia$mayReach() && original.call(fluid, simulate);
    }

    @Unique
    private boolean arffornia$mayReach() {
        return world == null || MachineClaims.mayReach(world, pos, outputPos);
    }
}
