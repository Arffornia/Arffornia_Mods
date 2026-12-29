package fr.thegostsniperfr.arffornia.cosmetic;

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
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The contract of {@code GET /players/{uuid}/cosmetics} (spec 027, website CosmeticController). */
class HttpOutfitSourceTest {
    private static final UUID PLAYER = UUID.fromString("0123abcd-0000-4000-8000-00000000beef");

    private HttpServer server;
    private HttpOutfitSource source;
    private volatile int status = 200;
    private volatile String body = "";
    private volatile String authorization = "";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            boolean isToken = exchange.getRequestURI().getPath().startsWith("/api/auth/token");
            boolean isRoute = exchange.getRequestURI().getPath().equals("/api/players/0123abcd00004000800000000000beef/cosmetics");
            if (isRoute) {
                authorization = exchange.getRequestHeaders().getFirst("Authorization");
            }
            byte[] answer = (isToken ? "{\"token\":\"t\"}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(isToken ? 200 : isRoute ? status : 404, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        source = new HttpOutfitSource(new ApiHttp(NOPLogger.NOP_LOGGER, () -> "http://127.0.0.1:" + server.getAddress().getPort() + "/api", () -> "svc", () -> "secret"));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void readsWhatThePlayerWearsAsTheGameServer() {
        body = "{\"owned\": [], \"equipped\": {\"hat\": \"arffornia:hat/hard_hat\"}}";

        assertEquals(Optional.of(Outfit.NONE.with(Outfit.HARD_HAT)), source.outfitOf(PLAYER).join());
        assertEquals("Bearer t", authorization);
    }

    @ParameterizedTest
    @CsvSource({"404,{}", "500,oops", "200,<html>", "200,{}"})
    void anErrorIsNoAnswer(int answered, String text) {
        status = answered;
        body = text;

        assertEquals(Optional.empty(), source.outfitOf(PLAYER).join());
    }
}
