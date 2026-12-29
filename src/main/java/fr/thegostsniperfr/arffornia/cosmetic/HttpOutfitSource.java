package fr.thegostsniperfr.arffornia.cosmetic;

import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.api.service.ApiHttp;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public record HttpOutfitSource(ApiHttp http) implements OutfitSource {
    @Override
    public CompletableFuture<Optional<Outfit>> outfitOf(UUID player) {
        String route = "/players/" + player.toString().replace("-", "") + "/cosmetics";
        return http.<JsonObject>getJsonAsService(route, JsonObject.class, "worn cosmetics", null).thenApply(Outfit::parse).exceptionally(error -> Optional.empty());
    }
}
