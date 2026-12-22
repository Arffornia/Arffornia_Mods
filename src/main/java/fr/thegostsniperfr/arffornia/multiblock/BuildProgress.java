package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * What is left to do on an unformed structure, in building order.
 *
 * @param next   blocks to place in the lowest layer that still has free places
 * @param later  blocks to place above it
 * @param wrong  places another block takes; an air state means the place must be empty
 * @param buried how many blocks the controller must rise for its lower layers to leave the ground; 0 when they are free
 */
public record BuildProgress(List<BlockPlacement> next, List<BlockPlacement> later, List<BlockPlacement> wrong, int buried) {
    public static final BuildProgress COMPLETE = new BuildProgress(List.of(), List.of(), List.of(), 0);

    /** @param plannedBelow how many blocks the whole structure has below its trigger */
    public static BuildProgress of(BlockGetter level, BlockPos trigger, List<BlockPlacement> missing, int plannedBelow) {
        List<BlockPlacement> toPlace = new ArrayList<>();
        List<BlockPlacement> wrong = new ArrayList<>();
        for (BlockPlacement placement : missing) {
            BlockState found = level.getBlockState(placement.pos());
            (placement.state().isAir() || !found.canBeReplaced() ? wrong : toPlace).add(placement);
        }
        int lowest = toPlace.stream().mapToInt(placement -> placement.pos().getY()).min().orElse(0);
        List<BlockPlacement> wrongBelow = wrong.stream().filter(placement -> placement.pos().getY() < trigger.getY()).toList();
        int buried = wrongBelow.size() * 2 > plannedBelow
                ? trigger.getY() - wrongBelow.stream().mapToInt(placement -> placement.pos().getY()).min().orElse(trigger.getY()) : 0;
        return new BuildProgress(toPlace.stream().filter(placement -> placement.pos().getY() == lowest).toList(),
                toPlace.stream().filter(placement -> placement.pos().getY() > lowest).toList(), List.copyOf(wrong), buried);
    }

    public int toPlace() {
        return next.size() + later.size();
    }

    public boolean isComplete() {
        return toPlace() == 0 && wrong.isEmpty();
    }
}
