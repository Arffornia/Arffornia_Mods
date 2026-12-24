package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The freedom a structure leaves for one of its blocks, shown on its plan and hologram.
 *
 * @param alternatives other blocks accepted at that place
 * @param elsewhere    blocks that may replace the same block at other places of the structure
 * @param freedom      where else the block may go, how many there may be, or what may replace it elsewhere
 */
public record PartChoice(List<Alternative> alternatives, List<Block> elsewhere, List<Component> freedom) {
    /** @param max how many times one structure accepts it; empty means no limit */
    public record Alternative(Block block, Optional<Integer> max) {
    }

    public static final PartChoice FIXED = new PartChoice(List.of(), List.of(), List.of());

    static PartChoice port(Component where, CuboidShape.Range count) {
        return new PartChoice(List.of(), List.of(), count.max() > count.min()
                ? List.of(where, Component.translatable("gui.arffornia.plan.port_count", count.min(), count.max())) : List.of(where));
    }

    /** @param key a line that takes the names of the windows */
    static PartChoice windows(String key, List<Block> windows) {
        Component names = ComponentUtils.formatList(windows, Block::getName);
        return new PartChoice(List.of(), windows, List.of(Component.translatable(key, names)));
    }

    public boolean isFixed() {
        return alternatives.isEmpty() && freedom.isEmpty();
    }

    public boolean accepts(Block block) {
        return alternatives.stream().anyMatch(alternative -> alternative.block() == block);
    }

    /** Without the substitutes a structure takes in a limited number: they add something to it, they do not replace the block. */
    public PartChoice withoutExtras() {
        return new PartChoice(alternatives.stream().filter(alternative -> alternative.max().isEmpty()).toList(), elsewhere, freedom);
    }

    public List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        for (Alternative alternative : alternatives) {
            lines.add(alternative.max()
                    .map(max -> Component.translatable("gui.arffornia.plan.or_max", alternative.block().getName(), max))
                    .orElseGet(() -> Component.translatable("gui.arffornia.plan.or", alternative.block().getName())));
        }
        lines.addAll(freedom);
        return lines;
    }
}
