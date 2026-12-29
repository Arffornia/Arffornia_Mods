package fr.thegostsniperfr.arffornia.recap;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website's recap endpoint (spec 033, section 4). */
public interface RecapClient {
    /**
     * @param since    end of the player's last session, epoch milliseconds
     * @param language the player's game language, such as {@code fr_fr}
     */
    CompletableFuture<Recap> recap(UUID player, long since, String language);
}
