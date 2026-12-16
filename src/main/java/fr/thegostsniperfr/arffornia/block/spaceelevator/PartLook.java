package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.util.StringRepresentable;

/**
 * The material of a Space Elevator part block. The tower is drawn by the controller's GeckoLib model
 * ({@code client/multiblock/SpaceElevatorRenderer}), so part blocks draw nothing in the world; the look's vanilla model
 * ({@code models/block/space_elevator_part/<look>.json}) still draws the placement ghost and the break particles.
 * {@code console} is the block above the controller, drawn by the controller's model.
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
