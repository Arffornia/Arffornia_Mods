package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The website's docs/api/contracts.md, from the mod's side. */
class HttpContractsClientTest {
    private static final ContractsClient.Delivery SHARE = new ContractsClient.Delivery(UUID.fromString("3f0c1a52-6a0e-4c0e-9b7e-0d3c5f0a9a11"), 12,
            UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), 1797359400000L);

    private HttpServer server;
    private HttpContractsClient client;
    private volatile int status = 200;
    private volatile String answer = "{\"contract\": null}";
    private volatile String received = "";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write("{\"token\":\"t\"}".getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        server.createContext("/api/contracts", exchange -> {
            received = exchange.getRequestURI().getPath() + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Retry-After", "42");
            exchange.sendResponseHeaders(status, 0);
            exchange.getResponseBody().write(answer.getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        client = new HttpContractsClient(new ApiHttp(NOPLogger.NOP_LOGGER, () -> baseUrl, () -> "id", () -> "secret"), (player, name) -> CompletableFuture.completedFuture(true));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsOneShareAsTheWebsiteReadsIt() {
        client.deliver(SHARE).join();

        assertEquals("/api/contracts/deliveries", received.substring(0, received.indexOf(' ')));
        assertEquals(JsonParser.parseString("""
                {"deliveries": [{"id": "3f0c1a52-6a0e-4c0e-9b7e-0d3c5f0a9a11", "contract_id": 12, "player_uuid": "069a79f444e94726a5befca90e38aaf5",
                 "crates": 1, "occurred_at": 1797359400000}]}"""), JsonParser.parseString(received.substring(received.indexOf(' '))));
    }

    @Test
    void takesAWebsiteWithoutTheFeatureForOneWithoutContracts() {
        status = 404;
        answer = "{\"code\": \"feature_off\"}";

        assertEquals(ContractsClient.Status.OFF, client.current().join().status());
    }

    @Test
    void keepsTheShareAndWaitsAsAskedWhenTheWebsiteIsBusy() {
        status = 429;

        ContractsClient.Answer busy = client.deliver(SHARE).join();

        assertEquals(ContractsClient.Status.FAILED, busy.status());
        assertEquals(42_000, busy.retryAfterMs());
    }

    @Test
    void takesAPageThatIsNotAnAnswerForAFailure() {
        answer = "<html>maintenance</html>";

        assertEquals(ContractsClient.Status.FAILED, client.current().join().status());
    }

    @Test
    void givesUpOnAShareTheWebsiteRefuses() {
        status = 422;

        assertEquals(ContractsClient.Status.REFUSED, client.deliver(SHARE).join().status());
    }
}
