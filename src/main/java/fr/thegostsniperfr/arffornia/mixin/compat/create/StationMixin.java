package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import fr.thegostsniperfr.arffornia.compat.create.MachineOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The station is the machine of a train, when it builds it and when it takes it apart. */
@Mixin(StationBlockEntity.class)
abstract class StationMixin {
    @WrapOperation(method = "assemble", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/CarriageContraption;assemble(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean arffornia$rememberOrigin(CarriageContraption carriage, Level level, BlockPos bogey, Operation<Boolean> original) {
        ((MachineOrigin) carriage).arffornia$setOrigin(arffornia$position(level));
        return original.call(carriage, level, bogey);
    }

    /** Where its blocks may not all land, the train stays whole, as when Create cannot take it apart. */
    @WrapOperation(method = "tryDisassembleTrain", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;disassemble(Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean arffornia$landsOutsideClaims(Train train, Direction direction, BlockPos start, Operation<Boolean> original) {
        return arffornia$mayLand(train, direction, start) && original.call(train, direction, start);
    }

    /** Walks the carriages to the places {@link Train#disassemble} will give them. */
    @Unique
    private boolean arffornia$mayLand(Train train, Direction direction, BlockPos start) {
        boolean backwards = train.currentlyBackwards;
        int count = train.carriages.size();
        int offset = 1;
        for (int i = 0; i < count; i++) {
            Carriage carriage = train.carriages.get(backwards ? count - i - 1 : i);
            CarriageContraptionEntity entity = carriage.anyAvailableEntity();
            if (entity != null && entity.getContraption() instanceof MachineOrigin contraption) {
                Vec3 position = entity.position();
                entity.setPos(Vec3.atLowerCornerOf(start.relative(direction, backwards ? offset + carriage.bogeySpacing : offset)
                        .below(carriage.leadingBogey().isUpsideDown() ? 2 : 0)));
                StructureTransform place = ((ContraptionEntityAccessor) entity).arffornia$landingPlace();
                entity.setPos(position);
                contraption.arffornia$setLanding(arffornia$position(entity.level()));
                if (!contraption.arffornia$mayLand(entity.level(), place)) {
                    return false;
                }
            }
            offset += carriage.bogeySpacing;
            if (i < train.carriageSpacing.size()) {
                offset += train.carriageSpacing.get(backwards ? train.carriageSpacing.size() - i - 1 : i);
            }
        }
        return true;
    }

    @Unique
    private GlobalPos arffornia$position(Level level) {
        return GlobalPos.of(level.dimension(), ((BlockEntity) (Object) this).getBlockPos());
    }
}
