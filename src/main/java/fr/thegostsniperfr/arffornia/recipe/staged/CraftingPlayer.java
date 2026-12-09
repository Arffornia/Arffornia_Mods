package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The player whose crafting grid is being matched on this thread. {@code CraftingInput} carries no player in 1.21.1, so
 * the crafting table and inventory grids set it around their recipe lookup (Recipe Stages technique). Fake players are
 * machines, so they count as no player: decision G1 lets every automated craft through the milestone lock.
 */
public final class CraftingPlayer {
    private static final ThreadLocal<ServerPlayer> CURRENT = new ThreadLocal<>();

    private CraftingPlayer() {
    }

    public static void during(Player player, Runnable lookup) {
        call(player, () -> {
            lookup.run();
            return null;
        });
    }

    public static <T> T call(Player player, Supplier<T> lookup) {
        if (!(player instanceof ServerPlayer serverPlayer) || player instanceof FakePlayer) {
            return lookup.get();
        }
        ServerPlayer previous = CURRENT.get();
        CURRENT.set(serverPlayer);
        try {
            return lookup.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /**
     * Only the grid lookups set it. NeoForge's crafting player is deliberately not read: it is set while a result is
     * taken, and a refusal there makes {@code getRemainingItemsFor} hand back the grid's own stacks, which duplicates them.
     */
    @Nullable
    public static ServerPlayer current() {
        return CURRENT.get();
    }
}
