package fr.thegostsniperfr.arffornia.station;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundCapsuleLaunchPacket;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import fr.thegostsniperfr.arffornia.zone.ZoneManifest;
import fr.thegostsniperfr.arffornia.zone.ZonePlacer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * The station's living tether: every milestone a team completes in the real world launches a capsule up the tether,
 * seen by the players near the station. Launches wait in a {@link LaunchQueue} (one every {@link #INTERVAL_TICKS}, at
 * most {@link #CAPACITY} waiting, extras dropped) and each goes out as one packet per nearby player; the client
 * animates the climb by itself.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TetherLaunches {
    public static final int INTERVAL_TICKS = 80;
    public static final int CAPACITY = 8;
    public static final double RANGE = 256;

    /** What a launch shows: its label in a recipient's language and the milestone's stage (0 for a test launch). */
    public record Launch(String name, Function<String, Component> label, int stage) {
    }

    /** Where the placed station's capsule climbs, in world coordinates. */
    public record Line(ServerLevel level, Vec3 axis, List<ZoneManifest.Tether.Section> sections, Vec3 launch, double summitY) {
    }

    private static final LaunchQueue<Launch> QUEUE = new LaunchQueue<>(CAPACITY, INTERVAL_TICKS);

    private TetherLaunches() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        QUEUE.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (QUEUE.size() == 0) {
            return;
        }
        QUEUE.poll(server.getTickCount()).ifPresent(launch -> send(server, launch));
    }

    /** Called once a real milestone is {@code COMPLETED}; a tutorial sandbox progression never launches. */
    public static void milestoneCompleted(MinecraftServer server, long progressionId, String milestoneKey, UUID actor) {
        if (TutorialSandbox.isSandboxId(progressionId)) {
            return;
        }
        ProgressionModel model = ProgressionModels.current(server);
        Component team = teamName(server, actor);
        int stage = Optional.ofNullable(model.milestones().get(milestoneKey)).map(ProgressionModel.Rule::stage).orElse(1);
        offer(new Launch(milestoneKey, language -> label(team,
                WebsiteText.of(ProgressionModels.current(server).titleOf(milestoneKey, language))), stage));
    }

    /** A name or an operator's text, shown as typed. */
    public static Component raw(String text) {
        return Component.translatable("station.arffornia.capsule.text", text);
    }

    public static Component label(Component team, Component milestone) {
        return Component.translatable("station.arffornia.capsule.label", team,
                milestone.copy().withStyle(ChatFormatting.GOLD));
    }

    public static boolean offer(Launch launch) {
        boolean queued = QUEUE.offer(launch);
        if (!queued) {
            Arffornia.LOGGER.debug("Capsule launch for {} dropped: {} already waiting", launch.name(), CAPACITY);
        }
        return queued;
    }

    public static List<Launch> waiting() {
        return QUEUE.waiting();
    }

    public static void clear() {
        QUEUE.clear();
    }

    private static Component teamName(MinecraftServer server, UUID actor) {
        if (ModList.get().isLoaded("ftbteams")) {
            Optional<String> party = FTBTeamsParty.name(actor);
            if (party.isPresent()) {
                return raw(party.get());
            }
        }
        ServerPlayer player = server.getPlayerList().getPlayer(actor);
        if (player != null) {
            return player.getDisplayName();
        }
        return Optional.ofNullable(server.getProfileCache())
                .flatMap(cache -> cache.get(actor))
                .map(profile -> raw(profile.getName()))
                .orElseGet(() -> Component.translatable("station.arffornia.capsule.someone"));
    }

    /** The placed station's capsule line, when the station is placed and its manifest has a tether. */
    public static Optional<Line> line(MinecraftServer server) {
        Optional<PlacedZones.Placed> placed = PlacedZones.get(server).find(StationConfig.zone());
        if (placed.isEmpty()) {
            return Optional.empty();
        }
        ServerLevel level = server.getLevel(placed.get().dimension());
        Optional<ZoneManifest.Tether> tether = ZonePlacer.manifest(server, placed.get().zone()).flatMap(ZoneManifest::tether);
        if (level == null || tether.isEmpty()) {
            return Optional.empty();
        }
        var anchor = placed.get().anchor();
        return Optional.of(new Line(level, tether.get().axis(anchor), tether.get().sections(anchor), tether.get().launch(anchor), tether.get().summitY(anchor)));
    }

    /** The players of the station's dimension within {@link #RANGE} of the tether, from its base to its summit. */
    public static List<ServerPlayer> recipients(Line line) {
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer player : line.level().players()) {
            if (distanceToTether(line, player.position()) <= RANGE) {
                near.add(player);
            }
        }
        return near;
    }

    static double distanceToTether(Line line, Vec3 pos) {
        double y = Math.max(line.axis().y, Math.min(line.summitY(), pos.y));
        return pos.distanceTo(new Vec3(line.axis().x, y, line.axis().z));
    }

    private static void send(MinecraftServer server, Launch launch) {
        Optional<Line> found = line(server);
        if (found.isEmpty()) {
            Arffornia.LOGGER.debug("Capsule launch for {} skipped: no placed station with a tether", launch.name());
            return;
        }
        Line line = found.get();
        for (ServerPlayer player : recipients(line)) {
            PacketDistributor.sendToPlayer(player, new ClientboundCapsuleLaunchPacket(line.axis().x, line.axis().z, line.sections(), line.launch().x, line.launch().y,
                    line.launch().z, line.summitY(), launch.stage(), launch.label().apply(player.clientInformation().language())));
        }
    }
}
