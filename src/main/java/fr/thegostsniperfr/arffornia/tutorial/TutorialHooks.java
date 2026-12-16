package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * What the engine tells the rest of the mod: the client UI (tracker, highlights, toasts, cards), telemetry and
 * metrics (spec 023 work items 5 and 11) plug in here with {@link Tutorials#addHooks}. Called on the server thread.
 */
public interface TutorialHooks {
    enum LeaveReason {
        LEAVE,
        DISCONNECT,
        SERVER_STOP,
        SKIP_TUTORIAL,
        REPLACED
    }

    default void started(TutorialSession session, ServerPlayer player, boolean resumed) {
    }

    default void stepEntered(TutorialSession session, ServerPlayer player, TutorialStep step) {
    }

    default void stepDone(TutorialSession session, TutorialStep step, boolean skipped, long millis) {
    }

    /** A member joined or left a session that keeps running: who leads its plot may have changed. */
    default void membersChanged(TutorialSession session) {
    }

    /** The session goes back from step {@code from} to {@code to} (a step back or a restart), before {@code to} starts. */
    default void rewound(TutorialSession session, int from, int to) {
    }

    default void left(TutorialDef def, ServerPlayer player, String stepId, LeaveReason reason) {
    }

    default void completed(TutorialSession session, ServerPlayer player, long millis) {
    }

    default void tipShown(ServerPlayer player, TutorialDef def, TutorialStep tip) {
    }

    /** A {@link TutorialFormat.Action#client() client} action to draw; {@code session} is null for a tip. */
    default void clientAction(ServerPlayer player, @Nullable TutorialSession session, TutorialAction action) {
    }

    /** The player's place in the queue for a plot changed: 1 is next, 0 means they left the queue. */
    default void queued(ServerPlayer player, TutorialDef def, int position) {
    }

    /** A plot is ready for the head of the queue: {@code Go now} or {@code Later} within {@code seconds}. */
    default void roomReady(ServerPlayer player, TutorialDef def, int seconds) {
    }

    /** {@code /tutorial} without arguments: true when this hook opened the tutorial menu, so the chat list is not needed. */
    default boolean openMenu(ServerPlayer player) {
        return false;
    }
}
