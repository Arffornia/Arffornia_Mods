package fr.thegostsniperfr.arffornia.progression.web;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorGoals;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Targets a milestone by key for a player, from the in-game progression page. The server checks rule 3 on its copy
 * of the model and of the progression before asking the website, which checks it again.
 */
public final class TargetMilestones {
    private TargetMilestones() {
    }

    /** Call on the server thread. Completes with true once the website accepted and the progression was re-read. */
    public static CompletableFuture<Boolean> request(ServerPlayer player, @Nullable String milestoneKey) {
        if (TutorialSandbox.applies(player)) {
            return CompletableFuture.completedFuture(TutorialSandbox.target(player, milestoneKey));
        }
        MinecraftServer server = player.server;
        long progressionId = Progressions.activeProgressionOf(player);
        Optional<ProgressionSnapshot> progression = progressionId == ModAttachments.NO_PROGRESSION
                ? Optional.empty() : Progressions.find(server, progressionId);
        if (progression.isEmpty() || progression.get().retired()) {
            return CompletableFuture.completedFuture(false);
        }
        if (milestoneKey != null && !ServerPayloadChecks.canTarget(ProgressionModels.current(server), progression.get(), milestoneKey)) {
            Arffornia.LOGGER.info("Refused target {} for {}: not available", milestoneKey, player.getName().getString());
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<Boolean> sent = milestoneKey == null
                ? ProgressionBackends.get().setTargetMilestone(player.getUUID(), null)
                : ProgressionBackends.get().setTargetMilestoneKey(player.getUUID(), milestoneKey);
        return sent.exceptionally(error -> false).thenComposeAsync(accepted -> {
            if (!accepted) {
                return CompletableFuture.completedFuture(false);
            }
            Progressions.recordTarget(server, progressionId, milestoneKey);
            if (milestoneKey != null && !player.isRemoved()) {
                TriggerBus.fire(player, TriggerEvent.of("milestone_targeted", Map.of("milestone", milestoneKey)));
            }
            return Progressions.refreshPlayer(player)
                    .thenComposeAsync(ignored -> ElevatorGoals.lacksTargetId(server, progressionId)
                            ? Progressions.refreshProgression(server, progressionId) : CompletableFuture.completedFuture(null), server)
                    .handle((ignored, error) -> true);
        }, server);
    }
}
