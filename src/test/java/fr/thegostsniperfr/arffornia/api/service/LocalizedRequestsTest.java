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
import static org.junit.jupiter.api.Assertions.assertNull;

/** Every call that brings website text back to a player asks for that player's game language. */
class LocalizedRequestsTest {
    private record Seen(String query, String acceptLanguage) {
    }

    private HttpServer server;
    private ArfforniaApiService api;
    private final Map<String, Seen> seen = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> respond(exchange, 500, "{}"));
        server.createContext("/api/", exchange -> {
            seen.put(exchange.getRequestURI().getPath().substring("/api".length()),
                    new Seen(exchange.getRequestURI().getRawQuery(), exchange.getRequestHeaders().getFirst("Accept-Language")));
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
    void titleScreenNewsAsksForTheGameLanguage() throws Exception {
        api.fetchLatestNews("fr_fr").get(20, TimeUnit.SECONDS);

        assertEquals(new Seen("locale=fr", "fr-FR"), seen.get("/news/latest"));
    }

    @Test
    void milestoneDetailsAskForThePlayerLanguage() throws Exception {
        api.fetchMilestoneDetails(7, "fr_ca").get(20, TimeUnit.SECONDS);

        assertEquals(new Seen("locale=fr", "fr-CA"), seen.get("/milestone/get/7"));
    }

    @Test
    void playerGraphAsksForThePlayerLanguageWithoutAServiceToken() throws Exception {
        api.fetchPlayerGraphData("abc", "en_us").get(20, TimeUnit.SECONDS);

        assertEquals(new Seen("locale=en", "en-US"), seen.get("/stages/player/get/abc"));
    }

    @Test
    void sendsNoLanguageWhenThereIsNone() throws Exception {
        api.fetchLatestNews(null).get(20, TimeUnit.SECONDS);

        assertEquals(new Seen(null, null), seen.get("/news/latest"));
    }

    @Test
    void theNextFetchAfterALanguageChangeUsesTheNewLanguage() throws Exception {
        api.fetchLatestNews("en_us").get(20, TimeUnit.SECONDS);

        api.fetchLatestNews("fr_fr").get(20, TimeUnit.SECONDS);

        assertEquals("locale=fr", seen.get("/news/latest").query());
    }

    @Test
    void anUnreachableNewsFeedReadsAsNoNews() throws Exception {
        server.stop(0);

        assertNull(api.fetchLatestNews("fr_fr").get(20, TimeUnit.SECONDS));
    }
}
