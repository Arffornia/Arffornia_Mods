package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorGoals;

import fr.thegostsniperfr.arffornia.recipe.staged.CraftingGrids;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.network.ClientboundProgressionStatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import fr.thegostsniperfr.arffornia.crate.StageKeys;
import fr.thegostsniperfr.arffornia.gift.MilestoneGifts;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Server-side progression state (Arffornia_Mods#18, #29). Gameplay reads it synchronously; the website is only
 * called to refresh it, on login, team change and milestone changes. Call every method on the server thread.
 * <p>
 * A machine belongs to the progression it was placed for. It serves that progression while the progression is known
 * and not retired, whatever team its placer is in now.
 */
public final class Progressions {
    private static final Set<Long> FIRST_FETCHES = ConcurrentHashMap.newKeySet();
    // Concurrent refreshes of the same key can answer out of order: only a response newer than the last applied one wins.
    private static final AtomicLong REQUESTS = new AtomicLong();
    private static final Map<Long, Long> PROGRESSION_APPLIED = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PLAYER_APPLIED = new ConcurrentHashMap<>();

    private record Fetched(ArfforniaApiDtos.ProgressionData legacy, ArfforniaApiDtos.ProgressionState keyed) {
    }

    private Progressions() {
    }

    /** The player's progression; inside a tutorial plot, the sandbox of their session (spec 023 D2). */
    public static long activeProgressionOf(ServerPlayer player) {
        return TutorialSandbox.idOf(player).orElseGet(() -> player.getData(ModAttachments.ACTIVE_PROGRESSION));
    }

    public static Optional<ProgressionSnapshot> find(MinecraftServer server, long progressionId) {
        if (progressionId == ModAttachments.NO_PROGRESSION) {
            return Optional.empty();
        }
        if (TutorialSandbox.isSandboxId(progressionId)) {
            return TutorialSandbox.snapshot(progressionId);
        }
        return ProgressionStore.get(server).find(progressionId);
    }

    /** True when a machine placed for this progression may run. Unknown progressions fail closed. */
    public static boolean isServing(MinecraftServer server, long progressionId) {
        return find(server, progressionId).filter(snapshot -> !snapshot.retired()).isPresent();
    }

    public static boolean isUnlocked(MinecraftServer server, long progressionId, int milestoneId) {
        return find(server, progressionId).filter(snapshot -> !snapshot.retired() && snapshot.isCompleted(milestoneId)).isPresent();
    }

    /** Fetches a progression this server has never seen, for example one a machine from an older save was placed for. */
    public static void ensureKnown(MinecraftServer server, long progressionId) {
        if (progressionId != ModAttachments.NO_PROGRESSION && !TutorialSandbox.isSandboxId(progressionId) && ProgressionStore.get(server).find(progressionId).isEmpty()
                && FIRST_FETCHES.add(progressionId)) {
            refreshProgression(server, progressionId).whenComplete((ignored, error) -> FIRST_FETCHES.remove(progressionId));
        }
    }

    /**
     * Reads the player's active progression from the website, then refreshes it and, after a team change, the
     * progression the player left (it may have just been retired). When the website does not answer, the refresh is
     * retried until it does or the player logs out ({@link PlayerRefreshRetries}).
     */
    public static CompletableFuture<Void> refreshPlayer(ServerPlayer player) {
        MinecraftServer server = player.server;
        String compactUuid = player.getUUID().toString().replace("-", "");
        long request = REQUESTS.incrementAndGet();
        return ProgressionBackends.get().fetchPlayerData(compactUuid).thenComposeAsync(playerData -> {
            if (!isNewest(PLAYER_APPLIED, player.getUUID(), request)) {
                return CompletableFuture.completedFuture(null);
            }
            ServerPlayer online = PlayerRefreshRetries.online(player);
            if (online == null) {
                PlayerRefreshRetries.forget(player);
                return CompletableFuture.completedFuture(null);
            }
            if (playerData == null) {
                PlayerRefreshRetries.failed(online);
                return CompletableFuture.completedFuture(null);
            }
            PlayerRefreshRetries.succeeded(online);
            long previous = online.getData(ModAttachments.ACTIVE_PROGRESSION);
            long current = playerData.activeProgressionId();
            online.setData(ModAttachments.ACTIVE_PROGRESSION, current);
            if (previous != current) {
                CraftingGrids.rematch(online);
                sendCachedState(online);
            }
            CompletableFuture<Void> refreshCurrent = refreshProgression(server, current);
            if (previous != current && previous != ModAttachments.NO_PROGRESSION) {
                return CompletableFuture.allOf(refreshCurrent, refreshProgression(server, previous));
            }
            return refreshCurrent;
        }, server);
    }

    /**
     * Re-reads one progression from the website, stores it and syncs it to the online players it is active for.
     * The old route still gives the milestone row ids the current datapack gates by; the keyed state of spec 017 gives
     * milestone keys and the open stage. When only the keyed state fails (no model published yet), the last known keys stay.
     */
    public static CompletableFuture<Void> refreshProgression(MinecraftServer server, long progressionId) {
        long request = REQUESTS.incrementAndGet();
        CompletableFuture<ArfforniaApiDtos.ProgressionData> legacy = ProgressionBackends.get().fetchProgressionData(progressionId);
        CompletableFuture<ArfforniaApiDtos.ProgressionState> keyed = ProgressionBackends.get().fetchProgressionState(progressionId);
        return legacy.thenCombine(keyed, Fetched::new)
                .thenAcceptAsync(fetched -> {
                    ArfforniaApiDtos.ProgressionData data = fetched.legacy();
                    ArfforniaApiDtos.ProgressionState state = fetched.keyed();
                    if (!isNewest(PROGRESSION_APPLIED, progressionId, request)) {
                        return;
                    }
                    if (state != null && state.progressionId() != progressionId) {
                        MergedProgressions.merged(server, progressionId, state.progressionId());
                        return;
                    }
                    if (data == null) {
                        Arffornia.LOGGER.warn("Could not refresh progression {}; keeping the last known state.", progressionId);
                        return;
                    }
                    ProgressionSnapshot previous = find(server, progressionId).orElse(null);
                    ProgressionSnapshot fresh = toSnapshot(progressionId, data);
                    if (state != null) {
                        ProgressionModels.ensureVersion(server, state.snapshotVersion());
                        fresh = withKeyedState(server, fresh, state).withTargetKey(state.target());
                    } else if (previous != null) {
                        fresh = fresh.withKeyedState(previous.completedKeys(), previous.openStage(), false).withModule(previous.module());
                        if (previous.currentMilestoneId() == null || previous.currentMilestoneId().equals(fresh.currentMilestoneId())) {
                            fresh = fresh.withTargetKey(previous.targetKey());
                        }
                    }
                    store(server, fresh);
                }, server);
    }

    /**
     * Applies a keyed state the website just answered (state read or events reply). Milestones still waiting in the
     * outbox stay completed: the website has not seen them yet. The target stays the known one: only the game changes
     * it, and this answer may have left the website before the last change. Call on the server thread.
     */
    public static void applyKeyedState(MinecraftServer server, long progressionId, ArfforniaApiDtos.ProgressionState state) {
        find(server, progressionId).ifPresent(snapshot -> {
            PROGRESSION_APPLIED.merge(progressionId, REQUESTS.incrementAndGet(), Math::max);
            store(server, withKeyedState(server, snapshot, state));
        });
    }

    private static ProgressionSnapshot withKeyedState(MinecraftServer server, ProgressionSnapshot snapshot, ArfforniaApiDtos.ProgressionState state) {
        Set<String> keys = new HashSet<>(ProgressionEventOutbox.get(server).pendingKeys(snapshot.id()));
        if (state.completed() != null) {
            state.completed().forEach(milestone -> keys.add(milestone.key()));
        }
        return snapshot.withKeyedState(keys, Math.max(1, state.openStage()), state.retired()).withModule(StageModule.current(state));
    }

    /** Records a milestone completed in game before the website confirms it, so gating sees it at once. */
    public static void recordCompletedKey(MinecraftServer server, long progressionId, String milestoneKey) {
        find(server, progressionId).ifPresent(snapshot -> {
            PROGRESSION_APPLIED.merge(progressionId, REQUESTS.incrementAndGet(), Math::max);
            store(server, snapshot.withCompletedKey(milestoneKey));
        });
    }

    /** Records the target the website just accepted, so the team sees it before the next refresh answers. */
    public static void recordTarget(MinecraftServer server, long progressionId, @Nullable String milestoneKey) {
        find(server, progressionId).ifPresent(snapshot -> {
            PROGRESSION_APPLIED.merge(progressionId, REQUESTS.incrementAndGet(), Math::max);
            store(server, snapshot.withTarget(milestoneKey));
        });
    }

    /** Re-reads every stored progression, so machines learn about retirements that happened while the server was down. */
    public static void refreshAll(MinecraftServer server) {
        ProgressionStore.get(server).knownIds().forEach(id -> refreshProgression(server, id));
    }

    public static void store(MinecraftServer server, ProgressionSnapshot snapshot) {
        ProgressionStore store = ProgressionStore.get(server);
        Optional<ProgressionSnapshot> previous = store.find(snapshot.id());
        store.put(snapshot);
        StageKeys.rememberRoster(server, snapshot.id());
        boolean moreAvailable = previous.map(before -> mayHaveMoreAvailable(before, snapshot)).orElse(true);
        previous.filter(before -> before.isKeyedStateKnown() && snapshot.isKeyedStateKnown() && snapshot.openStage() > Math.max(1, before.openStage()))
                .ifPresent(before -> {
                    stageOpened(server, snapshot, Math.max(1, before.openStage()));
                    StageKeys.stagesCompleted(server, snapshot.id(), Math.max(1, before.openStage()), snapshot.openStage());
                });
        previous.filter(before -> before.isKeyedStateKnown() && snapshot.isKeyedStateKnown())
                .ifPresent(before -> {
                    Set<String> newKeys = new HashSet<>(snapshot.completedKeys());
                    newKeys.removeAll(before.completedKeys());
                    MilestoneGifts.milestonesCompleted(server, snapshot.id(), newKeys, Optional.empty());
                });
        if (moreAvailable) {
            ProgressionEventSender.forgetRefusals(snapshot.id());
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (activeProgressionOf(player) == snapshot.id()) {
                PacketDistributor.sendToPlayer(player, new ClientboundProgressionStatePacket(snapshot));
                TargetNameSync.send(player);
                CraftingGrids.rematch(player);
            }
        }
        ElevatorGoals.refreshOpen(server, snapshot.id());
    }

    /** Spec 024 {@code stage_opened}: for the online players of the progression; the last stage is the model's highest. */
    private static void stageOpened(MinecraftServer server, ProgressionSnapshot snapshot, int previousStage) {
        int lastStage = ProgressionModels.current(server).milestones().values().stream().mapToInt(ProgressionModel.Rule::stage).max().orElse(Integer.MAX_VALUE);
        TriggerBus.fireForProgression(server, snapshot.id(), TriggerEvent.of("stage_opened",
                Map.of("stage", snapshot.openStage(), "last", snapshot.openStage() >= lastStage)));
        SpaceElevatorBlockEntity.stageOpened(server, snapshot.id(), previousStage);
    }

    /** A milestone done or a stage opened may make other milestones available (rule 3). */
    private static boolean mayHaveMoreAvailable(ProgressionSnapshot before, ProgressionSnapshot after) {
        return Math.max(1, after.openStage()) > Math.max(1, before.openStage()) || !before.completedKeys().containsAll(after.completedKeys());
    }

    /** Sends the player's last known state, without waiting for the website. */
    public static void sendCachedState(ServerPlayer player) {
        find(player.server, activeProgressionOf(player))
                .ifPresent(snapshot -> PacketDistributor.sendToPlayer(player, new ClientboundProgressionStatePacket(snapshot)));
        TargetNameSync.send(player);
    }

    /** Records {@code request} as applied for {@code key} unless a newer request was already applied. */
    private static <K> boolean isNewest(Map<K, Long> applied, K key, long request) {
        long winner = applied.merge(key, request, Math::max);
        return winner == request;
    }

    /** Drops a milestone the website refused, so gating stops using it before the next refresh. */
    public static void dropCompletedKey(MinecraftServer server, long progressionId, String milestoneKey) {
        find(server, progressionId).ifPresent(snapshot -> {
            PROGRESSION_APPLIED.merge(progressionId, REQUESTS.incrementAndGet(), Math::max);
            store(server, snapshot.withoutCompletedKey(milestoneKey));
        });
    }

    /** Records a milestone the website just confirmed, so checks see it before the next refresh answers. */
    public static void recordCompleted(MinecraftServer server, long progressionId, int milestoneId) {
        find(server, progressionId).ifPresent(snapshot -> {
            PROGRESSION_APPLIED.merge(progressionId, REQUESTS.incrementAndGet(), Math::max);
            store(server, snapshot.withCompletedMilestone(milestoneId));
        });
    }

    private static ProgressionSnapshot toSnapshot(long progressionId, ArfforniaApiDtos.ProgressionData data) {
        Set<Integer> completed = data.completedMilestones() != null ? new HashSet<>(data.completedMilestones()) : Set.of();
        return new ProgressionSnapshot(progressionId, completed, data.currentMilestoneId(), data.retired());
    }
}
