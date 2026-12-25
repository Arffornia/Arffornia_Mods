package fr.thegostsniperfr.arffornia.compat.ftbteams;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.compat.ftbteams.TeamDepartures.Departure;
import fr.thegostsniperfr.arffornia.progression.PlayerRefreshRetries;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Sends the saved {@link TeamDepartures}, for players online or not, until the website confirms each one. Every method
 * runs on the server thread.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TeamDepartureSender {
    private static final int TICKS_BETWEEN_CHECKS = 20;

    private record Wait(int failures, long until) {
    }

    private static final Map<UUID, CompletableFuture<Boolean>> IN_FLIGHT = new HashMap<>();
    private static final Map<UUID, Wait> WAITS = new HashMap<>();

    private TeamDepartureSender() {
    }

    /** Saves the departure, then sends it. The answer says whether the website has every departure of the player. */
    public static CompletableFuture<Boolean> left(MinecraftServer server, UUID player, long at) {
        TeamDepartures.get(server).add(new Departure(player, at));
        return sendPending(server, player);
    }

    /**
     * Runs {@code sync} once the website has the player's departures: it ignores what happened before the newest thing
     * it knows, so a departure sent after {@code sync} would lose its time. False without running it when they fail.
     */
    static CompletableFuture<Boolean> afterDepartures(MinecraftServer server, UUID player, Supplier<CompletableFuture<Boolean>> sync) {
        if (TeamDepartures.get(server).oldestOf(player).isEmpty()) {
            return sync.get();
        }
        return sendPending(server, player).thenComposeAsync(sent -> sent ? sync.get() : CompletableFuture.completedFuture(false), server);
    }

    private static CompletableFuture<Boolean> sendPending(MinecraftServer server, UUID player) {
        CompletableFuture<Boolean> running = IN_FLIGHT.get(player);
        if (running != null) {
            return running;
        }
        CompletableFuture<Boolean> sending = new CompletableFuture<>();
        IN_FLIGHT.put(player, sending);
        sendOldest(server, player, sending);
        return sending;
    }

    private static void sendOldest(MinecraftServer server, UUID player, CompletableFuture<Boolean> sending) {
        Optional<Departure> oldest = TeamDepartures.get(server).oldestOf(player);
        if (oldest.isEmpty()) {
            finish(server, player, sending, true);
            return;
        }
        ProgressionBackends.get().syncPlayerTeam(player, null, null, null, oldest.get().at())
                .exceptionally(error -> false)
                .thenAcceptAsync(confirmed -> {
                    if (Boolean.TRUE.equals(confirmed)) {
                        TeamDepartures.get(server).settle(oldest.get());
                        sendOldest(server, player, sending);
                    } else {
                        finish(server, player, sending, false);
                    }
                }, server);
    }

    private static void finish(MinecraftServer server, UUID player, CompletableFuture<Boolean> sending, boolean confirmed) {
        IN_FLIGHT.remove(player);
        if (confirmed) {
            WAITS.remove(player);
            // The team they left may now be retired, or its progression joined to another one: only a read of the
            // stored progressions says which.
            Progressions.refreshAll(server);
        } else {
            int failures = Optional.ofNullable(WAITS.get(player)).map(Wait::failures).orElse(0) + 1;
            long delay = PlayerRefreshRetries.delayTicks(failures);
            WAITS.put(player, new Wait(failures, server.getTickCount() + delay));
            Arffornia.LOGGER.warn("The website did not confirm that {} left their team; the departure is saved, retrying in {} s.", player, delay / 20);
        }
        sending.complete(confirmed);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % TICKS_BETWEEN_CHECKS != 0) {
            return;
        }
        TeamDepartures departures = TeamDepartures.get(server);
        departures.dropRefusedForGood(System.currentTimeMillis());
        for (UUID player : departures.players()) {
            Wait wait = WAITS.get(player);
            if (!IN_FLIGHT.containsKey(player) && (wait == null || server.getTickCount() >= wait.until())) {
                sendPending(server, player);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        IN_FLIGHT.clear();
        WAITS.clear();
    }
}
