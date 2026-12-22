package fr.thegostsniperfr.arffornia.shop;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RewardClaimsTest {

    @Test
    void openingAgainKeepsTheKeyOfAnOpenClaim() {
        RewardClaims once = RewardClaims.NONE.opening(Map.of(7L, "first"));

        assertEquals(once, once.opening(Map.of(7L, "second")));
    }

    @Test
    void survivesASaveAndLoad() {
        RewardClaims claims = RewardClaims.NONE.importing(List.of()).opening(Map.of(7L, "a", 4_000_000_000L, "b"));

        JsonElement saved = RewardClaims.CODEC.encodeStart(JsonOps.INSTANCE, claims).getOrThrow();

        assertEquals(claims, RewardClaims.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void closingRemovesOnlyThatClaim() {
        RewardClaims claims = RewardClaims.NONE.opening(Map.of(7L, "a", 8L, "b"));

        assertEquals(Map.of(8L, "b"), claims.closing(7L).open());
    }

    @Test
    void importingTakesTheOldKeyAndMarksItDone() {
        RewardClaims claims = RewardClaims.NONE.importing(List.of(new RewardClaimLedger.Entry(9L, UUID.randomUUID(), "old-key")));

        assertEquals(new RewardClaims(Map.of(9L, "old-key"), true), claims);
    }
}
