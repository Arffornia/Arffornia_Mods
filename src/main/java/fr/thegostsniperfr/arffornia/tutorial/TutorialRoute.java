package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

/**
 * The one place in the world a step points at now (spec 023 Guide). A step's block highlights are its stops in order:
 * the shown one is the last whose {@code when} holds for a member, so the outline and the trail follow what the
 * party holds and never lead to a place where nothing can be done yet.
 */
public final class TutorialRoute {
    static final String REPLACE = "replace";

    private TutorialRoute() {
    }

    static boolean isStop(TutorialAction action) {
        if (!"highlight".equals(action.type())) {
            return false;
        }
        JsonObject target = action.args().getAsJsonObject("target");
        return target.has("block") || target.has("area");
    }

    /** The stop the party is at, among the current step's block highlights; empty for a step that names no block. */
    public static Optional<TutorialAction> current(TutorialSession session, MinecraftServer server) {
        List<ServerPlayer> members = session.online(server);
        return session.step().onEnter().stream().filter(TutorialRoute::isStop)
                .filter(stop -> !stop.args().has("when") || members.stream()
                        .anyMatch(member -> holds(stop.args().getAsJsonArray("when"), session, member)))
                .reduce((earlier, later) -> later);
    }

    private static boolean holds(JsonArray when, TutorialSession session, ServerPlayer member) {
        return Conditions.all(when, session.def().key(), Tutorials.context(member));
    }

    /** Shows the current stop to {@code players}, who have none on screen (a step start, a friend joining). */
    static void show(TutorialSession session, List<ServerPlayer> players, MinecraftServer server) {
        session.routeStop = current(session, server).orElse(null);
        send(session, players);
    }

    /** Moves every member's highlight when what the party holds changed the stop. */
    static void follow(TutorialSession session, MinecraftServer server) {
        TutorialAction stop = current(session, server).orElse(null);
        if (stop != session.routeStop) {
            session.routeStop = stop;
            send(session, session.online(server));
        }
    }

    private static void send(TutorialSession session, List<ServerPlayer> players) {
        if (session.routeStop == null) {
            return;
        }
        JsonObject args = session.routeStop.args().deepCopy();
        args.remove("when");
        args.addProperty(REPLACE, true);
        TutorialAction shown = new TutorialAction("highlight", args);
        players.forEach(player -> Tutorials.hooks().forEach(hook -> hook.clientAction(player, session, shown)));
    }
}
