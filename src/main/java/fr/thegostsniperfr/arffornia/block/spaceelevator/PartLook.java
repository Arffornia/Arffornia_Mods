package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.util.StringRepresentable;

/**
 * How a Space Elevator part block is drawn. Until the GeckoLib model exists, every look is a vanilla block model
 * ({@code models/block/space_elevator_part/<look>.json}), so the placeholder tower is baked with the chunk and seen
 * as far as the render distance. {@code console} is the block above the controller, drawn by the controller's model.
 */
public enum PartLook implements StringRepresentable {
    CONSOLE,
    STONE_BRICKS,
    IRON,
    COPPER,
    SMOOTH_STONE,
    GLASS,
    CHAIN,
    REDSTONE,
    ROD,
    /** An item port of the model: the capsule port feeds the storage. */
    PORT;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** A thin column (chain, lightning rod) rather than a full cube. */
    public boolean isThin() {
        return this == CHAIN || this == ROD;
    }
}
