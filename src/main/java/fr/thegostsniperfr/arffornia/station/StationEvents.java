package fr.thegostsniperfr.arffornia.station;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The station's lifecycle: the first-join kit, {@code /station} warm-ups, and the first walk out of the station. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class StationEvents {
    public static final String STATION_LEFT = "station_left";
    private static final int LEAVE_CHECK_TICKS = 20;

    /** Players seen inside the station this session who have never left it: only a walk out counts as leaving. */
    private static final Set<UUID> INSIDE = new HashSet<>();

    private StationEvents() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        StationCommand.register(event.getDispatcher());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (StarterKit.giveOnce(player)) {
                faceStation(player);
            }
        }
    }

    /** The game places a new player looking south whatever the world spawn's angle: only respawns use it. */
    public static void faceStation(ServerPlayer player) {
        PlacedZones.get(player.server).find(StationConfig.zone())
                .filter(station -> station.dimension() == player.level().dimension() && station.spawn().equals(player.blockPosition()))
                .ifPresent(station -> player.connection.teleport(player.getX(), player.getY(), player.getZ(), station.yaw(), 0));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        StationTeleport.forget(event.getEntity().getUUID());
        INSIDE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0) {
            StationTeleport.cancel(player, StationTeleport.Cancel.DAMAGED);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        StationTeleport.tick(server);
        if (server.getTickCount() % LEAVE_CHECK_TICKS == 0) {
            checkLeaving(server);
        }
    }

    private static void checkLeaving(MinecraftServer server) {
        Optional<PlacedZones.Placed> station = PlacedZones.get(server).find(StationConfig.zone());
        if (station.isEmpty()) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level().dimension() != station.get().dimension() || player.getData(ModAttachments.STATION).leftOnce()) {
                continue;
            }
            boolean inside = station.get().box().isInside(player.blockPosition());
            if (inside) {
                INSIDE.add(player.getUUID());
            } else if (INSIDE.remove(player.getUUID())) {
                player.setData(ModAttachments.STATION, player.getData(ModAttachments.STATION).withLeftOnce());
                TriggerBus.fire(player, TriggerEvent.of(STATION_LEFT, Map.of()));
            }
        }
    }
}
