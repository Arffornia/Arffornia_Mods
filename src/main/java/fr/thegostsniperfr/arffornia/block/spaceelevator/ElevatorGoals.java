package fr.thegostsniperfr.arffornia.block.spaceelevator;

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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Decides what a Space Elevator's goal tab shows: the team's open target, or the milestones it can target next. Every
 * open Elevator of a team follows the team's progression, so nobody looks at a goal that is already delivered. Call on
 * the server thread.
 */
public final class ElevatorGoals {
    private ElevatorGoals() {
    }

    public static void open(ServerPlayer player, SpaceElevatorBlockEntity elevator) {
        MinecraftServer server = player.server;
        long progressionId = elevator.getLinkedProgressionId();
        if (TutorialSandbox.isEnding(progressionId)) {
            return;
        }
        if (lacksTargetId(server, progressionId)) {
            Progressions.refreshProgression(server, progressionId).whenCompleteAsync((ignored, error) -> openNow(player, elevator), server);
        } else {
            openNow(player, elevator);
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
        load(player, elevator, goal -> {
            if (!player.hasDisconnected() && !elevator.isRemoved()) {
                elevator.launch(player);
            }
        });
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
            ProgressionModel model = ProgressionModels.current(server);
            show(elevator, ElevatorGoal.choose(progression.map(known -> model.nextGoals(known, ElevatorGoal.MAX_NEXT)).orElseGet(List::of).stream()
                    .map(key -> new ElevatorGoal.Next(key, model.titleOf(key, language), model.milestones().get(key).icon())).toList()), shown);
            return;
        }
        Integer targetId = progression.get().currentMilestoneId();
        if (targetId == null) {
            show(elevator, ElevatorGoal.target(null), shown);
            return;
        }
        ProgressionBackends.get().fetchMilestoneDetails(targetId, language).exceptionally(error -> null).thenAcceptAsync(details -> {
            if (elevator.isRemoved()) {
                return;
            }
            boolean isCurrent = Progressions.find(server, progressionId)
                    .filter(now -> now.hasOpenTarget() && targetId.equals(now.currentMilestoneId())).isPresent();
            if (isCurrent) {
                // A website that just went down must not take a goal the team can still deliver away.
                MilestoneDetails known = elevator.getCachedMilestoneDetails();
                show(elevator, ElevatorGoal.target(details == null && known != null && known.id() == targetId ? known : details), shown);
            } else {
                load(player, elevator, shown);
            }
        }, server);
    }

    private static void show(SpaceElevatorBlockEntity elevator, ElevatorGoal goal, Consumer<ElevatorGoal> shown) {
        elevator.setCachedMilestoneDetails(goal.details());
        shown.accept(goal);
    }
}
