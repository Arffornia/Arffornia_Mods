package fr.thegostsniperfr.arffornia.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

@Mixin(ItemEntity.class)
public interface ItemEntityAccessor {
    /** {@code getOwner} finds the thrower only while they are in the same level. */
    @Nullable
    @Accessor("thrower")
    UUID arffornia$thrower();
}
