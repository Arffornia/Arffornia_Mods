package fr.thegostsniperfr.arffornia.client.web;

import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket.Cost;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket.Goal;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket.Tour;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TourPageTest {
    @Test
    void thePageGetsThePlotsOwnTargetDeliveriesAndQuantities() {
        Tour tour = new Tour(Optional.of("tutorial/first_power"), List.of(),
                List.of(new Goal("tutorial/first_power", List.of(new Cost("create:andesite_alloy", 8)), List.of("create:hand_crank"))));

        var answer = JsonParser.parseString(TourPage.answer(Optional.of(tour)).toString());

        assertEquals(JsonParser.parseString("""
                {"tour": {"target": "tutorial/first_power", "delivered": [], "goals": [
                  {"key": "tutorial/first_power", "deliver": [{"item": "create:andesite_alloy", "count": 8}], "unlocks": ["create:hand_crank"]}]}}"""), answer);
    }

    @Test
    void thePageIsToldThereIsNoTourInTheRealWorld() {
        assertEquals("{\"tour\":null}", TourPage.answer(Optional.empty()).toString());
    }
}
