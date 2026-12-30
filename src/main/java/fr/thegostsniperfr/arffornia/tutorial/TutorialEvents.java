package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.HttpTutorialTelemetryClient;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.InMemoryTutorialTelemetryClient;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.TutorialTelemetry;
import fr.thegostsniperfr.arffornia.command.tutorial.TutorialCommand;
import fr.thegostsniperfr.arffornia.tutorial.gate.GateCountdowns;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.util.Permissions;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;

/** The tutorial engine's lifecycle: data pack reload, ticks, login, logout and server stop. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TutorialEvents {
    private TutorialEvents() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new TutorialLoader());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        PlotAllocator.start(event.getServer());
        Tutorials.addHooks(TutorialUi.INSTANCE);
        Tutorials.addHooks(TutorialWorldHooks.INSTANCE);
        Tutorials.addHooks(TutorialTelemetry.INSTANCE);
        Tutorials.addHooks(RocketIsland.INSTANCE);
        TutorialTelemetry.start(event.getServer(), ProgressionBackends.isFake()
                ? new InMemoryTutorialTelemetryClient()
                : new HttpTutorialTelemetryClient(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TutorialTelemetry.stop();
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        TutorialCommand.register(event.getDispatcher());
        event.getDispatcher().register(Commands.literal(RocketIsland.COMMAND)
                .requires(source -> source.getPlayer() != null && RocketIsland.isOpen()
                        && PermissionAPI.getPermission(source.getPlayer(), Permissions.TUTORIAL_PLAY))
                .executes(context -> RocketIsland.toggle(context.getSource().getPlayerOrException())));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Tutorials.tick(event.getServer());
        TutorialTelemetry.tick(event.getServer());
        TutorialBot.tick(event.getServer());
        PlotAllocator.current().ifPresent(PlotAllocator::tick);
        RocketIsland.tick(event.getServer());
        GateCountdowns.tick(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            java.util.Optional<TutorialUi.Interrupted> interrupted = java.util.Optional.empty();
            if (player.getData(ModAttachments.TUTORIALS).savedInventory().isPresent() || TutorialDimension.isIn(player)) {
                Arffornia.LOGGER.info("Tutorial: {} logged in with a saved inventory or inside a plot, sent home first", player.getName().getString());
                PlotAllocator.restore(player, true);
                interrupted = TutorialUi.interrupted(player);
            }
            GateCountdowns.placed(player);
            Tutorials.onLogin(player);
            TutorialUi.onLogin(player, interrupted);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && TutorialDimension.LEVEL.equals(event.getFrom())) {
            TutorialFriends.cameHome(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(player.getUUID()));
            TutorialCommand.forget(player.getUUID());
            TutorialUi.onLogout(player.getUUID());
            TutorialFriends.forget(player.getUUID());
            Tutorials.onLogout(player);
            RocketIsland.onLogout(player);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        Tutorials.onServerStopping(event.getServer());
        RocketIsland.onServerStopping(event.getServer());
        PlotAllocator.shutdown();
    }
}
