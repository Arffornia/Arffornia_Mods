package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.api.ApiText;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos.MilestoneDetails;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ClientboundElevatorGoalPacket;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Decides what a Space Elevator's goal tab shows: the team's open target, or the milestones it can target next. Every
 * open Elevator of a team follows the team's progression, so nobody looks at a goal that is already delivered. Call on
 * the server thread.
 */
public final class ElevatorGoals {
    private static final int READ_AGAIN_TICKS = 1200, TRY_AGAIN_TICKS = 100;
    /** By post, then by whether the text is French: the client names its language, so its own word would be no limit. Server thread only. */
    private static final Map<SpaceElevatorBlockEntity, Map<Boolean, Read>> READS = new WeakHashMap<>();

    private record Read(int id, int tick, CompletableFuture<MilestoneDetails> details) {
        /** A read under way or failed is good for a shorter while. */
        boolean isFresh(int now) {
            return now - tick < (details.getNow(null) != null ? READ_AGAIN_TICKS : TRY_AGAIN_TICKS);
        }
    }

    /** The last time the website was asked for the row id of {@code target}, by post. Server thread only. */
    private static final Map<SpaceElevatorBlockEntity, IdRead> ID_READS = new WeakHashMap<>();

    private record IdRead(String target, int tick, CompletableFuture<Void> done) {
    }

    private ElevatorGoals() {
    }

    public static void open(ServerPlayer player, SpaceElevatorBlockEntity elevator) {
        long progressionId = elevator.getLinkedProgressionId();
        if (TutorialSandbox.isEnding(progressionId)) {
            return;
        }
        withTargetId(player.server, elevator, () -> openNow(player, elevator));
    }

    /** Runs {@code then} once the website was asked for the id of the team's goal, whatever it answered; asked once for uses close together. */
    private static void withTargetId(MinecraftServer server, SpaceElevatorBlockEntity elevator, Runnable then) {
        long progressionId = elevator.getLinkedProgressionId();
        if (lacksTargetId(server, progressionId)) {
            String target = String.valueOf(Progressions.find(server, progressionId).orElseThrow().targetKey());
            IdRead last = ID_READS.get(elevator);
            if (last == null || !last.target().equals(target) || server.getTickCount() - last.tick() >= TRY_AGAIN_TICKS) {
                last = new IdRead(target, server.getTickCount(), Progressions.refreshProgression(server, progressionId));
                ID_READS.put(elevator, last);
            }
            last.done().whenCompleteAsync((ignored, error) -> then.run(), server);
        } else {
            then.run();
        }
    }

    private static void openNow(ServerPlayer player, SpaceElevatorBlockEntity elevator) {
        if (elevator.isRemoved()) {
            return;
        }
        load(player, elevator, goal -> {
            if (!player.hasDisconnected()) {
                player.openMenu(elevator, buf -> SpaceElevatorMenu.writeOpenData(buf, elevator.getBlockPos(), goal));
            }
        });
    }

    /** The launch post was pulled: hands the goal in without any screen, once its details are known. */
    public static void launch(ServerPlayer player, SpaceElevatorBlockEntity elevator) {
        withTargetId(player.server, elevator, () -> load(player, elevator, goal -> {
            if (player.hasDisconnected() || elevator.isRemoved()) {
                return;
            }
            if (goal.kind() == ElevatorGoal.Kind.UNAVAILABLE) {
                player.sendSystemMessage(Component.translatable("chat.arffornia.space_elevator.goal_unread").withStyle(ChatFormatting.YELLOW));
            } else if (!elevator.areRequirementsMet(goal.details())) {
                // The goal changed between the crane's last load and this pull: the screen shows what it asks for.
                openNow(player, elevator);
            } else {
                elevator.launch(player);
            }
        }));
    }

    /** Sends the current goal to every player who has an Elevator of {@code progressionId} open. */
    public static void refreshOpen(MinecraftServer server, long progressionId) {
        SpaceElevatorBlockEntity.loaded(server, progressionId).ifPresent(SpaceElevatorBlockEntity::refreshQuay);
        if (lacksTargetId(server, progressionId)) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            refresh(player, progressionId);
        }
    }

    /** What {@code player}'s open Elevator proposed was refused: propose again. The rest of the team saw no change. */
    public static void proposeAgain(ServerPlayer player) {
        long progressionId = Progressions.activeProgressionOf(player);
        if (Progressions.find(player.server, progressionId).filter(ProgressionSnapshot::hasOpenTarget).isEmpty()) {
            refresh(player, progressionId);
        }
    }

    private static void refresh(ServerPlayer player, long progressionId) {
        if (player.containerMenu instanceof SpaceElevatorMenu menu && menu.blockEntity.getLinkedProgressionId() == progressionId) {
            load(player, menu.blockEntity, goal -> {
                if (player.containerMenu == menu) {
                    menu.showGoal(goal);
                    PacketDistributor.sendToPlayer(player, new ClientboundElevatorGoalPacket(menu.containerId, goal));
                }
            });
        }
    }

    /**
     * True between the website accepting a target and the refresh that reads its row id, which the milestone's details
     * are asked by.
     */
    public static boolean lacksTargetId(MinecraftServer server, long progressionId) {
        return Progressions.find(server, progressionId)
                .filter(progression -> progression.hasOpenTarget() && progression.currentMilestoneId() == null).isPresent();
    }

    private static void load(ServerPlayer player, SpaceElevatorBlockEntity elevator, Consumer<ElevatorGoal> shown) {
        MinecraftServer server = player.server;
        long progressionId = elevator.getLinkedProgressionId();
        String language = player.clientInformation().language();
        if (TutorialSandbox.isSandboxId(progressionId)) {
            show(elevator, TutorialSandbox.sessionOf(progressionId).flatMap(TutorialSandbox::openTarget)
                    .map(milestone -> ElevatorGoal.target(milestone.details(language))).orElseGet(ElevatorGoal::tour), shown);
            return;
        }
        Optional<ProgressionSnapshot> progression = Progressions.find(server, progressionId);
        if (progression.isEmpty() || !progression.get().hasOpenTarget()) {
            show(elevator, ElevatorGoal.choose(progression.map(known -> next(server, known, language)).orElseGet(List::of)), shown);
            return;
        }
        Integer targetId = progression.get().currentMilestoneId();
        if (targetId == null) {
            show(elevator, ElevatorGoal.target(null, next(server, progression.get(), language)), shown);
            return;
        }
        details(server, elevator, targetId, language).thenAcceptAsync(details -> {
            if (elevator.isRemoved()) {
                return;
            }
            Optional<ProgressionSnapshot> current = Progressions.find(server, progressionId)
                    .filter(now -> now.hasOpenTarget() && targetId.equals(now.currentMilestoneId()));
            if (current.isPresent()) {
                // A website that just went down must not take a goal the team can still deliver away.
                MilestoneDetails known = elevator.getCachedMilestoneDetails();
                show(elevator, ElevatorGoal.target(details == null && known != null && known.id() == targetId ? known : details,
                        next(server, current.get(), language)), shown);
            } else {
                load(player, elevator, shown);
            }
        }, server);
    }

    /** From the last read while it is fresh: every use of the post comes here, and all teams share the website's limit. */
    private static CompletableFuture<MilestoneDetails> details(MinecraftServer server, SpaceElevatorBlockEntity elevator, int id, String language) {
        Map<Boolean, Read> reads = READS.computeIfAbsent(elevator, post -> new HashMap<>());
        boolean isFrench = "fr".equals(ApiText.toApiLocale(language));
        Read last = reads.get(isFrench);
        if (last == null || last.id() != id || !last.isFresh(server.getTickCount())) {
            last = new Read(id, server.getTickCount(), ProgressionBackends.get().fetchMilestoneDetails(id, language).exceptionally(error -> null));
            reads.put(isFrench, last);
        }
        return last.details();
    }

    /** What the team can target instead of its present goal, if it has one. */
    private static List<ElevatorGoal.Next> next(MinecraftServer server, ProgressionSnapshot progression, String language) {
        ProgressionModel model = ProgressionModels.current(server);
        return model.nextGoals(progression, ElevatorGoal.MAX_NEXT + 1).stream().filter(key -> !progression.hasOpenTarget() || !key.equals(progression.targetKey()))
                .limit(ElevatorGoal.MAX_NEXT).map(key -> {
                    ProgressionModel.Rule rule = model.milestones().get(key);
                    return new ElevatorGoal.Next(key, model.titleOf(key, language), rule.icon(), rule.unlocks(), rule.deliver());
                }).toList();
    }

    private static void show(SpaceElevatorBlockEntity elevator, ElevatorGoal goal, Consumer<ElevatorGoal> shown) {
        elevator.setCachedMilestoneDetails(goal.details());
        shown.accept(goal);
    }
}
