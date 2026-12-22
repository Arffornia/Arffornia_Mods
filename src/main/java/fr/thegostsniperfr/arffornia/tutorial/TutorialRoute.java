package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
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
    /** A target in the real world: the Space Elevator of the member's team, wherever it stands. */
    static final String TEAM_BLOCK = "team_block";

    private TutorialRoute() {
    }

    static boolean isStop(TutorialAction action) {
        if (!"highlight".equals(action.type())) {
            return false;
        }
        JsonObject target = action.args().getAsJsonObject("target");
        return target.has("block") || target.has("area") || target.has(TEAM_BLOCK);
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
        players.forEach(player -> session.routeShown.remove(player.getUUID()));
        follow(session, server);
    }

    /** Moves a member's highlight when the party's stop, or the block it stands for, is no longer the one shown. */
    static void follow(TutorialSession session, MinecraftServer server) {
        Optional<TutorialAction> stop = current(session, server);
        if (stop.isEmpty()) {
            session.routeShown.clear();
            return;
        }
        for (ServerPlayer member : session.online(server)) {
            JsonObject args = shownTo(member, stop.get());
            if (!args.equals(session.routeShown.put(member.getUUID(), args))) {
                TutorialAction shown = new TutorialAction("highlight", args);
                Tutorials.hooks().forEach(hook -> hook.clientAction(member, session, shown));
            }
        }
    }

    private static JsonObject shownTo(ServerPlayer member, TutorialAction stop) {
        JsonObject args = stop.args().deepCopy();
        args.remove("when");
        args.addProperty(REPLACE, true);
        if (args.getAsJsonObject("target").has(TEAM_BLOCK)) {
            JsonObject elevator = teamElevator(member);
            args.add("target", elevator);
            if (elevator.isEmpty()) {
                args.remove("text");
            }
        }
        return args;
    }

    /** The controller of the member's team, or an empty target while there is none in their dimension. */
    private static JsonObject teamElevator(ServerPlayer member) {
        JsonObject target = new JsonObject();
        PlacedElevators.get(member.server).first(member.getData(ModAttachments.ACTIVE_PROGRESSION))
                .filter(at -> at.dimension().equals(member.level().dimension()))
                .ifPresent(at -> {
                    JsonArray block = new JsonArray();
                    block.add(at.pos().getX());
                    block.add(at.pos().getY());
                    block.add(at.pos().getZ());
                    target.add("block", block);
                    // A landmark: the step may send the player far away for materials, and nothing should pull them back.
                    target.addProperty("trail", false);
                });
        return target;
    }
}
