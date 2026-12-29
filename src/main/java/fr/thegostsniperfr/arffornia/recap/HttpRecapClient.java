package fr.thegostsniperfr.arffornia.recap;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;
import org.slf4j.Logger;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** A courtesy, asked at every login: no answer is logged at debug level only, next to what {@link ApiHttp} says itself of a missing token. */
public final class HttpRecapClient implements RecapClient {
    private final ApiHttp http;
    private final Logger logger;

    public HttpRecapClient(ApiHttp http, Logger logger) {
        this.http = http;
        this.logger = logger;
    }

    @Override
    public CompletableFuture<Recap> recap(UUID player, long since, String language) {
        String route = "/players/" + player.toString().replace("-", "") + "/recap?since=" + since;
        return http.sendAuthenticated(bearer -> http.localizedRequest(route, language).header("Authorization", "Bearer " + bearer).GET().build())
                .thenApply(response -> {
                    if (response == null || !ApiHttp.isSuccess(response.statusCode())) {
                        logger.debug("No recap: {}", response == null ? "no token" : response.statusCode());
                        return Recap.NOTHING;
                    }
                    return parse(response.body());
                }).exceptionally(error -> {
                    logger.debug("No recap: {}", error.getMessage());
                    return Recap.NOTHING;
                });
    }

    private Recap parse(String body) {
        try {
            return Recap.parse(JsonParser.parseString(body));
        } catch (JsonParseException e) {
            logger.debug("No recap: not JSON");
            return Recap.NOTHING;
        }
    }
}
