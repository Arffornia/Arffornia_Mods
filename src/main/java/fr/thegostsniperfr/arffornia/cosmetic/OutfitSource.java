package fr.thegostsniperfr.arffornia.cosmetic;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Where the server learns what a player wears. */
@FunctionalInterface
public interface OutfitSource {
    /** Never completes exceptionally; empty when there is no answer, which changes nothing in game. */
    CompletableFuture<Optional<Outfit>> outfitOf(UUID player);
}
