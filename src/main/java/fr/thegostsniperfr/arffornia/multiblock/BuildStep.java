package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * The one thing to do next on an unformed structure. The outline and the key hint both come from it, so they name the same place.
 *
 * @param place the free place to fill; empty when the step is about something else
 * @param slot  where the inventory holds a block for that place, {@link #NOWHERE} when it holds none
 */
public record BuildStep(Action action, Optional<BlockPlacement> place, int slot) {
    public static final int NOWHERE = -1;

    public enum Action { USE_WRENCH, BREAK_CONTROLLER, BREAK_WRONG, PLACE, TAKE, GATHER }

    /**
     * @param aimed      the free place the player looks at, which goes before the {@code suggested} one
     * @param candidates the blocks that may go in a place
     */
    public static Optional<BuildStep> of(BuildProgress progress, boolean isReady, Optional<BlockPlacement> aimed, Optional<BlockPlacement> suggested,
                                         Inventory inventory, Function<BlockPlacement, List<Block>> candidates) {
        if (isReady) {
            return Optional.of(new BuildStep(Action.USE_WRENCH, Optional.empty(), NOWHERE));
        }
        if (progress.buried() > 0 || !progress.wrong().isEmpty()) {
            return Optional.of(new BuildStep(progress.buried() > 0 ? Action.BREAK_CONTROLLER : Action.BREAK_WRONG, Optional.empty(), NOWHERE));
        }
        return aimed.or(() -> suggested).map(place -> {
            int slot = slot(inventory, candidates.apply(place));
            return new BuildStep(slot == NOWHERE ? Action.GATHER : slot == inventory.selected ? Action.PLACE : Action.TAKE, Optional.of(place), slot);
        });
    }

    /** The hand first, then every slot {@link Inventory#countItem} counts, the other hand last. */
    private static int slot(Inventory inventory, List<Block> blocks) {
        return IntStream.concat(IntStream.of(inventory.selected), IntStream.range(0, inventory.getContainerSize()))
                .filter(slot -> inventory.getItem(slot).getItem() instanceof BlockItem item && blocks.contains(item.getBlock())).findFirst().orElse(NOWHERE);
    }
}
