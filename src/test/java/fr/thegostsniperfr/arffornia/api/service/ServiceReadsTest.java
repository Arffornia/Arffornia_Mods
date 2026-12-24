package fr.thegostsniperfr.arffornia.api.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The website counts requests by token, so what the game server reads for its players goes with its own. */
class ServiceReadsTest {
    private HttpServer server;
    private ArfforniaApiService api;
    private volatile int authStatus = 200;
    private final Map<String, String> authorizations = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> respond(exchange, authStatus, "{\"token\":\"service\"}"));
        server.createContext("/api/", exchange -> {
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            authorizations.put(exchange.getRequestURI().getPath().substring("/api".length()), authorization == null ? "none" : authorization);
            respond(exchange, 200, "{}");
        });
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        api = new ArfforniaApiService(new ApiHttp(NOPLogger.NOP_LOGGER, () -> baseUrl, () -> "id", () -> "secret"));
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
    void aPlayerIsReadWithTheServiceToken() throws Exception {
        api.fetchPlayerData("abc").get(20, TimeUnit.SECONDS);

        assertEquals("Bearer service", authorizations.get("/profile/uuid/abc"));
    }

    @Test
    void aMilestoneIsReadWithTheServiceToken() throws Exception {
        api.fetchMilestoneDetails(7, "fr_fr").get(20, TimeUnit.SECONDS);

        assertEquals("Bearer service", authorizations.get("/milestone/get/7"));
    }

    @Test
    void theModelIsReadWithTheServiceToken() throws Exception {
        api.fetchProgressionModel("etag").get(20, TimeUnit.SECONDS);

        assertEquals("Bearer service", authorizations.get("/progression/model"));
    }

    @Test
    void theModelIsStillReadWithoutAToken() throws Exception {
        authStatus = 500;

        api.fetchProgressionModel(null).get(20, TimeUnit.SECONDS);

        assertEquals("none", authorizations.get("/progression/model"));
    }
}
