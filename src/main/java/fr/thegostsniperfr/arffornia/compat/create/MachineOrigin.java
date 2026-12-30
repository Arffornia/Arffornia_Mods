package fr.thegostsniperfr.arffornia.compat.create;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;

/** Where the machine that moves a contraption stands. Create only keeps the contraption's anchor, which may be in the next chunk. */
public interface MachineOrigin {
    /** {@code level} stands in for contraptions saved before their origin was. */
    GlobalPos arffornia$origin(Level level);

    void arffornia$setOrigin(GlobalPos origin);
}
