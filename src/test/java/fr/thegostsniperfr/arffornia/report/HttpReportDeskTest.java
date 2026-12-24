package fr.thegostsniperfr.arffornia.report;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Reply;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpReportDeskTest {
    private HttpServer server;
    private int status = 201;
    private String answer = "{\"number\": 42}";
    private String received;
    private String authorization;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> reply(exchange, 200, "{\"token\": \"service\"}"));
        server.createContext("/api/problem-reports", exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            reply(exchange, status, answer);
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private Reply send() throws Exception {
        JsonObject report = new JsonObject();
        report.addProperty("message", "boom");
        ApiHttp http = new ApiHttp(LoggerFactory.getLogger("test"), () -> "http://127.0.0.1:" + server.getAddress().getPort() + "/api", () -> "id", () -> "secret");
        return new HttpReportDesk(http, LoggerFactory.getLogger("test")).send(report).get(10, TimeUnit.SECONDS);
    }

    @Test
    void postsTheReportAsTheServiceAndReadsItsNumber() throws Exception {
        assertEquals(Reply.sent(42), send());
        assertEquals("{\"message\":\"boom\"}", received);
        assertEquals("Bearer service", authorization);
    }

    @ParameterizedTest
    @CsvSource({"61,2", "60,1", "0,1", "3600,60"})
    void tellsTheMinutesToWaitAtTheLimit(int seconds, int minutes) throws Exception {
        status = 429;
        answer = "{\"retry_after\": " + seconds + "}";

        assertEquals(new Reply(Status.LIMIT, minutes), send());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '#', value = {"500#oops", "422#{\"errors\": {}}", "201#not json", "201#{}", "302#{\"number\": 1}", "429#{\"message\": \"Too Many Attempts.\"}"})
    void anyOtherAnswerIsAFailure(int code, String body) throws Exception {
        status = code;
        answer = body;

        assertEquals(Reply.of(Status.FAILED), send());
    }
}
