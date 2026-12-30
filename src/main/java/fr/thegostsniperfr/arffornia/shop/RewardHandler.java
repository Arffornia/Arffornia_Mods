package fr.thegostsniperfr.arffornia.shop;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.metrics.ArfforniaMetrics;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Delivers website rewards, each exactly once, also across a crash of this server. In order:
 * <ol>
 * <li>open the claims in {@link RewardClaims} and save the player file, so no claim is sent that a restart would forget;
 * <li>claim on the website, which marks the reward given and answers the same key with a replay;
 * <li>grant ranks and permissions and wait until they are stored; granting them twice changes nothing;
 * <li>give the items, close the claim and save the player file, in one write.
 * </ol>
 * Until step 4 is on the disk the claim is open there and the items are not, so the next join claims it again.
 *
 * <p>Spec 020 "Inventory room": a reward is claimed only when all of it fits in the inventory, lucky boxes rolled first.
 * Nothing is ever dropped: a reward too large for any inventory stays pending, and one that no longer fits when it is
 * claimed keeps its claim open. Rewards made only of keys are claimed on join (D5), and
 * claims left open are finished then. Nothing is given in a tutorial plot, whose inventory is thrown away.
 */
public class RewardHandler {
    private final RewardsClient client;
    private final MinecraftServer server;
    private final RewardDelivery delivery;
    private final Function<UUID, ServerPlayer> onlinePlayer;
    private final ShopAnnouncement.Announcer announcer;
    private final PlayerFile playerFile;

    private static final int PERMISSIONS_TIMEOUT_SECONDS = 15;

    private final Set<UUID> claimsInFlight = ConcurrentHashMap.newKeySet();

    public RewardHandler(RewardsClient client, MinecraftServer server) {
        this(client, server, uuid -> server.getPlayerList().getPlayer(uuid));
    }

    public RewardHandler(RewardsClient client, MinecraftServer server, Function<UUID, ServerPlayer> onlinePlayer) {
        this(client, server, onlinePlayer, ShopAnnouncement.broadcastOn(server));
    }

    public RewardHandler(RewardsClient client, MinecraftServer server, Function<UUID, ServerPlayer> onlinePlayer, ShopAnnouncement.Announcer announcer) {
        this(client, server, onlinePlayer, announcer, PlayerFile.of(server), PermissionGrants.installed());
    }

    public RewardHandler(RewardsClient client, MinecraftServer server, Function<UUID, ServerPlayer> onlinePlayer, ShopAnnouncement.Announcer announcer,
                         PlayerFile playerFile, PermissionGrants permissions) {
        this.announcer = announcer;
        this.playerFile = playerFile;
        this.client = client;
        this.server = server;
        this.delivery = new RewardDelivery(server, permissions);
        this.onlinePlayer = onlinePlayer;
    }

    /**
     * Records the daily connection (streak), gives stashed loot and the keys that fit (D5), then tells the player what
     * happened and what is still waiting.
     */
    public CompletableFuture<Void> onPlayerJoined(ServerPlayer player) {
        UUID uuid = player.getUUID();
        return client.recordDailyConnection(uuid)
                .thenCompose(streak -> fetchPending(uuid).thenApply(result -> new JoinState(
                        streak != null && streak.firstConnectionToday() ? streak.dayStreak() : null, result)))
                .thenComposeAsync(state -> claimKeysOnJoin(uuid, state.pending())
                        .thenApply(outcome -> new JoinNotice(state.streakDay(), outcome)), server)
                .thenAcceptAsync(notice -> announce(uuid, notice), server)
                .exceptionally(error -> {
                    Arffornia.LOGGER.error("Join rewards for {} failed", uuid, error);
                    return null;
                });
    }

    /** The website queued something for a player already here: the keys that fit are given, the rest is announced. */
    public CompletableFuture<Void> announceWaiting(ServerPlayer player) {
        UUID uuid = player.getUUID();
        return fetchPending(uuid)
                .thenComposeAsync(pending -> claimKeysOnJoin(uuid, pending), server)
                .thenAcceptAsync(outcome -> announce(uuid, new JoinNotice(null, outcome)), server)
                .exceptionally(error -> {
                    Arffornia.LOGGER.error("Rewards waiting for {} could not be announced", uuid, error);
                    return null;
                });
    }

    /** Whether the claim command would give the player a kit of the paths, once there is room for it. */
    public CompletableFuture<Boolean> isKitWaiting(UUID uuid) {
        return fetchPending(uuid).thenApplyAsync(result -> result instanceof RewardsClient.PendingResult.Found found
                && found.rewards().stream().anyMatch(reward -> reward.isEarnedKit() && delivery.blockers(reward).isEmpty()), server);
    }

    private CompletableFuture<RewardsClient.PendingResult> fetchPending(UUID uuid) {
        return client.fetchPending(uuid).thenApply(result -> result instanceof RewardsClient.PendingResult.Found found
                ? new RewardsClient.PendingResult.Found(found.rewards().stream().filter(reward -> !reward.isGivenByTheGame()).toList()) : result);
    }

    private record JoinState(@Nullable Integer streakDay, RewardsClient.PendingResult pending) {
    }

    private record JoinNotice(@Nullable Integer streakDay, JoinOutcome outcome) {
    }

    /** What the join did: keys given, slots to free for keys that did not fit, other rewards left for the command. */
    private record JoinOutcome(int keysDelivered, int slotsToFree, boolean othersWaiting) {
        static final JoinOutcome NOTHING = new JoinOutcome(0, 0, false);
    }

    private static boolean onlyKeys(PendingReward reward) {
        return reward.isFullySupported() && reward.contents().stream().allMatch(e -> e instanceof RewardEntry.Key);
    }

    private CompletableFuture<JoinOutcome> claimKeysOnJoin(UUID uuid, RewardsClient.PendingResult result) {
        ServerPlayer player = deliverableTarget(uuid);
        if (player == null || !(result instanceof RewardsClient.PendingResult.Found found)) {
            if (result instanceof RewardsClient.PendingResult.Found waiting && !waiting.rewards().isEmpty()) {
                tellIfInPlot(uuid);
            }
            return CompletableFuture.completedFuture(JoinOutcome.NOTHING);
        }
        Set<Long> open = claimsOf(player).open().keySet();
        int stashMissing = LootStash.deliver(player);
        boolean othersWaiting = stashMissing > 0 || found.rewards().stream().anyMatch(r -> !onlyKeys(r) && !open.contains(r.id()));
        boolean keysWaiting = found.rewards().stream().anyMatch(RewardHandler::onlyKeys);
        if (!keysWaiting && open.isEmpty() || !claimsInFlight.add(uuid)) {
            return CompletableFuture.completedFuture(new JoinOutcome(0, 0, othersWaiting || keysWaiting));
        }
        return planAndClaim(player, found, RewardHandler::onlyKeys)
                .whenComplete((summary, error) -> {
                    claimsInFlight.remove(uuid);
                    if (summary != null && !summary.tally().allDelivered()) {
                        tellIfInPlot(uuid);
                    }
                })
                .thenApply(summary -> new JoinOutcome(summary.tally().keys, summary.slotsToFree(),
                        othersWaiting || summary.tally().openClaimsLeft(open.size()) || !summary.plan().undeliverable().isEmpty() || !summary.plan().tooLarge().isEmpty()));
    }

    // The chat lines stay for the log; the title is what the player actually sees on join.
    private void announce(UUID uuid, JoinNotice notice) {
        JoinOutcome outcome = notice.outcome();
        Integer streakDay = notice.streakDay();
        boolean keysToOpen = outcome.keysDelivered() > 0;
        if (streakDay == null && !keysToOpen && outcome.slotsToFree() == 0 && !outcome.othersWaiting()) {
            return;
        }
        ServerPlayer player = onlinePlayer.apply(uuid);
        if (player == null) {
            return;
        }
        if (streakDay != null) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.streak", streakDay).withStyle(ChatFormatting.GOLD));
        }
        if (keysToOpen) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.keys_delivered", outcome.keysDelivered()).withStyle(ChatFormatting.GREEN));
        }
        if (outcome.slotsToFree() > 0) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.free_slots", outcome.slotsToFree(), claimCommand()).withStyle(ChatFormatting.RED));
        } else if (outcome.othersWaiting()) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.pending").withStyle(ChatFormatting.GREEN));
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.claim_hint", claimCommand()).withStyle(ChatFormatting.YELLOW));
            if (player.getInventory().getFreeSlot() >= 0) {
                TriggerBus.fire(player, TriggerEvent.of("reward_waiting"));
            }
        }

        boolean keyWaiting = keysToOpen || outcome.slotsToFree() > 0;
        Component title;
        if (streakDay != null) {
            title = Component.translatable(keyWaiting ? "title.arffornia.rewards.streak_key" : "title.arffornia.rewards.streak", streakDay)
                    .withStyle(ChatFormatting.GOLD);
        } else {
            title = Component.translatable("title.arffornia.rewards.pending").withStyle(ChatFormatting.GREEN);
        }
        Component subtitle = null;
        if (outcome.slotsToFree() > 0) {
            subtitle = Component.translatable("title.arffornia.rewards.free_slots", outcome.slotsToFree()).withStyle(ChatFormatting.RED);
        } else if (keysToOpen) {
            subtitle = Component.translatable("title.arffornia.rewards.open_at_station").withStyle(ChatFormatting.YELLOW);
        } else if (outcome.othersWaiting()) {
            subtitle = Component.translatable("title.arffornia.rewards.claim_hint", Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.GOLD))
                    .withStyle(ChatFormatting.YELLOW);
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        if (subtitle != null) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        }
    }

    /** The claim command, runnable by a click in the chat. */
    static Component claimCommand() {
        String command = Arffornia.CLAIM_REWARD_COMMAND.getString();
        return Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(style -> style
                .withColor(ChatFormatting.GOLD)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.arffornia.rewards.click_to_claim"))));
    }

    /** @return the claim flow, completed when every claim of this attempt has an outcome */
    public CompletableFuture<Void> claimRewardsForPlayer(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!claimsInFlight.add(uuid)) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.busy").withStyle(ChatFormatting.YELLOW));
            return CompletableFuture.completedFuture(null);
        }
        if (TutorialDimension.hasPlotInventory(player)) {
            claimsInFlight.remove(uuid);
            tellAfterTutorial(player);
            return CompletableFuture.completedFuture(null);
        }
        int stashMissing = LootStash.deliver(player);

        return fetchPending(uuid)
                .thenComposeAsync(result -> claimAll(uuid, result, stashMissing), server)
                .whenComplete((ignored, error) -> {
                    claimsInFlight.remove(uuid);
                    if (error != null) {
                        Arffornia.LOGGER.error("Reward claim for {} failed", uuid, error);
                        sendTo(uuid, Component.translatable("chat.arffornia.rewards.error").withStyle(ChatFormatting.RED));
                    }
                });
    }

    private CompletableFuture<Void> claimAll(UUID uuid, RewardsClient.PendingResult result, int stashMissing) {
        ServerPlayer player = deliverableTarget(uuid);
        if (player == null) {
            tellIfInPlot(uuid);
            return CompletableFuture.completedFuture(null);
        }
        switch (result) {
            case RewardsClient.PendingResult.NotLinked ignored -> {
                player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.not_linked").withStyle(ChatFormatting.RED));
                return CompletableFuture.completedFuture(null);
            }
            case RewardsClient.PendingResult.Failed ignored -> {
                player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.error").withStyle(ChatFormatting.RED));
                return CompletableFuture.completedFuture(null);
            }
            case RewardsClient.PendingResult.Found found -> {
                return planAndClaim(player, found, reward -> true).thenAccept(summary -> report(uuid, summary, stashMissing));
            }
        }
    }

    private enum Outcome {
        DELIVERED, NO_ROOM, UNDELIVERABLE, FAILED
    }

    /** What the claims of one attempt did, in order; the claims left open by an earlier attempt come first. */
    private static final class Tally {
        final List<Outcome> outcomes = new ArrayList<>();
        int keys;
        int slotsToFree;

        boolean allDelivered() {
            return outcomes.stream().allMatch(outcome -> outcome == Outcome.DELIVERED);
        }

        boolean openClaimsLeft(int openBefore) {
            return outcomes.subList(0, openBefore).stream().anyMatch(outcome -> outcome != Outcome.DELIVERED);
        }
    }

    /** The result of one claim attempt. */
    private record ClaimSummary(RewardPlanner.Plan plan, Tally tally) {
        int slotsToFree() {
            return Math.max(plan.slotsToFree(), tally.slotsToFree);
        }
    }

    /** The player's open claims, with those of the world file of earlier versions the first time. */
    private RewardClaims claimsOf(ServerPlayer player) {
        RewardClaims claims = player.getData(ModAttachments.REWARD_CLAIMS);
        if (!claims.legacyImported()) {
            claims = claims.importing(RewardClaimLedger.get(server).openClaimsOf(player.getUUID()));
            player.setData(ModAttachments.REWARD_CLAIMS, claims);
        }
        return claims;
    }

    /** Opens claims for these rewards and saves the player; false, with nothing opened, when that failed. */
    private boolean openClaims(ServerPlayer player, Collection<Long> rewardIds) {
        RewardClaims before = claimsOf(player);
        player.setData(ModAttachments.REWARD_CLAIMS, before.opening(rewardIds));
        try {
            playerFile.save(player);
            return true;
        } catch (IOException | RuntimeException e) {
            player.setData(ModAttachments.REWARD_CLAIMS, before);
            Arffornia.LOGGER.error("Rewards {} for {} are not claimed: the player could not be saved", rewardIds, player.getName().getString(), e);
            return false;
        }
    }

    /** Server thread, with the player just found online. */
    private CompletableFuture<ClaimSummary> planAndClaim(ServerPlayer player, RewardsClient.PendingResult.Found found, Predicate<PendingReward> eligible) {
        UUID uuid = player.getUUID();
        List<Long> toClaim = new ArrayList<>(claimsOf(player).open().keySet());
        List<PendingReward> fresh = found.rewards().stream().filter(r -> !toClaim.contains(r.id()) && eligible.test(r)).toList();

        Map<Long, Planned> planned = new HashMap<>();
        RewardPlanner.Plan plan = RewardPlanner.plan(fresh, reward -> delivery.blockers(reward).isEmpty(),
                new InventoryPlanRoom(player, reward -> planned.computeIfAbsent(reward.id(),
                        id -> new Planned(reward, delivery.prepare(player, reward))).prepared()));
        logUndeliverable(uuid, plan.undeliverable());
        plan.tooLarge().forEach(reward -> Arffornia.LOGGER.warn(
                "Reward {} for {} stays pending: it needs more than the {} inventory slots", reward.id(), uuid, InventoryRoom.MAIN_SLOTS));
        List<Long> opened = plan.toClaim().stream().map(PendingReward::id).toList();
        Tally tally = new Tally();
        if (toClaim.isEmpty() && opened.isEmpty()) {
            return CompletableFuture.completedFuture(new ClaimSummary(plan, tally));
        }
        boolean recorded = opened.isEmpty() || openClaims(player, opened);
        if (recorded) {
            toClaim.addAll(opened);
        }
        return claimSequentially(uuid, toClaim, claimsOf(player).open(), 0, planned, tally).thenApply(ignored -> {
            if (!recorded) {
                tally.outcomes.addAll(Collections.nCopies(opened.size(), Outcome.FAILED));
            }
            return new ClaimSummary(plan, tally);
        });
    }

    /** A reward prepared (rolled) for the plan, so the claimed reward gives what was checked to fit. */
    private record Planned(PendingReward reward, RewardDelivery.Prepared prepared) {
    }

    /** The player's inventory, filled reward by reward with the prepared stacks. */
    private static final class InventoryPlanRoom implements RewardPlanner.Room {
        private final Function<PendingReward, RewardDelivery.Prepared> prepare;
        private List<ItemStack> slots;

        InventoryPlanRoom(ServerPlayer player, Function<PendingReward, RewardDelivery.Prepared> prepare) {
            this.prepare = prepare;
            this.slots = InventoryRoom.snapshot(player.getInventory());
        }

        @Override
        public boolean exceedsEmptyInventory(PendingReward reward) {
            return InventoryRoom.insert(InventoryRoom.empty(), prepare.apply(reward).stacks()) > 0;
        }

        @Override
        public int reserve(PendingReward reward) {
            List<ItemStack> trial = InventoryRoom.copy(slots);
            int missing = InventoryRoom.insert(trial, prepare.apply(reward).stacks());
            if (missing == 0) {
                slots = trial;
            }
            return missing;
        }
    }

    private void logUndeliverable(UUID uuid, List<PendingReward> rewards) {
        for (PendingReward reward : rewards) {
            Arffornia.LOGGER.warn("Reward {} for {} stays pending: {}", reward.id(), uuid, delivery.blockers(reward));
        }
    }

    /** Settles on the server thread between claims, so the player is only touched there. */
    private CompletableFuture<Void> claimSequentially(UUID uuid, List<Long> rewardIds, Map<Long, String> keys, int index,
                                                      Map<Long, Planned> planned, Tally tally) {
        if (index >= rewardIds.size()) {
            return CompletableFuture.completedFuture(null);
        }
        long rewardId = rewardIds.get(index);
        return client.claim(rewardId, uuid, keys.get(rewardId))
                .thenComposeAsync(result -> settle(uuid, rewardId, result, planned.get(rewardId), tally), server)
                .thenComposeAsync(outcome -> {
                    tally.outcomes.add(outcome);
                    return claimSequentially(uuid, rewardIds, keys, index + 1, planned, tally);
                }, server);
    }

    private CompletableFuture<Outcome> settle(UUID uuid, long rewardId, RewardsClient.ClaimResult result, @Nullable Planned planned, Tally tally) {
        return switch (result) {
            case RewardsClient.ClaimResult.Claimed claimed -> deliverClaimed(uuid, claimed.reward(), planned, tally);
            case RewardsClient.ClaimResult.Rejected ignored -> {
                ServerPlayer player = onlinePlayer.apply(uuid);
                if (player != null && server.isSameThread()) {
                    player.setData(ModAttachments.REWARD_CLAIMS, claimsOf(player).closing(rewardId));
                }
                yield notDelivered("rejected");
            }
            case RewardsClient.ClaimResult.Failed ignored -> notDelivered("failed");
        };
    }

    private static CompletableFuture<Outcome> notDelivered(String result) {
        ArfforniaMetrics.increment(ArfforniaMetrics.REWARD_CLAIMS, "result", result);
        return CompletableFuture.completedFuture(Outcome.FAILED);
    }

    private CompletableFuture<Outcome> deliverClaimed(UUID uuid, PendingReward reward, @Nullable Planned planned, Tally tally) {
        ServerPlayer player = deliverableTarget(uuid);
        if (player == null) {
            return away(uuid, reward);
        }
        List<String> blockers = delivery.blockers(reward);
        if (!blockers.isEmpty()) {
            Arffornia.LOGGER.error("Reward {} for {} is claimed but cannot be given by this server; its claim stays open: {}",
                    reward.id(), player.getName().getString(), blockers);
            ArfforniaMetrics.increment(ArfforniaMetrics.REWARD_CLAIMS, "result", "undeliverable");
            return CompletableFuture.completedFuture(Outcome.UNDELIVERABLE);
        }
        if (!claimsOf(player).open().containsKey(reward.id())) {
            Arffornia.LOGGER.error("Reward {} for {} has no open claim any more; it is not given again", reward.id(), player.getName().getString());
            return notDelivered("delivery_failed");
        }
        RewardDelivery.Prepared prepared = planned != null && planned.reward().contents().equals(reward.contents())
                ? planned.prepared() : delivery.prepare(player, reward);
        int missing = InventoryRoom.slotsMissing(player.getInventory(), prepared.stacks());
        if (missing > 0) {
            return noRoom(player, reward, missing, tally);
        }
        if (prepared.actions().isEmpty()) {
            return give(player, reward, prepared, tally);
        }
        return delivery.grantPermissions(uuid, prepared).orTimeout(PERMISSIONS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .handleAsync((ignored, error) -> {
                    if (error != null) {
                        Arffornia.LOGGER.error("Reward {} for {}: a rank or permission was not granted; its claim stays open", reward.id(), uuid, error);
                        return notDelivered("delivery_failed");
                    }
                    ServerPlayer stillHere = deliverableTarget(uuid);
                    return stillHere == null ? away(uuid, reward) : give(stillHere, reward, prepared, tally);
                }, server)
                .thenCompose(Function.identity());
    }

    private static CompletableFuture<Outcome> away(UUID uuid, PendingReward reward) {
        Arffornia.LOGGER.info("Reward {} claimed while {} is away; it will be delivered on their next claim", reward.id(), uuid);
        return notDelivered("away");
    }

    private static CompletableFuture<Outcome> noRoom(ServerPlayer player, PendingReward reward, int missing, Tally tally) {
        Arffornia.LOGGER.info("Reward {} for {} no longer fits, {} slot(s) missing; its claim stays open", reward.id(), player.getName().getString(), missing);
        tally.slotsToFree = Math.max(tally.slotsToFree, missing);
        ArfforniaMetrics.increment(ArfforniaMetrics.REWARD_CLAIMS, "result", "no_room");
        return CompletableFuture.completedFuture(Outcome.NO_ROOM);
    }

    /** Gives the items and closes the claim in one save; when it cannot be saved, neither happened. */
    private CompletableFuture<Outcome> give(ServerPlayer player, PendingReward reward, RewardDelivery.Prepared prepared, Tally tally) {
        String name = player.getName().getString();
        RewardClaims claims = claimsOf(player);
        if (!claims.open().containsKey(reward.id())) {
            Arffornia.LOGGER.error("Reward {} for {} has no open claim any more; it is not given again", reward.id(), name);
            return notDelivered("delivery_failed");
        }
        int missing = InventoryRoom.slotsMissing(player.getInventory(), prepared.stacks());
        if (missing > 0) {
            return noRoom(player, reward, missing, tally);
        }

        List<ItemStack> before = InventoryRoom.snapshot(player.getInventory());
        try {
            InventoryRoom.give(player.getInventory(), prepared.stacks());
            player.setData(ModAttachments.REWARD_CLAIMS, claims.closing(reward.id()));
            playerFile.save(player);
        } catch (IOException | RuntimeException e) {
            InventoryRoom.restore(player.getInventory(), before);
            player.setData(ModAttachments.REWARD_CLAIMS, claims);
            Arffornia.LOGGER.error("Reward {} for {} could not be saved with the player; its claim stays open", reward.id(), name, e);
            return notDelivered("delivery_failed");
        }

        delivery.logDelivered(player, reward, prepared);
        delivery.tellGranted(player, reward, prepared);
        tally.keys += reward.contents().stream().mapToInt(e -> e instanceof RewardEntry.Key k ? k.count() : 0).sum();
        ArfforniaMetrics.increment(ArfforniaMetrics.REWARD_CLAIMS, "result", "delivered");
        ArfforniaMetrics.increment(ArfforniaMetrics.REWARDS_DELIVERED, "source", reward.source());
        if (reward.announce()) {
            try {
                announcer.announce(name, reward);
            } catch (RuntimeException e) {
                Arffornia.LOGGER.error("Reward {} for {} was given but not announced", reward.id(), name, e);
            }
        }
        return CompletableFuture.completedFuture(Outcome.DELIVERED);
    }

    /**
     * Null while the player cannot keep what they are given; the claim then stays open and is replayed later. So too once
     * the server stops: its executor then runs tasks on the calling thread, while the server thread saves the player.
     */
    @Nullable
    private ServerPlayer deliverableTarget(UUID uuid) {
        ServerPlayer player = onlinePlayer.apply(uuid);
        return server.isSameThread() && player != null && player.isAlive() && !player.hasDisconnected() && !TutorialDimension.hasPlotInventory(player) ? player : null;
    }

    private void report(UUID uuid, ClaimSummary summary, int stashMissing) {
        ServerPlayer player = deliverableTarget(uuid);
        if (player == null) {
            tellIfInPlot(uuid);
            return;
        }
        RewardPlanner.Plan plan = summary.plan();
        List<Outcome> outcomes = summary.tally().outcomes;
        long delivered = outcomes.stream().filter(outcome -> outcome == Outcome.DELIVERED).count();
        boolean anyFailed = outcomes.contains(Outcome.FAILED);
        int slotsToFree = Math.max(summary.slotsToFree(), stashMissing);
        boolean cannotBeGivenHere = !plan.undeliverable().isEmpty() || outcomes.contains(Outcome.UNDELIVERABLE);
        boolean someStillWait = slotsToFree > 0 || cannotBeGivenHere || !plan.tooLarge().isEmpty();

        if (outcomes.isEmpty() && plan.undeliverable().isEmpty() && plan.tooLarge().isEmpty() && slotsToFree == 0) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.none").withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (anyFailed) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.error").withStyle(ChatFormatting.RED));
        }
        if (cannotBeGivenHere) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.unsupported").withStyle(ChatFormatting.YELLOW));
        }
        if (!plan.tooLarge().isEmpty()) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.too_large").withStyle(ChatFormatting.YELLOW));
        }
        if (summary.tally().keys > 0) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.keys_delivered", summary.tally().keys).withStyle(ChatFormatting.GREEN));
        }
        if (delivered > 0 && someStillWait) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.partial").withStyle(ChatFormatting.GREEN));
        } else if (delivered > 0 && !anyFailed) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.all_claimed").withStyle(ChatFormatting.GREEN));
        }
        if (slotsToFree > 0) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.free_slots", slotsToFree, claimCommand()).withStyle(ChatFormatting.RED));
        }
    }

    private void tellIfInPlot(UUID uuid) {
        ServerPlayer player = onlinePlayer.apply(uuid);
        if (player != null && TutorialDimension.hasPlotInventory(player)) {
            tellAfterTutorial(player);
        }
    }

    private static void tellAfterTutorial(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.after_tutorial", claimCommand()).withStyle(ChatFormatting.YELLOW));
    }

    private void sendTo(UUID uuid, Component message) {
        server.execute(() -> {
            ServerPlayer player = onlinePlayer.apply(uuid);
            if (player != null) {
                player.sendSystemMessage(message);
            }
        });
    }
}
