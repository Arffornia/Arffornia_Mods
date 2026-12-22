package fr.thegostsniperfr.arffornia.client.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket;

import java.util.Optional;

/**
 * The page's {@code tour} request: {@code {"tour": null}} in the real world, else the plot's own target, deliveries and
 * goals, which the page shows instead of the team's progression and the website's quantities.
 */
final class TourPage {
    private TourPage() {
    }

    static JsonObject answer(Optional<ClientboundTourGoalsPacket.Tour> tour) {
        JsonObject reply = new JsonObject();
        reply.add("tour", tour.isPresent() ? json(tour.get()) : JsonNull.INSTANCE);
        return reply;
    }

    private static JsonObject json(ClientboundTourGoalsPacket.Tour tour) {
        JsonObject json = new JsonObject();
        json.addProperty("target", tour.target().orElse(null));
        JsonArray delivered = new JsonArray();
        tour.delivered().forEach(delivered::add);
        json.add("delivered", delivered);
        JsonArray goals = new JsonArray();
        for (ClientboundTourGoalsPacket.Goal goal : tour.goals()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("key", goal.key());
            JsonArray deliver = new JsonArray();
            for (ClientboundTourGoalsPacket.Cost cost : goal.deliver()) {
                JsonObject item = new JsonObject();
                item.addProperty("item", cost.item());
                item.addProperty("count", cost.count());
                deliver.add(item);
            }
            entry.add("deliver", deliver);
            JsonArray unlocks = new JsonArray();
            goal.unlocks().forEach(unlocks::add);
            entry.add("unlocks", unlocks);
            goals.add(entry);
        }
        json.add("goals", goals);
        return json;
    }
}
