package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongFunction;
import java.util.function.Supplier;

/**
 * Registers a joining player on the website, again with a growing delay until it answers or the player logs out.
 * Without it, a player who joins during an outage has no progression, streak or rewards until their next login.
 */
public final class JoinSync {
    private final Supplier<CompletableFuture<Boolean>> register;
    private final BooleanSupplier stillHere;
    private final Runnable onRegistered;
    private final Runnable onFirstFailure;
    private final LongFunction<Executor> afterTicks;

    JoinSync(Supplier<CompletableFuture<Boolean>> register, BooleanSupplier stillHere, Runnable onRegistered,
             Runnable onFirstFailure, LongFunction<Executor> afterTicks) {
        this.register = register;
        this.stillHere = stillHere;
        this.onRegistered = onRegistered;
        this.onFirstFailure = onFirstFailure;
        this.afterTicks = afterTicks;
    }

    /** {@code onRegistered} and {@code onFirstFailure} run on the server thread, each at most once, while the player is online. */
    public static void start(ServerPlayer player, Supplier<CompletableFuture<Boolean>> register, Runnable onRegistered, Runnable onFirstFailure) {
        new JoinSync(register, () -> isSameLogin(player), onRegistered, onFirstFailure,
                ticks -> ticks == 0 ? player.server : CompletableFuture.delayedExecutor(ticks * 50, TimeUnit.MILLISECONDS, player.server)).attempt(1);
    }

    /**
     * A respawn replaces the entity but keeps its connection; a new login, which starts its own sync, does not. Only the
     * player list tells: an entity replaced by a respawn is never marked as disconnected.
     */
    public static boolean isSameLogin(ServerPlayer player) {
        // A stopped server runs tasks on the calling thread, where the player list may not be read.
        if (player.server.isStopped()) {
            return false;
        }
        ServerPlayer listed = player.server.getPlayerList().getPlayer(player.getUUID());
        return listed != null && listed.connection == player.connection;
    }

    void attempt(int number) {
        register.get().exceptionally(error -> {
            Arffornia.LOGGER.error("Registering a joining player failed", error);
            return false;
        }).thenAcceptAsync(registered -> {
            if (!stillHere.getAsBoolean()) {
                return;
            }
            if (registered) {
                onRegistered.run();
                return;
            }
            if (number == 1) {
                onFirstFailure.run();
            }
            afterTicks.apply(PlayerRefreshRetries.delayTicks(number)).execute(() -> {
                if (stillHere.getAsBoolean()) {
                    attempt(number + 1);
                }
            });
        }, afterTicks.apply(0)).exceptionally(error -> {
            Arffornia.LOGGER.error("Syncing a joining player failed", error);
            return null;
        });
    }
}
