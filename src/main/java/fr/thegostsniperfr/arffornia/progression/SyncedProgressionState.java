package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import net.minecraft.network.chat.Component;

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

    /** The goals of the tutorial plot the player is in; empty in the real world. */
    public static Optional<ClientboundTourGoalsPacket.Tour> tour() {
        return tour;
    }

    public static void setTour(Optional<ClientboundTourGoalsPacket.Tour> shown) {
        tour = shown;
    }

    public static void clear() {
        tour = Optional.empty();
        current = NONE;
        goal = NO_GOAL;
    }
}
