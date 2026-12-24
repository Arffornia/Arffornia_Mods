package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ContractTest {
    /** A contract as {@code GET /api/contracts/current} serves it. */
    private static JsonObject served(JsonObject entry) {
        return JsonParser.parseString("""
                {"id": 12, "status": "completed", "criteria": %s, "target": %s, "icon": %s, "task": %s,
                 "goal": 15, "delivered": 8, "lifted": 5, "hold": 3, "goal_covered": false, "players": 3, "share_max": null, "next_lift_at": null}"""
                .formatted(entry.get("criteria"), entry.get("target"), entry.get("icon"), entry.get("task"))).getAsJsonObject();
    }

    /** contracts/catalogue.json is a copy of the website's resources/contracts/catalogue.json. */
    @Test
    void countsEveryContractOfTheWebsite() throws IOException {
        int read = 0;
        try (Reader reader = new InputStreamReader(getClass().getResourceAsStream("/contracts/catalogue.json"), StandardCharsets.UTF_8)) {
            for (JsonElement entry : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("contracts")) {
                Contract contract = Contract.parse(served(entry.getAsJsonObject()));
                assertEquals(entry.getAsJsonObject().get("target").getAsLong(), contract.target());
                read++;
            }
        }

        assertEquals(8, read);
    }

    @Test
    void refusesAContractWithoutAnAmountToCount() {
        JsonObject entry = JsonParser.parseString("""
                {"criteria": {"trigger": "item_crafted", "item": "minecraft:bread"}, "target": 1, "icon": "minecraft:bread", "task": {"en": "Bake"}}""").getAsJsonObject();

        assertThrows(IllegalArgumentException.class, () -> Contract.parse(served(entry)));
    }
}
