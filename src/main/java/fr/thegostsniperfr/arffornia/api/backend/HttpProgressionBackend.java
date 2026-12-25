package fr.thegostsniperfr.arffornia.api.backend;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Production backend: delegates to the website API client.
 */
public final class HttpProgressionBackend implements ProgressionBackend {
    private final ArfforniaApiService api;

    public HttpProgressionBackend(ArfforniaApiService api) {
        this.api = api;
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.PlayerData> fetchPlayerData(String compactPlayerUuid) {
        return api.fetchPlayerData(compactPlayerUuid);
    }

    @Override
    public CompletableFuture<Boolean> syncPlayerTeam(UUID playerUuid, @Nullable UUID teamUuid, @Nullable String teamName, @Nullable UUID teamOwner, long observedAtMillis) {
        return api.syncPlayerTeam(playerUuid, teamUuid, teamName, teamOwner, observedAtMillis);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.ProgressionData> fetchProgressionData(long progressionId) {
        return api.fetchProgressionData(progressionId);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.ProgressionState> fetchProgressionState(long progressionId) {
        return api.fetchProgressionState(progressionId);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.ModelReply> fetchProgressionModel(@Nullable String etag) {
        return api.fetchProgressionModel(etag);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.EventsReply> sendProgressionEvents(long progressionId, List<ArfforniaApiDtos.ProgressionEvent> events) {
        return api.sendProgressionEvents(progressionId, events);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int milestoneId) {
        return api.fetchMilestoneDetails(milestoneId);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.MilestoneDetails> fetchMilestoneDetails(int milestoneId, String minecraftLanguage) {
        return api.fetchMilestoneDetails(milestoneId, minecraftLanguage);
    }

    @Override
    public CompletableFuture<Boolean> setTargetMilestone(UUID playerUuid, @Nullable Integer milestoneId) {
        return api.setTargetMilestone(playerUuid, milestoneId);
    }

    @Override
    public CompletableFuture<Boolean> setTargetMilestoneKey(UUID playerUuid, String milestoneKey) {
        return api.setTargetMilestoneKey(playerUuid, milestoneKey);
    }

    @Override
    public CompletableFuture<ArfforniaApiDtos.EmbedToken> mintEmbedToken(UUID playerUuid) {
        return api.mintEmbedToken(playerUuid);
    }

    @Override
    public CompletableFuture<Boolean> resetProgression(UUID playerUuid, ResetScope scope) {
        return api.resetProgression(playerUuid, scope.wireName());
    }
}
