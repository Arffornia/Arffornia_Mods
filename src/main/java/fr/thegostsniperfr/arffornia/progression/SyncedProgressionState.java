package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.Set;

/**
 * The local player's progression as last synced by the server. Client side only in practice, kept free of client
 * classes so the payload handler can live in common code.
 */
public final class SyncedProgressionState {
    private static final ProgressionSnapshot NONE = new ProgressionSnapshot(ModAttachments.NO_PROGRESSION, Set.of(), null, false);
    private static final ClientboundUpdateTargetNamePacket NO_GOAL =
            ClientboundUpdateTargetNamePacket.milestone(Component.translatable("hud.arffornia.target.error"));
    private static volatile ProgressionSnapshot current = NONE;
    private static volatile ClientboundUpdateTargetNamePacket goal = NO_GOAL;

    private static final Component AT_THE_QUAY = Component.translatable("hud.arffornia.target.at_quay");
    private static volatile Component whereToDeliver = AT_THE_QUAY;
    private static volatile Optional<ClientboundTourGoalsPacket.Tour> tour = Optional.empty();

    private SyncedProgressionState() {
    }

    public static ProgressionSnapshot get() {
        return current;
    }

    public static void set(ProgressionSnapshot snapshot) {
        current = snapshot;
    }

    /** The HUD's goal line. */
    public static ClientboundUpdateTargetNamePacket goal() {
        return goal;
    }

    public static void setGoal(ClientboundUpdateTargetNamePacket shown) {
        goal = shown;
    }

    /**
     * Whether the site's next build step waits: the team can deliver and has not delivered anything yet, so its first
     * goal is the one thing to do. False while the team's state is not known, and for another team's site.
     */
    public static boolean isFirstGoalDue(long siteTeam, int phase) {
        return phase >= ElevatorPhases.DELIVERY_PHASE && phase < ElevatorPhases.LAST && current.id() == siteTeam && !TutorialSandbox.isSandboxId(siteTeam)
                && current.openStage() != ProgressionSnapshot.UNKNOWN_STAGE && current.completedKeys().isEmpty() && current.completedMilestones().isEmpty();
    }

    /** Where the goal line tells to bring the goal's items. */
    public static Component whereToDeliver() {
        return whereToDeliver;
    }

    /** A made-up world that brings the items another way says so; null for the quay. */
    public static void setWhereToDeliver(@Nullable Component where) {
        whereToDeliver = where == null ? AT_THE_QUAY : where;
    }

    /** The goals of the tutorial plot the player is in; empty in the real world. */
    public static Optional<ClientboundTourGoalsPacket.Tour> tour() {
        return tour;
    }

    public static void setTour(Optional<ClientboundTourGoalsPacket.Tour> shown) {
        tour = shown;
    }

    public static void clear() {
        tour = Optional.empty();
        whereToDeliver = AT_THE_QUAY;
        current = NONE;
        goal = NO_GOAL;
    }
}
