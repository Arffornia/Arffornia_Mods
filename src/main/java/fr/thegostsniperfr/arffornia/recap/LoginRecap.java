package fr.thegostsniperfr.arffornia.recap;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.network.ClientboundRecapPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * "While you were away" (spec 033, section 4): one question to the website at login, whose answer is shown once. The
 * website decides whether the absence was long enough. Nothing is retried, and a late answer is dropped.
 */
public final class LoginRecap {
    private static final int LONGEST_WAIT_SECONDS = 3;
    private static volatile RecapClient client;

    private LoginRecap() {
    }

    public static synchronized RecapClient client() {
        if (client == null) {
            client = ProgressionBackends.isFake() ? new InMemoryRecapClient()
                    : new HttpRecapClient(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER);
        }
        return client;
    }

    /** @param lastSeen end of the last session in epoch milliseconds, or 0 on a first join, which has no recap */
    public static void ask(ServerPlayer player, long lastSeen) {
        if (lastSeen <= 0) {
            return;
        }
        UUID id = player.getUUID();
        MinecraftServer server = player.server;
        client().recap(id, lastSeen, player.clientInformation().language())
                .copy().completeOnTimeout(Recap.NOTHING, LONGEST_WAIT_SECONDS, TimeUnit.SECONDS)
                .exceptionally(error -> Recap.NOTHING)
                .thenAcceptAsync(recap -> {
                    // Not the entity that asked: a respawn meanwhile replaced it.
                    ServerPlayer online = server.getPlayerList().getPlayer(id);
                    if (online != null && !recap.isEmpty()) {
                        PacketDistributor.sendToPlayer(online, new ClientboundRecapPacket(recap.facts(), recap.next()));
                    }
                }, server);
    }
}
