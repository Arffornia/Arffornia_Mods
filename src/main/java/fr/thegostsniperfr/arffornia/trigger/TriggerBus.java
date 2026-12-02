package fr.thegostsniperfr.arffornia.trigger;

import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one place game events become typed triggers (spec 023 Architecture). Hooks in the game publish here; the
 * tutorial engine and the achievement engine (024) subscribe. Call on the server thread.
 */
public final class TriggerBus {
    public interface Listener {
        /** Whether this listener wants the trigger at all, so busy events nobody reads cost a lookup. */
        boolean listens(String trigger);

        void on(ServerPlayer player, TriggerEvent event);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private TriggerBus() {
    }

    public static void subscribe(Listener listener) {
        if (!LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static boolean listens(String trigger) {
        for (Listener listener : LISTENERS) {
            if (listener.listens(trigger)) {
                return true;
            }
        }
        return false;
    }

    public static void fire(ServerPlayer player, TriggerEvent event) {
        for (Listener listener : LISTENERS) {
            if (listener.listens(event.trigger())) {
                listener.on(player, event);
            }
        }
    }

    /** Fires a trigger for every online player of a progression (team events, machines). */
    public static void fireForProgression(MinecraftServer server, long progressionId, TriggerEvent event) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (Progressions.activeProgressionOf(player) == progressionId) {
                fire(player, event);
            }
        }
    }
}
