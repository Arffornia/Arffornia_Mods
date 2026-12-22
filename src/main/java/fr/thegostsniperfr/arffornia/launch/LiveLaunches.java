package fr.thegostsniperfr.arffornia.launch;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.config.LaunchConfig;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.crate.StageKeyLedger;
import fr.thegostsniperfr.arffornia.launch.LaunchLedger.Launch;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket.Flight;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Spec 033, live launch: progress a team really made is announced in chat, then seen in the sky by everyone online, once.
 * It waits for the team to be online, and teams that finish close together share one launch ({@link LaunchLedger}).
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class LiveLaunches {
    private static final int CHECK_TICKS = 20;

    /** What one team shows in a launch: everything it completed since its last one. */
    private record TeamLaunch(long progression, Optional<String> team, List<String> milestones, int openedStage) {
    }

    private LiveLaunches() {
    }

    /** Called with each newly stored state of a progression; the first state known of it is not progress. */
    public static void progressed(MinecraftServer server, ProgressionSnapshot before, ProgressionSnapshot after) {
        if (!LaunchConfig.ENABLED.get() || !isReal(after) || !before.isKeyedStateKnown() || !after.isKeyedStateKnown()) {
            return;
        }
        LaunchLedger ledger = LaunchLedger.get(server);
        int openedStage = after.openStage() > Math.max(1, before.openStage()) ? after.openStage() : 0;
        Optional<String> team = teamName(server, after.id());
        for (String takenBack : before.completedKeys()) {
            if (!after.isCompleted(takenBack)) {
                ledger.cancel(after.id(), milestoneId(takenBack));
            }
        }
        if (LaunchConfig.TRIGGER.get() == LaunchConfig.Trigger.MILESTONE) {
            for (String milestone : new TreeSet<>(after.completedKeys())) {
                if (!before.isCompleted(milestone)) {
                    ledger.offer(new Launch(after.id(), milestoneId(milestone), Optional.of(milestone), 0, team));
                }
            }
        }
        if (openedStage > 0) {
            ledger.offer(new Launch(after.id(), "stage:" + openedStage, Optional.empty(), openedStage, team));
        }
    }

    /** True when the stage this progression opened will be shown by its launch, so its Elevator waits for it. */
    public static boolean holdsStage(MinecraftServer server, ProgressionSnapshot snapshot) {
        return LaunchConfig.ENABLED.get() && LaunchLedger.get(server).waiting().stream()
                .anyMatch(launch -> launch.progression() == snapshot.id() && launch.openedStage() == snapshot.openStage());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % CHECK_TICKS == 0 && LaunchConfig.ENABLED.get()) {
            tick(event.getServer());
        }
    }

    static void tick(MinecraftServer server) {
        LaunchLedger ledger = LaunchLedger.get(server);
        if (ledger.waiting().isEmpty()) {
            return;
        }
        Set<Long> present = new TreeSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!TutorialDimension.isIn(player)) {
                present.add(player.getData(ModAttachments.ACTIVE_PROGRESSION));
            }
        }
        LaunchLedger.Step step = ledger.tick(server.overworld().getGameTime(), LaunchConfig.COUNTDOWN_SECONDS.get() * 20,
                LaunchConfig.SPACING_SECONDS.get() * 20, present::contains);
        switch (step.event()) {
            case NONE -> {
            }
            case ANNOUNCE -> announce(server, byTeam(step.launches()));
            case LAUNCH -> {
                // Written before anyone sees it: after a crash, a launch may be lost but never plays twice.
                server.overworld().getDataStorage().save();
                launch(server, byTeam(step.launches()));
            }
        }
    }

    private static List<TeamLaunch> byTeam(List<Launch> launches) {
        Map<Long, TeamLaunch> teams = new LinkedHashMap<>();
        for (Launch launch : launches) {
            teams.merge(launch.progression(),
                    new TeamLaunch(launch.progression(), launch.team(), launch.milestone().stream().toList(), launch.openedStage()),
                    (a, b) -> {
                        List<String> milestones = new ArrayList<>(a.milestones());
                        milestones.addAll(b.milestones());
                        return new TeamLaunch(a.progression(), b.team().or(a::team), milestones, Math.max(a.openedStage(), b.openedStage()));
                    });
        }
        return List.copyOf(teams.values());
    }

    private static void announce(MinecraftServer server, List<TeamLaunch> teams) {
        boolean hasStation = PlacedZones.get(server).find(StationConfig.zone()).isPresent();
        int seconds = LaunchConfig.COUNTDOWN_SECONDS.get();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Component first = teamLabel(teams.getFirst().team());
            var line = teams.size() == 1
                    ? ServerLang.translatable("chat.arffornia.launch.soon", first, progressLabel(server, teams.getFirst(), language(player)), seconds)
                    : ServerLang.translatable("chat.arffornia.launch.soon_many", first, teams.size() - 1, seconds);
            line.withStyle(ChatFormatting.GRAY);
            if (hasStation && !TutorialDimension.isIn(player)) {
                line.append(" ").append(ServerLang.translatable("chat.arffornia.launch.watch").withStyle(style -> style
                        .withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/station"))));
            }
            player.sendSystemMessage(line);
        }
    }

    private static void launch(MinecraftServer server, List<TeamLaunch> teams) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, packetFor(server, player, teams));
        }
        for (TeamLaunch team : teams) {
            if (team.openedStage() > 0) {
                SpaceElevatorBlockEntity.stageOpened(server, team.progression(), team.openedStage());
            }
        }
        Arffornia.LOGGER.info("Live launch for progression(s) {}", teams.stream().map(TeamLaunch::progression).toList());
    }

    private static ClientboundLiveLaunchPacket packetFor(MinecraftServer server, ServerPlayer player, List<TeamLaunch> teams) {
        List<Flight> flights = teams.stream().limit(ClientboundLiveLaunchPacket.MAX_FLIGHTS)
                .map(team -> flight(server, player, team)).toList();
        return new ClientboundLiveLaunchPacket(LaunchConfig.LOOK.get(), flights, teams.size() - flights.size());
    }

    private static Flight flight(MinecraftServer server, ServerPlayer player, TeamLaunch team) {
        return flight(player, teamLabel(team.team()), progressLabel(server, team, language(player)),
                PlacedElevators.get(server).first(team.progression()));
    }

    /** What {@code player} may learn of where {@code elevator} stands: its place only when their client already has its chunk. */
    static Flight flight(ServerPlayer player, Component team, Component progress, Optional<GlobalPos> elevator) {
        if (elevator.isEmpty() || elevator.get().dimension() != player.level().dimension()) {
            return new Flight(team, progress, Optional.empty(), Optional.empty());
        }
        var pos = elevator.get().pos();
        boolean seesChunk = player.serverLevel().getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false).contains(player);
        return seesChunk
                ? new Flight(team, progress, Optional.empty(), Optional.of(pos))
                : new Flight(team, progress, Optional.of(LaunchBearing.step(player.getX(), player.getZ(), pos.getX() + 0.5, pos.getZ() + 0.5)), Optional.empty());
    }

    private static Component teamLabel(Optional<String> team) {
        return team.<Component>map(name -> ServerLang.translatable("chat.arffornia.launch.team", name))
                .orElseGet(() -> ServerLang.translatable("chat.arffornia.launch.solo"));
    }

    private static Component progressLabel(MinecraftServer server, TeamLaunch team, String language) {
        if (team.openedStage() > 0) {
            return ServerLang.translatable("chat.arffornia.launch.stage", team.openedStage());
        }
        Component title = WebsiteText.of(ProgressionModels.current(server).titleOf(team.milestones().getLast(), language));
        int others = team.milestones().size() - 1;
        return others == 0 ? title : ServerLang.translatable("chat.arffornia.launch.milestones", title, others);
    }

    /** The party as it is now, read from the roster so an absent team still has its name. */
    private static Optional<String> teamName(MinecraftServer server, long progression) {
        if (!ModList.get().isLoaded("ftbteams")) {
            return Optional.empty();
        }
        return StageKeyLedger.get(server).roster(progression).flatMap(StageKeyLedger.Roster::partyId).flatMap(FTBTeamsParty::partyName);
    }

    private static String milestoneId(String milestone) {
        return "milestone:" + milestone;
    }

    private static String language(ServerPlayer player) {
        return player.clientInformation().language();
    }

    private static boolean isReal(ProgressionSnapshot snapshot) {
        return snapshot.id() != ModAttachments.NO_PROGRESSION && !snapshot.retired() && !TutorialSandbox.isSandboxId(snapshot.id());
    }
}
