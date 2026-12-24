package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IntSummaryStatistics;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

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

    public static BuildProgress of(BlockGetter level, BlockPos trigger, List<BlockPlacement> missing, MultiblockPlan plan) {
        List<BlockPlacement> toPlace = new ArrayList<>();
        List<BlockPlacement> wrong = new ArrayList<>();
        for (BlockPlacement placement : missing) {
            BlockState found = level.getBlockState(placement.pos());
            (placement.state().isAir() || !found.canBeReplaced() ? wrong : toPlace).add(placement);
        }
        int lowest = toPlace.stream().mapToInt(placement -> placement.pos().getY()).min().orElse(0);
        return new BuildProgress(toPlace.stream().filter(placement -> placement.pos().getY() == lowest).toList(),
                toPlace.stream().filter(placement -> placement.pos().getY() > lowest).toList(), List.copyOf(wrong), buried(level, trigger, missing, wrong, plan));
    }

    /**
     * Ground is told from a building mistake by how little is built. Around a lone trigger every wrong block is ground;
     * once a few blocks stand, a wrong block the plan uses elsewhere is taken for the player's.
     */
    private static int buried(BlockGetter level, BlockPos trigger, List<BlockPlacement> missing, List<BlockPlacement> wrong, MultiblockPlan plan) {
        long missingBelow = missing.stream().filter(placement -> placement.pos().getY() < trigger.getY()).count();
        if (missingBelow == 0 || missingBelow < plan.belowTrigger() || missing.size() * 2 < plan.blocks().size()) {
            return 0;
        }
        boolean isLone = missing.size() == plan.blocks().size() - 1;
        Set<Block> planned = plan.accepted();
        IntSummaryStatistics ground = wrong.stream().filter(placement -> !placement.state().isAir()).map(BlockPlacement::pos)
                .filter(pos -> pos.getY() < trigger.getY())
                .filter(pos -> isLone || !planned.contains(level.getBlockState(pos).getBlock())).mapToInt(BlockPos::getY).summaryStatistics();
        return ground.getCount() * 2 > missingBelow ? ground.getMax() - ground.getMin() + 1 : 0;
    }

    public int toPlace() {
        return next.size() + later.size();
    }

    /** Blocks still to gather by type, the most numerous first: a wrong block counts as the one the plan asks for there. */
    public Map<Block, Integer> remaining() {
        Map<Block, Integer> counts = new LinkedHashMap<>();
        Stream.of(next, later, wrong).flatMap(List::stream).filter(placement -> !placement.state().isAir())
                .forEach(placement -> counts.merge(placement.state().getBlock(), 1, Integer::sum));
        Map<Block, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed())
                .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    /**
     * The one place to fill now, in the lowest free layer: where the first of {@code preferred} that fits anywhere goes, else
     * any; the back row first, so that a placed block never hides the next one from a player in front.
     *
     * @param front where the structure's front looks
     */
    public Optional<BlockPlacement> suggestion(Direction front, List<Predicate<BlockPlacement>> preferred) {
        List<BlockPlacement> ordered = ordered(front);
        return Stream.concat(preferred.stream(), Stream.of(placement -> true))
                .flatMap(wanted -> ordered.stream().filter(wanted).limit(1)).findFirst();
    }

    /** The places of the lowest free layer, back row first. */
    public List<BlockPlacement> ordered(Direction front) {
        Comparator<BlockPlacement> backFirst = Comparator.comparingInt(placement -> along(placement.pos(), front));
        return next.stream().sorted(backFirst.thenComparingInt(placement -> along(placement.pos(), front.getClockWise()))).toList();
    }

    private static int along(BlockPos pos, Direction direction) {
        return pos.getX() * direction.getStepX() + pos.getZ() * direction.getStepZ();
    }

    public boolean isComplete() {
        return toPlace() == 0 && wrong.isEmpty();
    }
}
