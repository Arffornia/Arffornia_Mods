package fr.thegostsniperfr.arffornia.achievement;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.command.achievement.AchievementsCommand;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The achievement engine's lifecycle; its game events come from the {@link fr.thegostsniperfr.arffornia.trigger.TriggerBus}. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class AchievementEvents {
    private AchievementEvents() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        AchievementsClient client = ProgressionBackends.isFake()
                ? new InMemoryAchievementsClient()
                : new HttpAchievementsClient(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER);
        Achievements.start(event.getServer(), client);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        AchievementsCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Achievements.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Achievements.onJoin(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Achievements.onLeave(player);
        }
    }
}
