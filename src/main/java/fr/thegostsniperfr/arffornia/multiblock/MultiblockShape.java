package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;

/**
 * Decides which blocks around a trigger make up a structure. {@link TemplateShape} is a fixed template; structures whose
 * size varies (a ring of pylons, several units sharing a tank) implement this interface with their own search, and
 * formation, ports and disassembly work unchanged because they only use the {@link Formation}. {@link CuboidShape} is
 * one: a box whose size and ports follow rules.
 */
public interface MultiblockShape {
    /** The structure around {@code trigger} when it is complete, in any orientation. */
    Optional<Formation> match(BlockGetter level, BlockPos trigger);

    /**
     * The blocks still missing or wrong around {@code trigger}, with the front facing {@code preferredFacing} unless
     * the shape lets the blocks already built decide it ({@link CuboidShape}). Positions are absolute and states oriented.
     */
    List<BlockPlacement> missing(BlockGetter level, BlockPos trigger, Direction preferredFacing);

    /** The side the plan opens the port at {@code pos} of a structure it matched; empty when it expects no port there. */
    default Optional<Direction> mouth(Formation formation, BlockPos pos) {
        return Optional.empty();
    }

    /** Why the structure does not form, for the player, when the count of missing blocks does not say it. */
    default Optional<Component> problem(BlockGetter level, BlockPos trigger, Component machine) {
        return Optional.empty();
    }

    /** What else the structure accepts for a block of its plan standing {@code aboveTrigger} blocks above the trigger. */
    default PartChoice choice(BlockState expected, int aboveTrigger) {
        return PartChoice.FIXED;
    }

    /** How the size may vary, for the player; empty for a fixed structure. */
    default Optional<Component> sizes() {
        return Optional.empty();
    }
}
