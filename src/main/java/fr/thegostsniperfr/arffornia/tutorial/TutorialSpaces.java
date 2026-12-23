package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

/**
 * Where instanced tutorials run: the tutorial dimension and its plots. The engine asks; the implementation keeps the
 * inventories safe and the plots isolated.
 */
public interface TutorialSpaces {
    /** A plot handed to one session. */
    interface Plot {
        int index();

        BlockPos origin();

        ServerLevel level();

        /** The controller of the finished Space Elevator that stands behind the plot, if its template has one. */
        Optional<BlockPos> tower();
    }

    /** What happened to a player asking for a plot. */
    sealed interface Entry {
        record Entered(Plot plot) implements Entry {
        }

        record Queued(int position) implements Entry {
        }

        record Refused(String reason) implements Entry {
        }
    }

    /** Gives the session a plot and moves the owner in, or queues the owner. */
    Entry open(TutorialSession session, ServerPlayer owner);

    /** Moves a member who joins a running session into its plot. */
    boolean join(TutorialSession session, ServerPlayer player);

    /**
     * Gives a member their inventory back. {@code goHome} also sends them back where they were; without it (a
     * disconnect, a server stop) the way home waits for the next login.
     */
    void exit(TutorialSession session, ServerPlayer player, boolean goHome);

    /** The session ended: the plot is reset, or held for a while when its members only disconnected. */
    void close(TutorialSession session, boolean membersOffline);

    /**
     * Restores the session's plot to its first state and brings the members back to the arrival, for a restart or a
     * step back; false when this space cannot, and nothing changed.
     */
    default boolean rebuild(TutorialSession session, List<ServerPlayer> members) {
        return false;
    }

    /** {@code Go now}: a queued player takes the plot offered to them; false when none is offered. */
    default boolean accept(ServerPlayer player) {
        return false;
    }

    /** Tips are for the real world: none while the player is in a plot. */
    default boolean allowsTips(ServerPlayer player) {
        return true;
    }

    /** None: instanced tutorials cannot start. */
    TutorialSpaces NONE = new TutorialSpaces() {
        @Override
        public Entry open(TutorialSession session, ServerPlayer owner) {
            return new Entry.Refused("no tutorial space");
        }

        @Override
        public boolean join(TutorialSession session, ServerPlayer player) {
            return false;
        }

        @Override
        public void exit(TutorialSession session, ServerPlayer player, boolean goHome) {
        }

        @Override
        public void close(TutorialSession session, boolean membersOffline) {
        }
    };
}
