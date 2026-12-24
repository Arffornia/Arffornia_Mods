package fr.thegostsniperfr.arffornia.report;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.slf4j.Logger;

import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

/** {@code POST /problem-reports} (Arffornia_Website docs/api/problem-reports.md). Never logs what the player wrote. */
public final class HttpReportDesk implements ReportDesk {
    private static final int TOO_MANY_REQUESTS = 429;

    private final ApiHttp http;
    private final Logger logger;

    public HttpReportDesk(ApiHttp http, Logger logger) {
        this.http = http;
        this.logger = logger;
    }

    @Override
    public CompletableFuture<Reply> send(JsonObject report) {
        return http.sendAuthenticated(http.jsonPost("/problem-reports", http.gson().toJson(report)))
                .thenApply(this::read)
                .exceptionally(error -> {
                    logger.warn("Sending a problem report failed: {}", error.getMessage());
                    return Reply.of(Status.FAILED);
                });
    }

    private Reply read(HttpResponse<String> response) {
        if (response == null) {
            logger.warn("Sending a problem report skipped: no service token.");
            return Reply.of(Status.FAILED);
        }
        if (response.statusCode() == TOO_MANY_REQUESTS) {
            int seconds = intField(response.body(), "retry_after", -1);
            // Without the field it is the site's shared limit for this server, not the player's own.
            return seconds < 0 ? Reply.of(Status.FAILED) : Reply.limit(seconds);
        }
        int number = ApiHttp.isSuccess(response.statusCode()) ? intField(response.body(), "number", 0) : 0;
        if (number <= 0) {
            logger.warn("Sending a problem report failed with status {}", response.statusCode());
            return Reply.of(Status.FAILED);
        }
        return Reply.sent(number);
    }

    private int intField(String body, String field, int otherwise) {
        try {
            JsonObject json = http.gson().fromJson(body, JsonObject.class);
            return json != null && json.has(field) ? json.get(field).getAsInt() : otherwise;
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException e) {
            return otherwise;
        }
    }
}
