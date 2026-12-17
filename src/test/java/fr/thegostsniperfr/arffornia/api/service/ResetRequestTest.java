package fr.thegostsniperfr.arffornia.api.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The admin reset tells the website which scope to reset. */
class ResetRequestTest {
    private HttpServer server;
    private ArfforniaApiService api;
    private final AtomicReference<JsonObject> received = new AtomicReference<>();
    private volatile String answer = "{\"scope\":\"paths\"}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> respond(exchange, "{\"token\":\"t\"}"));
        server.createContext("/api/progression/reset", exchange -> {
            received.set(JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject());
            respond(exchange, answer);
        });
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        api = new ArfforniaApiService(new ApiHttp(NOPLogger.NOP_LOGGER, () -> baseUrl, () -> "id", () -> "secret"));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Test
    void aPathsResetSendsThePathsScopeAndTheCompactUuid() throws Exception {
        UUID player = UUID.fromString("0123abcd-0000-4000-8000-00000000beef");

        boolean ok = api.resetProgression(player, "paths").get(20, TimeUnit.SECONDS);

        assertTrue(ok);
        assertEquals("paths", received.get().get("scope").getAsString());
        assertEquals("0123abcd00004000800000000000beef", received.get().get("player_uuid").getAsString());
    }

    @Test
    void aPathsResetAnsweredWithoutTheScopeIsAFailure() throws Exception {
        answer = "{\"message\":\"Progression reset to a new player's.\",\"progression_id\":1}";

        boolean ok = api.resetProgression(UUID.randomUUID(), "paths").get(20, TimeUnit.SECONDS);

        assertFalse(ok);
    }
}
