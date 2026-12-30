package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.ClockworkContraption;
import com.simibubi.create.content.contraptions.bearing.StabilizedContraption;
import com.simibubi.create.content.contraptions.elevator.ElevatorContraption;
import com.simibubi.create.content.contraptions.gantry.GantryContraption;
import com.simibubi.create.content.contraptions.mounted.MountedContraption;
import com.simibubi.create.content.contraptions.piston.PistonContraption;
import com.simibubi.create.content.contraptions.pulley.PulleyContraption;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every kind of contraption is assembled from the position of its machine: remembered for the claim rule. */
@Mixin({BearingContraption.class, ClockworkContraption.class, StabilizedContraption.class, ElevatorContraption.class, GantryContraption.class,
        MountedContraption.class, PistonContraption.class, PulleyContraption.class, CarriageContraption.class})
abstract class ContraptionAssemblyMixin {
    @Inject(method = "assemble", at = @At("HEAD"))
    private void arffornia$rememberOrigin(Level level, BlockPos machine, CallbackInfoReturnable<Boolean> cir) {
        ((MachineOrigin) this).arffornia$setOrigin(GlobalPos.of(level.dimension(), machine));
    }
}
