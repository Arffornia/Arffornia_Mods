package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.shop.PendingReward;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.shop.RewardHandler;
import fr.thegostsniperfr.arffornia.shop.RewardsClient;
import fr.thegostsniperfr.arffornia.tutorial.SavedInventory;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import fr.thegostsniperfr.arffornia.item.ModItems;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Claim orchestration against a scripted {@link RewardsClient}: delivery happens only after a successful claim, once. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RewardHandlerGameTests {

    private static class ScriptedClient implements RewardsClient {
        final Queue<PendingResult> pending = new ArrayDeque<>();
        final Queue<ClaimResult> claims = new ArrayDeque<>();
        final List<String> claimKeys = new CopyOnWriteArrayList<>();

        @Override
        public synchronized CompletableFuture<PendingResult> fetchPending(UUID player) {
            PendingResult next = pending.poll();
            return CompletableFuture.completedFuture(next != null ? next : new PendingResult.Found(List.of()));
        }

        @Override
        public synchronized CompletableFuture<ClaimResult> claim(long rewardId, UUID player, String idempotencyKey) {
            claimKeys.add(rewardId + ":" + idempotencyKey);
            ClaimResult next = claims.poll();
            return CompletableFuture.completedFuture(next != null ? next : new ClaimResult.Failed());
        }

        @Override
        public CompletableFuture<StreakResult> recordDailyConnection(UUID player) {
            return CompletableFuture.completedFuture(null);
        }
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "claimer"));
        player.getInventory().clearContent();
        player.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        return player;
    }

    private static PendingReward keys(long id, int count) {
        return new PendingReward(id, "streak", List.of(new RewardEntry.Key("arffornia:streak", count)));
    }

    private static void fill(ServerPlayer player, int slots) {
        for (int i = 0; i < slots; i++) {
            player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        }
    }

    private static boolean nothingDropped(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8)).isEmpty();
    }

    private static PendingReward diamonds(long id, int count) {
        return new PendingReward(id, "shop", List.of(new RewardEntry.Item("minecraft:diamond", count)));
    }

    private static void runTwice(GameTestHelper helper, RewardHandler handler, ServerPlayer player, Runnable assertions) {
        handler.claimRewardsForPlayer(player)
                .thenCompose(ignored -> CompletableFuture.supplyAsync(() -> null, helper.getLevel().getServer()))
                .thenCompose(ignored -> handler.claimRewardsForPlayer(player))
                .whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
                    if (error != null) {
                        helper.fail("claim flow failed: " + error);
                        return;
                    }
                    assertions.run();
                    helper.succeed();
                }));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void claimedRewardIsDeliveredOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 2))));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(diamonds(id, 2)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 2, "2 diamonds once");
            helper.assertTrue(client.claimKeys.size() == 1, "claimed once");
            helper.assertTrue(player.getData(ModAttachments.REWARD_CLAIMS).open().isEmpty(), "claim closed");
        });
    }

    /** "Where do I collect it?" is asked when the first reward waits, not before. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aWaitingRewardShowsWhereToCollectIt(GameTestHelper helper) {
        String tip = "arffornia:field_guide/rewards";
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of()));
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(GameTestIds.next(), 2))));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);
        AtomicBoolean wasEarly = new AtomicBoolean();

        handler.announceWaiting(player)
                .thenRun(() -> wasEarly.set(player.getData(ModAttachments.TUTORIALS).tipSeen(tip)))
                .thenCompose(ignored -> handler.announceWaiting(player))
                .whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
                    helper.assertTrue(error == null && !wasEarly.get(), "nothing waits, nothing to say, error " + error);
                    helper.assertTrue(player.getData(ModAttachments.TUTORIALS).tipSeen(tip), "the tip comes with the reward");
                    helper.succeed();
                }));
    }

    /** The game gives the tour's items itself; the website's copy stays claimable until the tour's report closes it. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void theTourKitOfTheWebsiteIsNeverGivenAgain(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        PendingReward tour = new PendingReward(GameTestIds.next(), "tutorial", List.of(new RewardEntry.Item("minecraft:diamond", 1)));
        PendingReward bought = diamonds(GameTestIds.next(), 2);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(tour, bought)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(bought));

        claimOnce(helper, player, client, () -> {
            helper.assertTrue(client.claimKeys.size() == 1 && client.claimKeys.getFirst().startsWith(bought.id() + ":"),
                    "only the other reward is claimed, got " + client.claimKeys);
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 2, "and given");
        });
    }

    private static PendingReward kit(long id) {
        return new PendingReward(id, "path_level", List.of(new RewardEntry.Item("minecraft:diamond", 2)));
    }

    /** The button of "My path" runs the chat command: pressed twice, or beside the command, it gives one kit. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aKitAskedTwiceAtOnceIsGivenOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        PendingReward kit = kit(GameTestIds.next());
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(kit)));
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(kit)));
        client.pending.add(new RewardsClient.PendingResult.Found(List.of()));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(kit));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);
        AtomicBoolean waited = new AtomicBoolean();

        handler.isKitWaiting(player.getUUID())
                .thenAccept(waited::set)
                .thenCompose(ignored -> CompletableFuture.allOf(handler.claimRewardsForPlayer(player), handler.claimRewardsForPlayer(player)))
                .thenCompose(ignored -> handler.isKitWaiting(player.getUUID()))
                .whenComplete((waits, error) -> helper.getLevel().getServer().execute(() -> {
                    helper.assertTrue(error == null, "no error, got " + error);
                    helper.assertTrue(waited.get() && !waits, "the kit waits before, not after");
                    helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 2, "one kit, got " + player.getInventory().countItem(Items.DIAMOND));
                    helper.succeed();
                }));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aKitThatDoesNotFitStillWaits(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fill(player, 36);
        PendingReward kit = kit(GameTestIds.next());
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(kit)));
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(kit)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.claimRewardsForPlayer(player)
                .thenCompose(ignored -> handler.isKitWaiting(player.getUUID()))
                .whenComplete((waits, error) -> helper.getLevel().getServer().execute(() -> {
                    helper.assertTrue(error == null && waits, "the kit still waits, error " + error);
                    helper.assertTrue(client.claimKeys.isEmpty() && nothingDropped(helper, player), "nothing claimed, nothing dropped");
                    helper.succeed();
                }));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void deliveredRewardIsInThePlayerFileBeforeTheNextAutosave(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        PendingReward reward = diamonds(GameTestIds.next(), 2);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(reward)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(reward));

        claimOnce(helper, player, client, () -> {
            Path file = helper.getLevel().getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
            helper.assertTrue(Files.exists(file), "a crash now would lose a reward the website counts as delivered");
            ServerPlayer reloaded = new FakePlayer(helper.getLevel(), player.getGameProfile());
            try {
                reloaded.load(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            helper.assertTrue(reloaded.getInventory().countItem(Items.DIAMOND) == 2, "2 diamonds after a crash and restart");
        });
    }

    private static void claimWithAnnouncer(GameTestHelper helper, PendingReward reward, java.util.function.Consumer<List<Long>> assertions) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(reward)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(reward));
        List<Long> announced = new CopyOnWriteArrayList<>();
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player,
                (buyer, announcedReward) -> announced.add(announcedReward.id()));
        runTwice(helper, handler, player, () -> assertions.accept(announced));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void claimedAnnouncedRewardIsAnnouncedOnce(GameTestHelper helper) {
        long id = GameTestIds.next();
        PendingReward reward = new PendingReward(id, "shop", List.of(new RewardEntry.Item("minecraft:diamond", 1)), true, java.util.Map.of("en", "Pack", "fr", "Pack"));

        claimWithAnnouncer(helper, reward, announced -> helper.assertTrue(announced.equals(List.of(id)), "announced once, got " + announced));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void claimedRewardWithoutAnnounceFlagIsNotAnnounced(GameTestHelper helper) {
        claimWithAnnouncer(helper, diamonds(GameTestIds.next(), 1), announced -> helper.assertTrue(announced.isEmpty(), "nothing announced, got " + announced));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void claimWithUnknownOutcomeIsRetriedWithTheSameKeyEvenWhenNoLongerPending(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 3))));
        client.claims.add(new RewardsClient.ClaimResult.Failed());
        client.pending.add(new RewardsClient.PendingResult.Found(List.of()));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(diamonds(id, 3)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(client.claimKeys.size() == 2, "claimed twice, got " + client.claimKeys);
            helper.assertTrue(client.claimKeys.get(0).equals(client.claimKeys.get(1)), "same reward and key");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 3, "delivered after the replay");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void rejectedClaimDeliversNothingAndIsNotRetried(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 1))));
        client.claims.add(new RewardsClient.ClaimResult.Rejected(409));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "nothing delivered");
            helper.assertTrue(client.claimKeys.size() == 1, "not retried");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void rewardClaimedWhileThePlayerIsAwayIsDeliveredOnTheNextClaim(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        AtomicInteger lookups = new AtomicInteger();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 4))));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(diamonds(id, 4)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(diamonds(id, 4)));
        // Lookup 1 plans the claim, lookup 2 settles it: the player has left by then.
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> lookups.incrementAndGet() == 2 ? null : player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(client.claimKeys.size() == 2, "claimed again on the next attempt, got " + client.claimKeys);
            helper.assertTrue(client.claimKeys.get(0).equals(client.claimKeys.get(1)), "replayed with the same key");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 4, "delivered once");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void keyRewardIsDeliveredOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(keys(id, 2))));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(keys(id, 2)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 2, "2 keys once");
            helper.assertTrue(client.claimKeys.size() == 1, "claimed once");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void rewardThatDoesNotFitStaysPendingAndNothingDrops(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fill(player, 35);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 65))));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(client.claimKeys.isEmpty(), "not claimed: 2 slots needed, 1 free");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "nothing given");
            helper.assertTrue(nothingDropped(helper, player), "nothing dropped");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void rewardLargerThanTheInventoryStaysPendingWithAnEmptyInventory(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 64 * 37))));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(client.claimKeys.isEmpty(), "a 37-slot reward is never claimed");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "nothing given");
            helper.assertTrue(nothingDropped(helper, player), "nothing dropped");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aRewardThatCannotBeGivenYetIsNotReportedAsClaimed(GameTestHelper helper) {
        List<String> told = new CopyOnWriteArrayList<>();
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "claimer")) {
            @Override
            public void sendSystemMessage(Component message) {
                if (message.getContents() instanceof TranslatableContents text) {
                    told.add(text.getKey());
                }
            }
        };
        player.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        PendingReward given = diamonds(GameTestIds.next(), 2);
        PendingReward waiting = new PendingReward(GameTestIds.next(), "shop", List.of(new RewardEntry.Rank("not_allowed")));
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(given, waiting)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(given));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(told.contains("chat.arffornia.rewards.unsupported") && told.contains("chat.arffornia.rewards.partial"), "one given, one waiting, told " + told);
            helper.assertTrue(!told.contains("chat.arffornia.rewards.all_claimed"), "not everything was claimed, told " + told);
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void luckyBoxIsRolledAndCheckedBeforeItIsClaimed(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fill(player, 36);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(new PendingReward(id, "streak", List.of(new RewardEntry.LuckyBox("arffornia:streak", 1))))));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(client.claimKeys.isEmpty(), "full inventory: the box is not claimed");
            helper.assertTrue(nothingDropped(helper, player), "nothing dropped");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void keysThatFitAreClaimedOnJoinAndOtherRewardsWait(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        long keyId = GameTestIds.next();
        long itemId = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(keys(keyId, 1), diamonds(itemId, 1))));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(keys(keyId, 1)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.onPlayerJoined(player).whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
            helper.assertTrue(error == null, "join flow failed: " + error);
            helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 1, "key given on join");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "the item reward waits for the command");
            helper.assertTrue(client.claimKeys.size() == 1 && client.claimKeys.get(0).startsWith(keyId + ":"), "only the key reward claimed");
            helper.succeed();
        }));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void keysThatDoNotFitOnJoinStayPending(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fill(player, 36);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(keys(id, 1))));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.onPlayerJoined(player).whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
            helper.assertTrue(client.claimKeys.isEmpty(), "not claimed");
            helper.assertTrue(nothingDropped(helper, player), "nothing dropped");
            helper.succeed();
        }));
    }

    /** The tip shows once: it waits for a click on the command that can work. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aFullInventoryKeepsTheRewardsTipForLater(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fill(player, 36);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(GameTestIds.next(), 1))));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.onPlayerJoined(player).whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
            helper.assertTrue(error == null, "join flow failed: " + error);
            helper.assertTrue(!player.getData(ModAttachments.TUTORIALS).tipSeen("arffornia:field_guide/rewards"), "no tip while there is no room");
            helper.succeed();
        }));
    }

    /** One attempt, then {@code assertions} on the server thread. */
    private static void claimOnce(GameTestHelper helper, ServerPlayer player, ScriptedClient client, Runnable assertions) {
        new RewardHandler(client, helper.getLevel().getServer(), uuid -> player).claimRewardsForPlayer(player)
                .whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
                    helper.assertTrue(error == null, "claim flow failed: " + error);
                    assertions.run();
                    helper.succeed();
                }));
    }

    /** The shape of {@code PathProgress::grantLevels}: the kit file's items, then one cosmetic entry per cosmetic. */
    private static PendingReward pathKit(long id, RewardEntry... items) {
        List<RewardEntry> contents = new java.util.ArrayList<>(List.of(items));
        contents.add(RewardEntry.parse(JsonParser.parseString("{\"type\":\"cosmetic\",\"key\":\"arffornia:title/tinkerer\"}")));
        contents.add(RewardEntry.parse(JsonParser.parseString("{\"type\":\"currency\",\"amount\":50}")));
        return new PendingReward(id, "path_level", List.copyOf(contents));
    }

    private static void isGivenWithoutTheAbsentItem(GameTestHelper helper, PendingReward kit) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(kit)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(kit));

        claimOnce(helper, player, client, () -> {
            helper.assertTrue(client.claimKeys.size() == 1, "the kit is claimed");
            helper.assertTrue(player.getInventory().countItem(Items.SPYGLASS) == 1, "the item of this pack is given");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void pathKitWithACosmeticIsDeliveredWithoutTheItemAbsentFromThePack(GameTestHelper helper) {
        isGivenWithoutTheAbsentItem(helper, pathKit(GameTestIds.next(), new RewardEntry.Item("minecraft:spyglass", 1), new RewardEntry.Item("othermod:pipe", 16)));
    }

    private static void staysPending(GameTestHelper helper, PendingReward reward) {
        ServerPlayer player = player(helper);
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(reward)));

        claimOnce(helper, player, client, () -> {
            helper.assertTrue(client.claimKeys.isEmpty(), "never claimed, so the website keeps it");
            helper.assertTrue(player.getInventory().isEmpty(), "nothing given");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void pathKitWithNoItemOfThisPackStaysPending(GameTestHelper helper) {
        staysPending(helper, pathKit(GameTestIds.next(), new RewardEntry.Item("othermod:pipe", 16)));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void pathKitWithAnUnknownEntryTypeStaysPending(GameTestHelper helper) {
        staysPending(helper, pathKit(GameTestIds.next(), new RewardEntry.Item("minecraft:spyglass", 1),
                RewardEntry.parse(JsonParser.parseString("{\"type\":\"pet\",\"pet\":\"kitten\"}"))));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void shopRewardWithAnItemAbsentFromThePackStaysPending(GameTestHelper helper) {
        staysPending(helper, new PendingReward(GameTestIds.next(), "shop",
                List.of(new RewardEntry.Item("minecraft:spyglass", 1), new RewardEntry.Item("othermod:pipe", 16))));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void claimAnsweredWithAnUnknownEntryTypeStaysOpen(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        long id = GameTestIds.next();
        PendingReward known = diamonds(id, 2);
        PendingReward changed = new PendingReward(id, "shop", List.of(new RewardEntry.Item("minecraft:diamond", 2), new RewardEntry.Unsupported("pet", "unknown type")));
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(known)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(changed));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(known));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        runTwice(helper, handler, player, () -> {
            helper.assertTrue(client.claimKeys.size() == 2 && client.claimKeys.get(0).equals(client.claimKeys.get(1)), "replayed with the same key, got " + client.claimKeys);
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 2, "given once, when every entry is known");
        });
    }

    private static void enterPlot(ServerPlayer player) {
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.of(SavedInventory.capture(player))));
    }

    private static void leavePlot(ServerPlayer player) {
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.empty()));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void itemClaimLeftOpenIsFinishedOnTheNextJoin(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        long id = GameTestIds.next();
        ScriptedClient client = new ScriptedClient();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 2))));
        client.claims.add(new RewardsClient.ClaimResult.Failed());
        client.claims.add(new RewardsClient.ClaimResult.Claimed(diamonds(id, 2)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.claimRewardsForPlayer(player)
                .thenComposeAsync(ignored -> handler.onPlayerJoined(player), helper.getLevel().getServer())
                .whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
                    helper.assertTrue(error == null, "join flow failed: " + error);
                    helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 2, "delivered once, without the command");
                    helper.assertTrue(client.claimKeys.size() == 2 && client.claimKeys.get(0).equals(client.claimKeys.get(1)), "replayed with the same key");
                    helper.succeed();
                }));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void rewardsAreNotClaimedInsideATutorialPlot(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LootStash.add(player, List.of(new ItemStack(Items.EMERALD, 3)));
        enterPlot(player);
        ScriptedClient client = new ScriptedClient();
        long id = GameTestIds.next();
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(diamonds(id, 2))));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(diamonds(id, 2)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.claimRewardsForPlayer(player).whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
            helper.assertTrue(error == null, "claim flow failed: " + error);
            helper.assertTrue(client.claimKeys.isEmpty(), "the reward stays pending on the website");
            helper.assertTrue(player.getInventory().isEmpty(), "nothing goes to the inventory the plot throws away");
            leavePlot(player);
            LootStash.deliver(player);
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 3, "the stash is kept for after the tutorial");
            helper.succeed();
        }));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void rewardClaimedWhileThePlayerEntersAPlotIsDeliveredOnTheNextJoin(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        long id = GameTestIds.next();
        ScriptedClient client = new ScriptedClient() {
            @Override
            public synchronized CompletableFuture<ClaimResult> claim(long rewardId, UUID claimer, String idempotencyKey) {
                if (claimKeys.isEmpty()) {
                    enterPlot(player);
                }
                return super.claim(rewardId, claimer, idempotencyKey);
            }
        };
        client.pending.add(new RewardsClient.PendingResult.Found(List.of(keys(id, 1))));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(keys(id, 1)));
        client.claims.add(new RewardsClient.ClaimResult.Claimed(keys(id, 1)));
        RewardHandler handler = new RewardHandler(client, helper.getLevel().getServer(), uuid -> player);

        handler.onPlayerJoined(player)
                .thenComposeAsync(ignored -> {
                    helper.assertTrue(player.getInventory().isEmpty(), "nothing goes to the inventory the plot throws away");
                    leavePlot(player);
                    return handler.onPlayerJoined(player);
                }, helper.getLevel().getServer())
                .whenComplete((ignored, error) -> helper.getLevel().getServer().execute(() -> {
                    helper.assertTrue(error == null, "join flow failed: " + error);
                    helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 1, "key given once, after the plot");
                    helper.assertTrue(client.claimKeys.size() == 2 && client.claimKeys.get(0).equals(client.claimKeys.get(1)), "replayed with the same key");
                    helper.succeed();
                }));
    }
}
