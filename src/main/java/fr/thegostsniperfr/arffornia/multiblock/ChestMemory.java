package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the player saw in the chests they opened. The client asks the server nothing: every number here comes from a menu the
 * server opened for this player, so claims, locks and other mods' rules have already been applied, and no other chest is ever counted.
 */
public final class ChestMemory {
    /** How far from the player a chest still counts. */
    public static final double REACH = 32;
    /** After ten minutes another player or a hopper may well have changed it. */
    public static final int KEPT_TICKS = 12_000;
    public static final int MAX_CHESTS = 64;
    private static final int SINGLE = 27;

    private final Map<BlockPos, Seen> seen = new LinkedHashMap<>();
    @Nullable
    private Level level;

    private record Seen(BlockState state, Map<Item, Integer> items, long at) {
    }

    /** Keeps the contents of the chest, barrel or shulker box at {@code pos}; returns false, and keeps nothing, for any other block or size. */
    public boolean remember(Level level, BlockPos pos, List<ItemStack> contents) {
        enter(level);
        BlockState state = level.getBlockState(pos);
        if (contents.size() != slots(state)) {
            return false;
        }
        Map<Item, Integer> items = new HashMap<>();
        contents.stream().filter(stack -> !stack.isEmpty()).forEach(stack -> items.merge(stack.getItem(), stack.getCount(), Integer::sum));
        BlockPos home = home(state, pos);
        // reinserted, so that the first entry is always the oldest
        seen.remove(home);
        seen.put(home, new Seen(level.getBlockState(home), items, level.getGameTime()));
        if (seen.size() > MAX_CHESTS) {
            seen.remove(seen.keySet().iterator().next());
        }
        return true;
    }

    /** How many of {@code item} were in the chests around {@code from} that still stand as they were. */
    public int count(Level level, Vec3 from, Item item) {
        return count(level, level.getGameTime(), from, item);
    }

    public int count(Level level, long now, Vec3 from, Item item) {
        forgetChanged(level, now);
        return seen.entrySet().stream().filter(chest -> level.isLoaded(chest.getKey()) && chest.getKey().closerToCenterThan(from, REACH))
                .mapToInt(chest -> chest.getValue().items().getOrDefault(item, 0)).sum();
    }

    /**
     * Drops the chests that are too old, broken, turned, joined to another one or cut in two. {@code now} may come before the
     * last visit: a slow server turns the client's clock back.
     */
    public void forgetChanged(Level level, long now) {
        enter(level);
        seen.entrySet().removeIf(chest -> now - chest.getValue().at() > KEPT_TICKS
                || level.isLoaded(chest.getKey()) && !isSame(chest.getValue().state(), level.getBlockState(chest.getKey())));
    }

    public void clear() {
        seen.clear();
        level = null;
    }

    private void enter(Level entered) {
        if (level != entered) {
            seen.clear();
            level = entered;
        }
    }

    /** A barrel only changes its state when it opens. */
    private static boolean isSame(BlockState before, BlockState now) {
        return before.is(now.getBlock()) && (!(now.getBlock() instanceof ChestBlock)
                || before.getValue(ChestBlock.TYPE) == now.getValue(ChestBlock.TYPE) && before.getValue(ChestBlock.FACING) == now.getValue(ChestBlock.FACING));
    }

    private static int slots(BlockState state) {
        if (state.getBlock() instanceof ChestBlock) {
            return state.getValue(ChestBlock.TYPE) == ChestType.SINGLE ? SINGLE : 2 * SINGLE;
        }
        return state.getBlock() instanceof BarrelBlock || state.getBlock() instanceof ShulkerBoxBlock ? SINGLE : -1;
    }

    /** One place for both halves of a double chest. */
    private static BlockPos home(BlockState state, BlockPos pos) {
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return pos.immutable();
        }
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
        return pos.compareTo(other) < 0 ? pos.immutable() : other;
    }
}
