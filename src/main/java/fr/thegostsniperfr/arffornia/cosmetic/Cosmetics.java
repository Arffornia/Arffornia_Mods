package fr.thegostsniperfr.arffornia.cosmetic;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.config.CosmeticsConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundOutfitPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The server's side of the cosmetics (spec 027): it asks the website what each player wears and tells the clients what to
 * draw. Clients never ask anything, so the mod on a player's computer verifies no purchase (Mojang's rules for mods).
 * Call on the server thread.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class Cosmetics {
    private static final int CHECK_TICKS = 20;
    /** Questions sent per check, so that a full server does not ask for everyone in the same tick. */
    private static final int ASKED_AT_ONCE = 2;

    private static final Map<UUID, Integer> DUE = new HashMap<>();
    private static final Set<UUID> ASKING = new HashSet<>();
    /** Questions left without an answer in a row, to ask less and less while the website is down. */
    private static final Map<UUID, Integer> UNANSWERED = new HashMap<>();
    private static final int LONGEST_WAIT = 10;
    /** Players dressed by an admin, with what they wore before: the website does not change them until they leave or the admin ends it. */
    private static final Map<UUID, Outfit> TRYING_ON = new HashMap<>();
    private static OutfitSource source;
    private static boolean wasEnabled;

    private Cosmetics() {
    }

    public static boolean isEnabled() {
        return CosmeticsConfig.ENABLED.get();
    }

    private static OutfitSource source() {
        if (source == null) {
            source = ProgressionBackends.isFake() ? player -> CompletableFuture.completedFuture(Optional.empty())
                    : new HttpOutfitSource(ArfforniaApiService.getInstance().http());
        }
        return source;
    }

    /** For tests. */
    public static void useSource(OutfitSource next) {
        source = next;
    }

    /** What the clients are told; nothing while the server has the cosmetics off. */
    public static Outfit shown(ServerPlayer player) {
        return isEnabled() ? player.getData(ModAttachments.OUTFIT) : Outfit.NONE;
    }

    /** Asks the website; the answer is applied on the server thread later, or never when it does not come. */
    public static void refresh(ServerPlayer player) {
        UUID id = player.getUUID();
        MinecraftServer server = player.server;
        DUE.put(id, server.getTickCount() + CosmeticsConfig.REFRESH_SECONDS.get() * 20);
        if (!isEnabled() || TRYING_ON.containsKey(id) || !ASKING.add(id)) {
            return;
        }
        source().outfitOf(id).whenCompleteAsync((answer, error) -> {
            ASKING.remove(id);
            // Not the entity that asked: a respawn meanwhile replaced it.
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            if (online == null) {
                return;
            }
            if (error != null || answer.isEmpty()) {
                int misses = Math.min(LONGEST_WAIT, UNANSWERED.merge(id, 1, Integer::sum));
                DUE.put(id, server.getTickCount() + misses * CosmeticsConfig.REFRESH_SECONDS.get() * 20);
                return;
            }
            UNANSWERED.remove(id);
            if (!TRYING_ON.containsKey(id)) {
                dress(online, answer.get());
            }
        }, server);
    }

    private static void dress(ServerPlayer player, Outfit outfit) {
        if (!outfit.equals(player.getData(ModAttachments.OUTFIT))) {
            player.setData(ModAttachments.OUTFIT, outfit);
            broadcast(player);
        }
    }

    public static void tryOn(ServerPlayer player, Outfit outfit) {
        TRYING_ON.putIfAbsent(player.getUUID(), player.getData(ModAttachments.OUTFIT));
        dress(player, outfit);
    }

    /** Back to what the website says. */
    public static void endTryOn(ServerPlayer player) {
        Outfit before = TRYING_ON.remove(player.getUUID());
        if (before != null) {
            dress(player, before);
        }
        refresh(player);
    }

    private static ClientboundOutfitPacket packet(ServerPlayer player) {
        return new ClientboundOutfitPacket(player.getUUID(), shown(player));
    }

    private static void broadcast(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, packet(player));
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        DUE.clear();
        ASKING.clear();
        UNANSWERED.clear();
        TRYING_ON.clear();
        wasEnabled = isEnabled();
    }

    @SubscribeEvent
    public static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isEnabled()) {
            // The saved outfit first; the website's comes once it knows the player (Arffornia#syncRegisteredPlayer) or at the first check.
            PacketDistributor.sendToPlayer(player, packet(player));
        }
    }

    @SubscribeEvent
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        DUE.remove(id);
        UNANSWERED.remove(id);
        Outfit before = TRYING_ON.remove(id);
        if (before != null) {
            // What an admin put on is not saved with the player.
            event.getEntity().setData(ModAttachments.OUTFIT, before);
        }
    }

    /** Told even when nothing is worn: this client may remember an outfit taken off while the player was out of sight. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (isEnabled() && event.getTarget() instanceof ServerPlayer seen && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, packet(seen));
        }
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_TICKS != 0) {
            return;
        }
        if (wasEnabled != isEnabled()) {
            wasEnabled = isEnabled();
            server.getPlayerList().getPlayers().forEach(Cosmetics::broadcast);
        }
        if (isEnabled()) {
            server.getPlayerList().getPlayers().stream()
                    .filter(player -> DUE.computeIfAbsent(player.getUUID(), id -> server.getTickCount()) <= server.getTickCount())
                    .sorted(Comparator.comparingInt(player -> DUE.get(player.getUUID())))
                    .limit(ASKED_AT_ONCE).toList().forEach(Cosmetics::refresh);
        }
    }
}
