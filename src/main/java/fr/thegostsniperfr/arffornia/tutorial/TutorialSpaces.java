package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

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

    /** Restores a member's inventory and sends them back where they were. */
    void exit(TutorialSession session, ServerPlayer player);

    /** The session ended: the plot is freed and reset. */
    void close(TutorialSession session);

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
        public void exit(TutorialSession session, ServerPlayer player) {
        }

        @Override
        public void close(TutorialSession session) {
        }
    };
}
