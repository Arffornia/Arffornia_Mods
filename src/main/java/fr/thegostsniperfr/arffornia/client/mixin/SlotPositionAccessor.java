package fr.thegostsniperfr.arffornia.client.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Moves a slot of a client menu: an open-machine screen places the machine's slots beside the parts they feed. Only the
 * client copy moves; the server never reads slot positions.
 */
@Mixin(Slot.class)
public interface SlotPositionAccessor {
    @Mutable
    @Accessor("x")
    void arffornia$setX(int x);

    @Mutable
    @Accessor("y")
    void arffornia$setY(int y);
}
