package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The smallest complete structure of a definition, front to the north and its lowest corner at the origin. It is what the
 * shape itself says is missing around a trigger that stands alone, so a plan never disagrees with the Wrench.
 */
public record MultiblockPlan(MultiblockDefinition definition, List<BlockPlacement> blocks, BlockPos trigger) {
    public static MultiblockPlan of(MultiblockDefinition definition) {
        BlockPlacement trigger = new BlockPlacement(BlockPos.ZERO, definition.trigger().defaultBlockState());
        List<BlockPlacement> placed = new ArrayList<>();
        placed.add(trigger);
        placed.addAll(definition.shape().missing(new PlanGrid(List.of(trigger)), BlockPos.ZERO, Direction.NORTH));
        BlockPos low = new BlockPos(placed.stream().mapToInt(block -> block.pos().getX()).min().orElse(0),
                placed.stream().mapToInt(block -> block.pos().getY()).min().orElse(0),
                placed.stream().mapToInt(block -> block.pos().getZ()).min().orElse(0));
        List<BlockPlacement> blocks = placed.stream().map(block -> new BlockPlacement(block.pos().subtract(low), block.state()))
                .sorted(Comparator.comparing(BlockPlacement::pos)).toList();
        return new MultiblockPlan(definition, blocks, BlockPos.ZERO.subtract(low));
    }

    /** Whether the plan, built as drawn, forms. */
    public boolean forms() {
        return definition.shape().match(new PlanGrid(blocks), trigger).isPresent();
    }

    public int belowTrigger() {
        return (int) blocks.stream().filter(block -> block.pos().getY() < trigger.getY()).count();
    }

    /** The block that carries a controller of the second layer; empty when the controller stands on the ground or higher up. */
    public Optional<Block> support() {
        return trigger.getY() == 1 ? blocks.stream().filter(block -> block.pos().equals(trigger.below())).map(block -> block.state().getBlock()).findFirst()
                : Optional.empty();
    }

    public int height() {
        return span(Direction.Axis.Y);
    }

    public int span(Direction.Axis axis) {
        return blocks.stream().mapToInt(block -> block.pos().get(axis)).max().orElse(-1) + 1;
    }

    /** How many of each block to gather: the trigger first, then the most numerous. */
    public Map<Block, Integer> counts() {
        Map<Block, Integer> counts = new LinkedHashMap<>();
        blocks.forEach(block -> counts.merge(block.state().getBlock(), 1, Integer::sum));
        Map<Block, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<Block, Integer> entry) -> entry.getKey() != definition.trigger())
                        .thenComparing(Map.Entry.<Block, Integer>comparingByValue().reversed()))
                .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    public PartChoice choice(BlockPlacement block) {
        return definition.shape().choice(block.state(), block.pos().getY() - trigger.getY());
    }

    /** Every block the plan uses or accepts instead. */
    public Set<Block> accepted() {
        Set<Block> accepted = new LinkedHashSet<>(counts().keySet());
        for (BlockPlacement block : blocks) {
            PartChoice choice = choice(block);
            choice.alternatives().forEach(alternative -> accepted.add(alternative.block()));
            accepted.addAll(choice.elsewhere());
        }
        return accepted;
    }

    /** How many more of each substitute that has a limit the structure takes, with the blocks that stand at {@code positions}. */
    public Map<Block, Integer> roomForSubstitutes(BlockGetter level, Collection<BlockPos> positions) {
        Map<Block, Integer> planned = counts();
        Map<Block, Integer> room = new HashMap<>();
        for (BlockPlacement block : blocks) {
            for (PartChoice.Alternative alternative : choice(block).alternatives()) {
                alternative.max().ifPresent(max -> room.computeIfAbsent(alternative.block(), substitute -> {
                    int standing = (int) positions.stream().filter(pos -> level.getBlockState(pos).is(substitute)).count();
                    return Math.max(0, max - Math.max(0, standing - planned.getOrDefault(substitute, 0)));
                }));
            }
        }
        return room;
    }
}
