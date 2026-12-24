package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.util.StringRepresentable;

/**
 * What a block of the site is. The rocket's renderer draws the whole site, so these blocks draw nothing in the world;
 * the look's vanilla model ({@code models/block/space_elevator_part/<look>.json}) only gives the break particles.
 */
public enum PartLook implements StringRepresentable {
    /** The block above the controller. */
    CONSOLE,
    IRON,
    SMOOTH_STONE,
    /** The rocket itself: a wall while it stands on its pad, nothing while it is away. */
    HULL,
    /** Something goes in here: a quay port, the module's, or an installation's. */
    PORT;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
