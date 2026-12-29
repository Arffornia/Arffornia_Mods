package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsEventHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Retries a player refresh the website did not answer, with a growing delay, until one succeeds or the player logs
 * out. Without it, a player who changes team during an outage keeps the old team's progression until their next
 * login. Each retry first resends the player's current team: during an outage the team change itself was lost too.
 * Every method runs on the server thread.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class PlayerRefreshRetries {
    // Counted in server ticks, not wall time, so a lagging server does not retry faster than it can apply answers.
    private static final int FIRST_RETRY_TICKS = 5 * 20;
    private static final int MAX_RETRY_TICKS = 5 * 60 * 20;
    private static final int TICKS_BETWEEN_CHECKS = 20;
    private static final long IN_FLIGHT = Long.MAX_VALUE;

    private static final long NO_TEAM_SYNC_OWED = 0;

    /** {@code owedTeamSync}: the number of the newest team sync that failed, or {@link #NO_TEAM_SYNC_OWED}. */
    private record Retry(ServerPlayer player, int failures, long notBefore, long owedTeamSync) {
        boolean owesTeamSync() {
            return owedTeamSync != NO_TEAM_SYNC_OWED;
        }
    }

    private static final Map<UUID, Retry> RETRIES = new HashMap<>();
    /** Players whose progression the website confirmed since they logged in and since their last team change. */
    private static final Set<UUID> CONFIRMED = new HashSet<>();
    // Numbers team syncs in the order they were sent: answers can come back out of order.
    private static long teamSyncsSent = NO_TEAM_SYNC_OWED;

    private PlayerRefreshRetries() {
    }

    public static long delayTicks(int failures) {
        return Math.min(MAX_RETRY_TICKS, (long) FIRST_RETRY_TICKS << Math.min(failures - 1, 16));
    }

    /** Refreshes the player once the team sync answered, or schedules a retry when it failed. */
    public static void afterTeamSync(ServerPlayer player, CompletableFuture<Boolean> sync) {
        long syncNumber = ++teamSyncsSent;
        CONFIRMED.remove(player.getUUID());
        sync.thenAcceptAsync(synced -> {
            ServerPlayer online = online(player);
            if (online == null) {
                forget(player);
                return;
            }
            if (Boolean.TRUE.equals(synced)) {
                // Only a sync sent after the one that failed carries the newer team.
                RETRIES.computeIfPresent(online.getUUID(), (uuid, retry) -> syncNumber > retry.owedTeamSync()
                        ? new Retry(retry.player(), retry.failures(), retry.notBefore(), NO_TEAM_SYNC_OWED) : retry);
                Progressions.refreshPlayer(online);
            } else {
                schedule(online, syncNumber);
            }
        }, player.server);
    }

    /**
     * The player's current entity (a respawn replaces it), or null once they logged out. FakePlayers are never in the
     * player list, so an entity that has not disconnected stands for itself. The entity a respawn replaced is never
     * marked as disconnected, only as removed.
     */
    @Nullable
    static ServerPlayer online(ServerPlayer player) {
        ServerPlayer listed = player.server.getPlayerList().getPlayer(player.getUUID());
        if (listed != null) {
            return listed;
        }
        return player.hasDisconnected() || player.isRemoved() ? null : player;
    }

    static void failed(ServerPlayer player) {
        schedule(player, NO_TEAM_SYNC_OWED);
    }

    private static void schedule(ServerPlayer player, long failedTeamSync) {
        Retry previous = RETRIES.get(player.getUUID());
        int failures = previous == null ? 1 : previous.failures() + 1;
        long owedTeamSync = Math.max(failedTeamSync, previous == null ? NO_TEAM_SYNC_OWED : previous.owedTeamSync());
        long delay = delayTicks(failures);
        RETRIES.put(player.getUUID(), new Retry(player, failures, player.server.getTickCount() + delay, owedTeamSync));
        Arffornia.LOGGER.warn("Could not refresh the progression of {}; keeping the last known one, retrying in {} s.",
                player.getName().getString(), delay / 20);
    }

    /** A profile read says nothing about a team change the website never got: a retry that owes one stays. */
    static void succeeded(ServerPlayer player) {
        RETRIES.computeIfPresent(player.getUUID(), (uuid, retry) -> retry.owesTeamSync() ? retry : null);
        if (!isScheduled(player.getUUID())) {
            CONFIRMED.add(player.getUUID());
        }
    }

    static void forget(ServerPlayer player) {
        RETRIES.remove(player.getUUID());
    }

    /**
     * False from login or a team change until the website answered: {@code ACTIVE_PROGRESSION} may then still name a team
     * the player was removed from.
     */
    public static boolean isConfirmed(ServerPlayer player) {
        return CONFIRMED.contains(player.getUUID());
    }

    /** True while a retry is scheduled or running for the player. */
    public static boolean isScheduled(UUID player) {
        return RETRIES.containsKey(player);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (RETRIES.isEmpty() || event.getServer().getTickCount() % TICKS_BETWEEN_CHECKS != 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        long now = server.getTickCount();
        List<Retry> due = new ArrayList<>();
        RETRIES.replaceAll((uuid, retry) -> {
            if (now < retry.notBefore()) {
                return retry;
            }
            due.add(retry);
            return new Retry(retry.player(), retry.failures(), IN_FLIGHT, retry.owedTeamSync());
        });
        for (Retry retry : due) {
            ServerPlayer player = online(retry.player());
            if (player == null) {
                RETRIES.remove(retry.player().getUUID());
                continue;
            }
            try {
                afterTeamSync(player, currentTeamSync(player));
            } catch (RuntimeException e) {
                // An exception thrown from a tick listener stops the server.
                Arffornia.LOGGER.error("Could not start the progression refresh of {}.", player.getName().getString(), e);
                failed(player);
            }
        }
    }

    private static CompletableFuture<Boolean> currentTeamSync(ServerPlayer player) {
        return ModList.get().isLoaded("ftbteams")
                ? FTBTeamsEventHandler.syncCurrentTeam(player.server, player.getUUID())
                : CompletableFuture.completedFuture(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CONFIRMED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RETRIES.clear();
        CONFIRMED.clear();
    }
}
