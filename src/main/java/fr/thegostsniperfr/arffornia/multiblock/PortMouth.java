package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.machine.SideMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** A port block. Its mouth, the side drawn as an opening, is the one that works once its structure is formed. */
public interface PortMouth {
    /**
     * Works from every side. This is the default state only so that a port saved before ports had a mouth, whose state does
     * not name this property, keeps its pipes: a port placed from now on has it off.
     */
    BooleanProperty EVERY_SIDE = BooleanProperty.create("every_side");

    Direction mouth(BlockState state);

    /** The same port with its mouth on {@code side}, and nothing else open. */
    BlockState turned(BlockState state, Direction side);

    /** Turns the port at {@code pos} in the world. */
    default void turn(Level level, BlockPos pos, Direction side) {
        BlockState state = level.getBlockState(pos);
        level.setBlockAndUpdate(pos, turned(state, side));
    }

    /** Opens or closes another side of a port that stays its own block in a formed structure; empty for a side that nothing can reach. */
    default Optional<SideMode> cycleSide(Level level, BlockPos pos, Direction side) {
        return Optional.empty();
    }

    /**
     * Where the port at {@code port} opens in a structure that fills {@code taken}: the side it was given if that leads out,
     * else the opposite one, else any that does. A gap between two parts of the structure is the last choice.
     */
    static Direction outwards(List<BlockPos> taken, BlockPos port, Direction given) {
        List<Direction> sides = new ArrayList<>(List.of(given, given.getOpposite()));
        sides.addAll(PortBlock.FRONT_FIRST);
        Predicate<Direction> leadsOut = side -> PortBlock.leadsOut(taken, port, side);
        Predicate<Direction> isFree = side -> !taken.contains(port.relative(side));
        return sides.stream().filter(leadsOut).findFirst().or(() -> sides.stream().filter(isFree).findFirst()).orElse(given);
    }
}
