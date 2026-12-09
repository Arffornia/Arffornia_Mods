package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Retries a player refresh the website did not answer, with a growing delay, until one succeeds or the player logs
 * out. Without it, a player who changes team during an outage keeps the old team's progression
 * until their next login. Every method runs on the server thread.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class PlayerRefreshRetries {
    // Counted in server ticks, not wall time, so a lagging server does not retry faster than it can apply answers.
    private static final int FIRST_RETRY_TICKS = 5 * 20;
    private static final int MAX_RETRY_TICKS = 5 * 60 * 20;
    private static final int TICKS_BETWEEN_CHECKS = 20;
    private static final long IN_FLIGHT = Long.MAX_VALUE;

    private record Retry(ServerPlayer player, int failures, long notBefore) {
    }

    private static final Map<UUID, Retry> RETRIES = new HashMap<>();

    private PlayerRefreshRetries() {
    }

    static long delayTicks(int failures) {
        return Math.min(MAX_RETRY_TICKS, (long) FIRST_RETRY_TICKS << Math.min(failures - 1, 16));
    }

    /** Schedules the next attempt and returns its delay in ticks. */
    static long failed(ServerPlayer player) {
        Retry previous = RETRIES.get(player.getUUID());
        int failures = previous == null ? 1 : previous.failures() + 1;
        long delay = delayTicks(failures);
        RETRIES.put(player.getUUID(), new Retry(player, failures, player.server.getTickCount() + delay));
        return delay;
    }

    static void succeeded(ServerPlayer player) {
        RETRIES.remove(player.getUUID());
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
            return new Retry(retry.player(), retry.failures(), IN_FLIGHT);
        });
        for (Retry retry : due) {
            // A respawn replaces the player entity; the one that failed is used only when the player list has none.
            ServerPlayer current = server.getPlayerList().getPlayer(retry.player().getUUID());
            Progressions.refreshPlayer(current != null ? current : retry.player());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        RETRIES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RETRIES.clear();
    }
}
