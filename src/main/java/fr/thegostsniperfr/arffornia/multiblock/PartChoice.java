package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The freedom a structure leaves for one of its blocks, shown on its plan and hologram.
 *
 * @param alternatives other blocks accepted at that place
 * @param freedom      where else the block may go, or what may replace it elsewhere; empty when it is fixed
 */
public record PartChoice(List<Alternative> alternatives, Optional<Component> freedom) {
    /** @param max how many times one structure accepts it; empty means no limit */
    public record Alternative(Block block, Optional<Integer> max) {
    }

    public static final PartChoice FIXED = new PartChoice(List.of(), Optional.empty());

    static PartChoice movable(Component freedom) {
        return new PartChoice(List.of(), Optional.of(freedom));
    }

    public boolean isFixed() {
        return alternatives.isEmpty() && freedom.isEmpty();
    }

    public boolean accepts(Block block) {
        return alternatives.stream().anyMatch(alternative -> alternative.block() == block);
    }

    public List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        for (Alternative alternative : alternatives) {
            lines.add(alternative.max()
                    .map(max -> Component.translatable("gui.arffornia.plan.or_max", alternative.block().getName(), max))
                    .orElseGet(() -> Component.translatable("gui.arffornia.plan.or", alternative.block().getName())));
        }
        freedom.ifPresent(lines::add);
        return lines;
    }
}
