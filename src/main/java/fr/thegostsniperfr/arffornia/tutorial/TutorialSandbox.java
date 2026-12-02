package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * The sandbox progression of a plot (spec 023 D2): targeting and delivering inside the tutorial dimension go to the
 * session, never to the real progression or the website, and still fire the triggers the tutorial waits for.
 */
public final class TutorialSandbox {
    private TutorialSandbox() {
    }

    public static boolean applies(ServerPlayer player) {
        return TutorialDimension.isIn(player);
    }

    /** Targets a milestone in the player's session; false when they have none. */
    public static boolean target(ServerPlayer player, @Nullable String milestoneKey) {
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID());
        if (session.isEmpty()) {
            return false;
        }
        session.get().sandboxTarget(milestoneKey);
        if (milestoneKey != null) {
            TriggerBus.fire(player, TriggerEvent.of("milestone_targeted", Map.of("milestone", milestoneKey)));
        }
        return true;
    }

    public static MilestoneResult deliver(ServerPlayer player, String milestoneKey) {
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID());
        if (session.isEmpty()) {
            return MilestoneResult.NO_PROGRESSION;
        }
        if (!session.get().sandboxDeliver(milestoneKey)) {
            return MilestoneResult.ALREADY_DONE;
        }
        TriggerBus.fire(player, TriggerEvent.of("milestone_delivered", Map.of("milestone", milestoneKey, "all", false)));
        return MilestoneResult.COMPLETED;
    }
}
