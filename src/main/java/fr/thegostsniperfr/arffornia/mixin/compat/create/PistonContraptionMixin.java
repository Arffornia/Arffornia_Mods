package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.piston.PistonContraption;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A piston's poles join the contraption without the check its other blocks go through. */
@Mixin(PistonContraption.class)
abstract class PistonContraptionMixin {
    @Shadow
    protected int initialExtensionProgress;

    @ModifyReturnValue(method = "collectExtensions", at = @At("RETURN"))
    private boolean arffornia$staysOutOfClaims(boolean collected, Level level, BlockPos piston, Direction direction) {
        Contraption contraption = (Contraption) (Object) this;
        return collected && contraption.getBlocks().keySet().stream().map(local -> contraption.anchor.offset(local).relative(direction, initialExtensionProgress))
                .allMatch(pole -> MachineClaims.mayReach(level, ((MachineOrigin) contraption).arffornia$origin(level), pole));
    }
}
