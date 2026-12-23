package fr.thegostsniperfr.arffornia.paths;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.helpers.NOPLogger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The contract of the website's path endpoints (spec 027), as Mods#268 writes it down. */
class HttpPathsClientTest {
    private static final UUID PLAYER = UUID.fromString("0123abcd-0000-4000-8000-00000000beef");
    private static final String ROUTE = "/api/players/0123abcd00004000800000000000beef/paths";

    private HttpServer server;
    private HttpPathsClient client;
    private volatile int stateStatus = 200;
    private volatile int choiceStatus = 200;
    private final java.util.concurrent.atomic.AtomicInteger catalogueReads = new java.util.concurrent.atomic.AtomicInteger();
    private volatile String choiceBody = "";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> respond(exchange, 200, "{\"token\":\"t\"}"));
        server.createContext("/api/paths", exchange -> {
            catalogueReads.incrementAndGet();
            respond(exchange, 200, """
                {"paths": [{"key": "workshop", "levels": [{"level": 1, "contents": [
                  {"type": "item", "item": "create:cogwheel", "count": 8}, {"type": "cosmetic", "key": "arffornia:title/tinkerer"}]}]}]}""");
        });
        server.createContext(ROUTE, exchange -> respond(exchange, stateStatus, "{\"active_path\": null, \"paths\": []}"));
        server.createContext(ROUTE + "/active", exchange -> {
            choiceBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            respond(exchange, choiceStatus, "{}");
        });
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        client = new HttpPathsClient(new ApiHttp(NOPLogger.NOP_LOGGER, () -> baseUrl, () -> "id", () -> "secret"), NOPLogger.NOP_LOGGER);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Test
    void showsTheItemsOfEachFirstKitToAPlayerWithoutAPath() {
        PathsClient.Meeting meeting = client.meet(PLAYER).join();

        assertEquals(new PathsClient.Meeting(null, Map.of("workshop", List.of(new PathsClient.KitItem("create:cogwheel", 8)))), meeting);
    }

    @Test
    void readsThePathsOnceForEveryPlayerWhoMeetsThem() {
        client.meet(PLAYER).join();

        client.meet(PLAYER).join();

        assertEquals(1, catalogueReads.get());
    }

    @Test
    void meetsNobodyWhenTheWebsiteDoesNotKnowThePlayer() {
        stateStatus = 404;

        assertNull(client.meet(PLAYER).join());
    }

    @ParameterizedTest
    @CsvSource({"200, CHOSEN", "409, TOO_SOON", "404, FAILED", "500, FAILED"})
    void answersWhatBecameOfTheChoice(int status, PathsClient.Choice expected) {
        choiceStatus = status;

        PathsClient.Choice choice = client.choose(PLAYER, "arcane").join();

        assertEquals(expected, choice);
        assertEquals("{\"path\":\"arcane\"}", choiceBody);
    }
}
