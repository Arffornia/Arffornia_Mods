package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The container where a tutorial step leaves what it hands out, instead of slipping it into the inventory: one share for
 * each member there when the step starts, one more for a friend who joins during it. Each step starts from an empty one.
 */
final class PlotStock {
    /** One member's share of an item, and how many were put in for the party. */
    private record Put(int share, int all) {
    }

    @Nullable
    private BlockPos at;
    private final Map<Item, Put> puts = new HashMap<>();

    /** A step starts: what the one before left is gone. */
    void empty(ServerLevel level) {
        container(level).ifPresent(Container::clearContent);
        puts.clear();
        at = null;
    }

    void put(ServerLevel level, BlockPos pos, Item item, int share, int members) {
        at = pos;
        puts.merge(item, new Put(share, share * members), (had, more) -> new Put(had.share(), had.all() + more.all()));
        Container container = container(level).orElseThrow(() -> new IllegalStateException("no container at " + pos.toShortString()));
        int left = fill(container, item, share * members);
        if (left > 0) {
            throw new IllegalStateException("the container at " + pos.toShortString() + " is full: " + left + " " + item + " left out");
        }
    }

    /** What found no room. */
    private static int fill(Container container, Item item, int count) {
        int left = count;
        for (int slot = 0; slot < container.getContainerSize() && left > 0; slot++) {
            if (container.getItem(slot).isEmpty()) {
                ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
                left -= stack.getCount();
                container.setItem(slot, stack);
            }
        }
        return left;
    }

    /** At least one member's share of everything is out: the party can go on. */
    boolean isTaken(ServerLevel level) {
        return !puts.isEmpty() && container(level).map(container -> puts.entrySet().stream()
                .allMatch(put -> put.getValue().all() - container.countItem(put.getKey()) >= put.getValue().share())).orElse(true);
    }

    /** A member left with what they took: whoever stays finds a share in the container again, unless they hold one. */
    void refill(ServerLevel level, List<ServerPlayer> staying) {
        container(level).ifPresent(container -> puts.replaceAll((item, put) -> {
            if (staying.stream().mapToInt(member -> member.getInventory().countItem(item)).sum() >= put.share()) {
                return put;
            }
            fill(container, item, put.share() - container.countItem(item));
            return new Put(put.share(), container.countItem(item));
        }));
    }

    /** Hands a matching stack over, for the bot that plays a step and for a skipped one. */
    boolean take(ServerLevel level, ServerPlayer player, Predicate<ItemStack> wanted) {
        return container(level).map(container -> {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (wanted.test(container.getItem(slot))) {
                    // A full inventory leaves in the barrel what does not fit.
                    return player.getInventory().add(container.getItem(slot));
                }
            }
            return false;
        }).orElse(false);
    }

    private Optional<Container> container(ServerLevel level) {
        return at != null && level.getBlockEntity(at) instanceof Container container ? Optional.of(container) : Optional.empty();
    }
}
