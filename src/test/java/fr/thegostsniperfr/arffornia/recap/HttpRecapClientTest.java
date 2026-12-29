package fr.thegostsniperfr.arffornia.recap;

import com.sun.net.httpserver.HttpServer;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.helpers.NOPLogger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The contract of the website's recap endpoint, as its docs/api/recap.md writes it down. */
class HttpRecapClientTest {
    private static final UUID PLAYER = UUID.fromString("0123abcd-0000-4000-8000-00000000beef");
    private static final long SINCE = 1_797_076_800_000L;
    private static final String DOCUMENTED = """
            {"shown": true, "since": "2026-12-10T12:00:00Z", "facts": [
              {"type": "team_milestones", "text": "Your team completed “Water power”. Thanks to Tom.", "data": {"milestones": ["main/water_power"], "players": ["Tom"]}},
              {"type": "next_step", "text": "Next for your team: “Copper age”.", "data": {"milestone": "main/copper_age"}}]}""";

    private HttpServer server;
    private RecapClient client;
    private volatile int status = 200;
    private volatile String body = DOCUMENTED;
    private volatile String asked = "";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            boolean isLogin = exchange.getRequestURI().getPath().endsWith("/auth/token/svc");
            if (!isLogin) {
                asked = exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("Authorization");
            }
            byte[] bytes = (isLogin ? "{\"token\":\"t\"}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(isLogin ? 200 : status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        client = new HttpRecapClient(new ApiHttp(NOPLogger.NOP_LOGGER, () -> baseUrl, () -> "id", () -> "secret"), NOPLogger.NOP_LOGGER);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private Recap recap() {
        return client.recap(PLAYER, SINCE, "fr_fr").join();
    }

    private static String answer(String... facts) {
        return "{\"shown\": true, \"since\": \"2026-12-10T12:00:00Z\", \"facts\": [" + String.join(",", facts) + "]}";
    }

    private static String fact(String type) {
        return "{\"type\": \"" + type + "\", \"text\": \"" + type + "\", \"data\": {}}";
    }

    @Test
    void asksAsTheServerForThisPlayerSinceTheirLastSessionInTheirLanguage() {
        recap();

        assertEquals("/api/players/0123abcd00004000800000000000beef/recap?since=" + SINCE + "&locale=fr Bearer t", asked);
    }

    @Test
    void readsTheDocumentedAnswer() {
        assertEquals(new Recap(List.of("Your team completed “Water power”. Thanks to Tom."), "Next for your team: “Copper age”."), recap());
    }

    @Test
    void keepsTheTwoMostUsefulFactsAndTheNextStep() {
        body = answer(fact("team_milestones"), fact("team_stage"), fact("other_stages"), fact("contract"), fact("next_step"));

        assertEquals(new Recap(List.of("team_milestones", "contract"), "next_step"), recap());
    }

    @Test
    void keepsThreeFactsWithoutANextStep() {
        body = answer(fact("team_milestones"), fact("team_stage"), fact("other_stages"), fact("contract"));

        assertEquals(new Recap(List.of("team_milestones", "contract", "other_stages"), ""), recap());
    }

    @Test
    void keepsTheThanksOfALargeTeam() {
        String thanks = "Your team completed “Water power”. Thanks to " + "Sixteen_Letters_, ".repeat(24);
        body = answer("{\"type\": \"team_milestones\", \"text\": \"" + thanks + "\"}");

        assertEquals(List.of(thanks.strip()), recap().facts());
    }

    @Test
    void leavesOutWhatItDoesNotKnowAndKeepsTheRest() {
        body = answer("{\"type\": \"weather\", \"text\": \"It rained.\"}", "\"text\"", "{\"type\": \"contract\", \"text\": 12}", "{\"text\": \"no type\"}",
                "{\"type\": \"other_stages\", \"text\": \"" + "x".repeat(700) + "\"}", "{\"type\": \"next_step\", \"text\": \"Go.\", \"colour\": \"red\"}");

        assertEquals(new Recap(List.of(), "Go."), recap());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "12", "<html>", "{}", "{\"facts\": []}", "{\"shown\": true}", "{\"shown\": true, \"facts\": {}}", "{\"shown\": true, \"facts\": []}",
            "{\"shown\": {}, \"facts\": [{\"type\": \"next_step\", \"text\": \"Go.\"}]}", "{\"shown\": false, \"facts\": [{\"type\": \"next_step\", \"text\": \"Go.\"}]}"})
    void tellsNothingFromAnyOtherAnswer(String other) {
        body = other;

        assertEquals(Recap.NOTHING, recap());
    }

    @ParameterizedTest
    @CsvSource({"404", "403", "422", "500", "401"})
    void tellsNothingWhenTheWebsiteRefuses(int refused) {
        status = refused;

        assertEquals(Recap.NOTHING, recap());
    }

    @Test
    void tellsNothingWhenTheWebsiteIsDown() {
        server.stop(0);

        assertEquals(Recap.NOTHING, recap());
    }
}
