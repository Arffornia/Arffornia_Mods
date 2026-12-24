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
    private static final String STATE = """
            {"active_path": "workshop", "next_switch_at": "2026-12-25T10:00:00+00:00", "paths": [
              {"path": "workshop", "started": true, "xp": 250, "level": 2, "level_name": {"en": "Mechanic", "fr": "Mécanicien"}, "next_level_xp": 600},
              {"path": "arcane", "started": false, "xp": 0, "level": null, "level_name": null, "next_level_xp": null}]}""";
    private volatile String questsQuery = "";
    private volatile String reportBody = "";
    private volatile String reportAnswer = STATE;
    private volatile int reportStatus = 200;
    private volatile int claimStatus = 409;
    private final java.util.concurrent.atomic.AtomicInteger validClaims = new java.util.concurrent.atomic.AtomicInteger();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/token/svc", exchange -> respond(exchange, 200, "{\"token\":\"t\"}"));
        server.createContext("/api/paths", exchange -> {
            catalogueReads.incrementAndGet();
            respond(exchange, 200, """
                {"paths": [{"key": "workshop", "levels": [{"level": 1, "name": {"en": "Tinkerer", "fr": "Bricoleur"}, "contents": [
                  {"type": "item", "item": "create:cogwheel", "count": 8}, {"type": "cosmetic", "key": "arffornia:title/tinkerer"}]}]}]}""");
        });
        server.createContext(ROUTE, exchange -> respond(exchange, stateStatus, "{\"active_path\": null, \"paths\": []}"));
        server.createContext(ROUTE + "/active", exchange -> {
            choiceBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            respond(exchange, choiceStatus, "{}");
        });
        server.createContext("/api/paths/quests", exchange -> {
            questsQuery = String.valueOf(exchange.getRequestURI().getQuery());
            respond(exchange, 200, "{\"version\": \"b\", \"unchanged\": " + questsQuery.equals("since=b") + ", \"quests\": []}");
        });
        server.createContext(ROUTE + "/xp", exchange -> {
            reportBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            respond(exchange, reportStatus, reportAnswer);
        });
        server.createContext(ROUTE + "/tutorial", exchange -> respond(exchange, 200, "{\"reward_id\": 12, " + STATE.substring(1)));
        server.createContext("/api/rewards/12/claim", exchange -> {
            boolean isKeyValid = String.valueOf(exchange.getRequestHeaders().getFirst("Idempotency-Key")).matches("[A-Za-z0-9_-]{16,64}");
            validClaims.addAndGet(isKeyValid ? 1 : 0);
            respond(exchange, isKeyValid ? claimStatus : 422, "{}");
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
    void showsTheFirstKitAndTheLevelNamesToAPlayerWithoutAPath() {
        PathsClient.Meeting meeting = client.meet(PLAYER).join();

        assertEquals(new PathsClient.Meeting(PathState.EMPTY, Map.of("workshop", new PathsClient.Offer(
                List.of(new PathsClient.KitItem("create:cogwheel", 8)), List.of(Map.of("en", "Tinkerer", "fr", "Bricoleur"))))), meeting);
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

    @Test
    void reportsAQuestAndReadsWhereThePlayerStands() {
        PathsClient.Answer answer = client.questDone(PLAYER, "workshop", "arffornia:workshop/alloy_run", "quest:1234").join();

        assertEquals("{\"path\":\"workshop\",\"quest\":\"arffornia:workshop/alloy_run\",\"idempotency_key\":\"quest:1234\"}", reportBody);
        assertEquals(new PathsClient.Answer(PathsClient.Verdict.SETTLED, new PathState(java.util.Optional.of("workshop"), 1798192800000L,
                Map.of("workshop", new PathState.Standing(250, 2, 600, Map.of("en", "Mechanic", "fr", "Mécanicien"))), java.util.Set.of())), answer);
    }

    @ParameterizedTest
    @CsvSource({"409, not_active, NOT_ACTIVE", "409, other, RETRY", "404, unknown_quest, UNKNOWN_QUEST", "404, '', RETRY", "422, '', REFUSED",
            "429, '', RETRY", "500, '', RETRY", "403, '', RETRY"})
    void knowsWhichRefusalsAreForGood(int status, String code, PathsClient.Verdict expected) {
        reportStatus = status;
        reportAnswer = "{\"code\": \"" + code + "\"}";

        assertEquals(PathsClient.Answer.of(expected), client.questDone(PLAYER, "workshop", "arffornia:workshop/alloy_run", "quest:1234").join());
    }

    @Test
    void sendsAgainWhenAProxyAnswersInsteadOfTheWebsite() {
        reportAnswer = "<html>Welcome</html>";

        assertEquals(PathsClient.Verdict.RETRY, client.questDone(PLAYER, "workshop", "arffornia:workshop/alloy_run", "quest:1234").join().verdict());
    }

    @ParameterizedTest
    @CsvSource({"409, SETTLED", "500, RETRY"})
    void closesTheTourKitTheModAlreadyGave(int status, PathsClient.Verdict expected) {
        claimStatus = status;

        PathsClient.Verdict verdict = client.tourDone(PLAYER).join().verdict();

        assertEquals(expected, verdict);
        org.junit.jupiter.api.Assertions.assertTrue(validClaims.get() >= 1);
    }

    @Test
    void downloadsTheQuestsOnlyWhenTheyChanged() {
        PathsClient.QuestsAnswer first = client.quests(null).join().orElseThrow();
        PathsClient.QuestsAnswer same = client.quests("b").join().orElseThrow();

        assertEquals("since=b", questsQuery);
        assertEquals("b", QuestCatalogue.parse(first.json()).version());
        assertNull(same.json());
    }
}
