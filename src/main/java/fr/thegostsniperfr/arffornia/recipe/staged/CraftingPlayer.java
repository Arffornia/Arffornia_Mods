package fr.thegostsniperfr.arffornia.recipe.staged;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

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
        if (!(player instanceof ServerPlayer serverPlayer) || player instanceof FakePlayer) {
            lookup.run();
            return;
        }
        ServerPlayer previous = CURRENT.get();
        CURRENT.set(serverPlayer);
        try {
            lookup.run();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /** Ours, else NeoForge's crafting player (set while a result is taken, for the leftovers), never a fake player. */
    @Nullable
    public static ServerPlayer current() {
        ServerPlayer player = CURRENT.get();
        if (player != null) {
            return player;
        }
        return CommonHooks.getCraftingPlayer() instanceof ServerPlayer crafting && !(crafting instanceof FakePlayer) ? crafting : null;
    }
}
