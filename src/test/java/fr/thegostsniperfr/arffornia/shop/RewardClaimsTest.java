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
        RewardClaims once = RewardClaims.NONE.opening(List.of(7L));

        assertEquals(once.open(), once.opening(List.of(7L)).open());
    }

    @Test
    void survivesASaveAndLoad() {
        RewardClaims claims = RewardClaims.NONE.importing(List.of()).opening(List.of(7L, 4_000_000_000L));

        JsonElement saved = RewardClaims.CODEC.encodeStart(JsonOps.INSTANCE, claims).getOrThrow();

        assertEquals(claims, RewardClaims.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void closingRemovesOnlyThatClaim() {
        RewardClaims claims = RewardClaims.NONE.opening(List.of(7L, 8L));

        assertEquals(Map.of(8L, claims.open().get(8L)), claims.closing(7L).open());
    }

    @Test
    void importingTakesTheOldKeyAndMarksItDone() {
        RewardClaims claims = RewardClaims.NONE.importing(List.of(new RewardClaimLedger.Entry(9L, UUID.randomUUID(), "old-key")));

        assertEquals(new RewardClaims(Map.of(9L, "old-key"), true), claims);
    }
}
