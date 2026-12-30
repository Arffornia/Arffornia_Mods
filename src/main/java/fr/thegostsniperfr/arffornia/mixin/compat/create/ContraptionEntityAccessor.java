package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.StructureTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContraptionEntity.class)
public interface ContraptionEntityAccessor {
    @Invoker("makeStructureTransform")
    StructureTransform arffornia$landingPlace();
}
