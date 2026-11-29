package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.i18n.LanguageWatch;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/** The HUD's target milestone name, fetched from the website in the player's game language on join and again when they pick another one. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TargetNameSync {
    private static final int TICKS_BETWEEN_CHECKS = 20;
    private static final LanguageWatch<UUID> LANGUAGES = new LanguageWatch<>();
    private static int ticks;

    private TargetNameSync() {
    }

    public static void send(ServerPlayer player) {
        String playerUuid = player.getUUID().toString().replace("-", "");
        String language = player.clientInformation().language();
        LANGUAGES.remember(player.getUUID(), language);

        ArfforniaApiService.getInstance().fetchPlayerGraphData(playerUuid, language).thenAccept(graphData -> {
            if (graphData != null && graphData.playerProgress() != null && graphData.playerProgress().currentTargetId() != null) {
                int targetId = graphData.playerProgress().currentTargetId();
                ArfforniaApiService.getInstance().fetchMilestoneDetails(targetId, language).thenAccept(details -> {
                    if (!LANGUAGES.isCurrent(player.getUUID(), language)) {
                        return;
                    }
                    if (details != null) {
                        PacketDistributor.sendToPlayer(player, new ClientboundUpdateTargetNamePacket(WebsiteText.of(details.name())));
                    } else {
                        PacketDistributor.sendToPlayer(player, new ClientboundUpdateTargetNamePacket(Component.translatable("hud.arffornia.target.unknown")));
                        Arffornia.LOGGER.warn("Could not fetch details for target milestone ID {} for player {}", targetId, player.getName().getString());
                    }
                });
            } else {
                PacketDistributor.sendToPlayer(player, new ClientboundUpdateTargetNamePacket(Component.translatable("hud.arffornia.target.none")));
            }
        }).exceptionally(ex -> {
            Arffornia.LOGGER.error("Failed to fetch graph data for {}: {}", player.getName().getString(), ex.getMessage());
            player.getServer().execute(() ->
                    PacketDistributor.sendToPlayer(player, new ClientboundUpdateTargetNamePacket(Component.translatable("hud.arffornia.target.error"))));
            return null;
        });
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (++ticks < TICKS_BETWEEN_CHECKS) {
            return;
        }
        ticks = 0;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (LANGUAGES.changed(player.getUUID(), player.clientInformation().language())) {
                send(player);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LANGUAGES.forget(event.getEntity().getUUID());
    }
}
