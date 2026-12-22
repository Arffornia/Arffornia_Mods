package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.shop.PendingReward;
import fr.thegostsniperfr.arffornia.shop.PermissionGrants;
import fr.thegostsniperfr.arffornia.shop.PlayerFile;
import fr.thegostsniperfr.arffornia.shop.RewardClaimLedger;
import fr.thegostsniperfr.arffornia.shop.RewardClaims;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.shop.RewardHandler;
import fr.thegostsniperfr.arffornia.shop.RewardsClient;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * A server crash at each point of a claim, then a restart. What outlives the crash is only what a real one leaves: the
 * player file on the disk, the website's record and the stored permissions. The player object, with everything it held
 * in memory, is dropped, and a new one is loaded from the file.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RewardCrashGameTests {
    private static final int DIAMONDS = 3;
    private static final String NODE = "cosmetic.crash_test";

    private enum Kill {
        BEFORE_THE_CLAIM_IS_SAVED, AFTER_THE_CLAIM_IS_SAVED, BEFORE_THE_WEBSITE_RECORDS_IT, AFTER_THE_WEBSITE_RECORDED_IT,
        BEFORE_THE_PERMISSION_IS_STORED, AFTER_THE_PERMISSION_IS_STORED, BEFORE_THE_ITEMS_ARE_SAVED, AFTER_THE_ITEMS_ARE_SAVED
    }

    /** Not an Exception, so no handler of the code under test can recover from it. */
    private static final class Killed extends Error {
    }

    /** What outlives a crash. The website answers like {@code RewardService::claim}. */
    private static final class Durable {
        final MinecraftServer server;
        final GameTestHelper helper;
        final GameProfile profile = new GameProfile(UUID.randomUUID(), "crasher");
        final PendingReward reward;
        @Nullable
        String claimedWith;
        int refusedClaims;
        boolean permissionStored;

        Durable(GameTestHelper helper, PendingReward reward) {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.reward = reward;
        }

        RewardsClient.ClaimResult claim(String key) {
            if (claimedWith == null || claimedWith.equals(key)) {
                claimedWith = key;
                return new RewardsClient.ClaimResult.Claimed(reward);
            }
            refusedClaims++;
            return new RewardsClient.ClaimResult.Rejected(409);
        }

        /** Loads like {@code PlayerDataStorage}: the player file, else a new player. */
        ServerPlayer loadPlayer() {
            ServerPlayer player = new FakePlayer(helper.getLevel(), profile);
            Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(profile.getId() + ".dat");
            if (Files.exists(file)) {
                try {
                    player.load(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            return player;
        }
    }

    /** One run of the server, killed at {@code kill} or never. Once dead it writes and sends nothing more. */
    private static class Run implements RewardsClient, PlayerFile, PermissionGrants {
        final Durable durable;
        final CompletableFuture<Void> died = new CompletableFuture<>();
        final ServerPlayer player;
        final RewardHandler handler;
        @Nullable
        private final Kill kill;

        Run(Durable durable, @Nullable Kill kill) {
            this.durable = durable;
            this.kill = kill;
            this.player = durable.loadPlayer();
            this.handler = new RewardHandler(this, durable.server, uuid -> player, (buyer, reward) -> {
            }, this, this);
        }

        /** The player joins, then uses the claim command. Ends when that is done or the server died. */
        CompletableFuture<Void> play() {
            CompletableFuture<Void> flow = handler.onPlayerJoined(player)
                    .thenComposeAsync(ignored -> handler.claimRewardsForPlayer(player), durable.server);
            return CompletableFuture.anyOf(died, flow.exceptionally(error -> {
                if (!died.isDone()) {
                    throw new IllegalStateException(error);
                }
                return null;
            })).thenApply(ignored -> null);
        }

        private boolean diesAt(Kill point) {
            if (kill == point) {
                died.complete(null);
            }
            return died.isDone();
        }

        @Override
        public CompletableFuture<PendingResult> fetchPending(UUID uuid) {
            return died.isDone() ? new CompletableFuture<>()
                    : CompletableFuture.completedFuture(new PendingResult.Found(durable.claimedWith == null ? List.of(durable.reward) : List.of()));
        }

        @Override
        public CompletableFuture<ClaimResult> claim(long rewardId, UUID uuid, String key) {
            if (diesAt(Kill.BEFORE_THE_WEBSITE_RECORDS_IT)) {
                return new CompletableFuture<>();
            }
            ClaimResult result = durable.claim(key);
            return diesAt(Kill.AFTER_THE_WEBSITE_RECORDED_IT) ? new CompletableFuture<>() : CompletableFuture.completedFuture(result);
        }

        @Override
        public CompletableFuture<StreakResult> recordDailyConnection(UUID uuid) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void save(ServerPlayer saved) throws IOException {
            boolean opening = saved.getData(ModAttachments.REWARD_CLAIMS).open().containsKey(durable.reward.id());
            if (diesAt(opening ? Kill.BEFORE_THE_CLAIM_IS_SAVED : Kill.BEFORE_THE_ITEMS_ARE_SAVED)) {
                throw new Killed();
            }
            PlayerFile.of(durable.server).save(saved);
            if (diesAt(opening ? Kill.AFTER_THE_CLAIM_IS_SAVED : Kill.AFTER_THE_ITEMS_ARE_SAVED)) {
                throw new Killed();
            }
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public boolean groupExists(String group) {
            return true;
        }

        @Override
        public CompletableFuture<Void> setPermission(UUID uuid, String node, boolean value) {
            if (diesAt(Kill.BEFORE_THE_PERMISSION_IS_STORED)) {
                return new CompletableFuture<>();
            }
            durable.permissionStored = true;
            return diesAt(Kill.AFTER_THE_PERMISSION_IS_STORED) ? new CompletableFuture<>() : CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> addGroup(UUID uuid, String group) {
            return CompletableFuture.completedFuture(null);
        }
    }

    private static PendingReward reward() {
        return new PendingReward(GameTestIds.next(), "shop",
                List.of(new RewardEntry.Item("minecraft:diamond", DIAMONDS), new RewardEntry.Permission(NODE, true)));
    }

    private static int diamondsOnDisk(Durable durable) {
        return durable.loadPlayer().getInventory().countItem(Items.DIAMOND);
    }

    /** One run per kill, then two runs that are left alone: the reward must be there after the first, and not twice after the second. */
    private static CompletableFuture<Void> crashThenRestart(GameTestHelper helper, List<Kill> kills) {
        Durable durable = new Durable(helper, reward());
        CompletableFuture<Void> runs = CompletableFuture.completedFuture(null);
        for (Kill kill : kills) {
            runs = runs.thenComposeAsync(ignored -> {
                Run run = new Run(durable, kill);
                return run.play().thenRunAsync(() -> helper.assertTrue(run.died.isDone(), kills + ": the server never got to " + kill), durable.server);
            }, durable.server);
        }
        for (int restart = 1; restart <= 2; restart++) {
            String when = kills + ", restart " + restart;
            runs = runs.thenComposeAsync(ignored -> new Run(durable, null).play(), durable.server).thenRunAsync(() -> {
                int diamonds = diamondsOnDisk(durable);
                helper.assertTrue(diamonds == DIAMONDS, when + ": " + diamonds + " diamonds on the disk instead of " + DIAMONDS);
                helper.assertTrue(durable.permissionStored, when + ": permission lost");
                helper.assertTrue(durable.claimedWith != null && durable.refusedClaims == 0, when + ": claimed with another key");
                helper.assertTrue(durable.loadPlayer().getData(ModAttachments.REWARD_CLAIMS).open().isEmpty(), when + ": claim still open");
            }, durable.server);
        }
        return runs;
    }

    private static void succeedAfter(GameTestHelper helper, CompletableFuture<Void> scenario) {
        helper.succeedWhen(() -> {
            helper.assertTrue(scenario.isDone(), "still running");
            if (scenario.isCompletedExceptionally()) {
                helper.fail(String.valueOf(scenario.exceptionNow()));
            }
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceWithoutACrash(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of()));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashBeforeTheClaimIsSaved(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.BEFORE_THE_CLAIM_IS_SAVED)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashOnceTheClaimIsSaved(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.AFTER_THE_CLAIM_IS_SAVED)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashBeforeTheWebsiteRecordsTheClaim(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.BEFORE_THE_WEBSITE_RECORDS_IT)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashOnceTheWebsiteRecordedTheClaim(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.AFTER_THE_WEBSITE_RECORDED_IT)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashBeforeThePermissionIsStored(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.BEFORE_THE_PERMISSION_IS_STORED)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashOnceThePermissionIsStored(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.AFTER_THE_PERMISSION_IS_STORED)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashBeforeTheItemsAreSaved(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.BEFORE_THE_ITEMS_ARE_SAVED)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardArrivesOnceAfterACrashOnceTheItemsAreSaved(GameTestHelper helper) {
        succeedAfter(helper, crashThenRestart(helper, List.of(Kill.AFTER_THE_ITEMS_ARE_SAVED)));
    }

    /** A claim already on the disk is not saved again, and nothing is left to do once the items are saved. */
    private static boolean canFollow(Kill first, Kill second) {
        return switch (first) {
            case BEFORE_THE_CLAIM_IS_SAVED -> true;
            case AFTER_THE_ITEMS_ARE_SAVED -> false;
            default -> second != Kill.BEFORE_THE_CLAIM_IS_SAVED && second != Kill.AFTER_THE_CLAIM_IS_SAVED;
        };
    }

    @GameTest(template = "platform", timeoutTicks = 1200)
    public static void rewardArrivesOnceAfterAnyTwoCrashesInARow(GameTestHelper helper) {
        List<CompletableFuture<Void>> pairs = new ArrayList<>();
        for (Kill first : Kill.values()) {
            for (Kill second : Kill.values()) {
                if (canFollow(first, second)) {
                    pairs.add(crashThenRestart(helper, List.of(first, second)));
                }
            }
        }
        succeedAfter(helper, CompletableFuture.allOf(pairs.toArray(CompletableFuture[]::new)));
    }

    /** A run whose nth save fails, as on a full disk, and which goes on. */
    private static Run failingSave(Durable durable, int failing) {
        return new Run(durable, null) {
            private int saves;

            @Override
            public void save(ServerPlayer saved) throws IOException {
                if (++saves == failing) {
                    throw new IOException("disk full");
                }
                super.save(saved);
            }
        };
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void nothingIsClaimedWhenTheClaimCannotBeSaved(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        Run run = failingSave(durable, 1);

        succeedAfter(helper, run.play().thenRunAsync(() -> {
            helper.assertTrue(durable.claimedWith == null, "the website still has the reward");
            helper.assertTrue(run.player.getInventory().countItem(Items.DIAMOND) == 0, "nothing given");
            helper.assertTrue(run.player.getData(ModAttachments.REWARD_CLAIMS).open().isEmpty(), "no claim in memory that the disk does not have");
        }, durable.server).thenComposeAsync(ignored -> run.handler.claimRewardsForPlayer(run.player), durable.server)
                .thenRunAsync(() -> helper.assertTrue(diamondsOnDisk(durable) == DIAMONDS, "given by the next attempt"), durable.server));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void itemsThatCannotBeSavedAreTakenBackAndGivenByTheNextAttempt(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        Run run = failingSave(durable, 2);

        succeedAfter(helper, run.play().thenRunAsync(() -> {
            helper.assertTrue(run.player.getInventory().countItem(Items.DIAMOND) == 0, "taken back");
            helper.assertTrue(run.player.getData(ModAttachments.REWARD_CLAIMS).open().containsKey(durable.reward.id()), "claim still open");
        }, durable.server).thenComposeAsync(ignored -> run.handler.claimRewardsForPlayer(run.player), durable.server)
                .thenRunAsync(() -> {
                    helper.assertTrue(run.player.getInventory().countItem(Items.DIAMOND) == DIAMONDS, "given once");
                    helper.assertTrue(diamondsOnDisk(durable) == DIAMONDS, "and saved");
                }, durable.server));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void nothingIsGivenUntilThePermissionIsStored(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        Run run = new Run(durable, null) {
            private boolean failed;

            @Override
            public CompletableFuture<Void> setPermission(UUID uuid, String node, boolean value) {
                if (!failed) {
                    failed = true;
                    return CompletableFuture.failedFuture(new IOException("LuckPerms storage is down"));
                }
                return super.setPermission(uuid, node, value);
            }
        };

        succeedAfter(helper, run.play().thenRunAsync(() -> helper.assertTrue(run.player.getInventory().countItem(Items.DIAMOND) == 0, "nothing given yet"), durable.server)
                .thenComposeAsync(ignored -> run.handler.claimRewardsForPlayer(run.player), durable.server)
                .thenRunAsync(() -> {
                    helper.assertTrue(durable.permissionStored, "permission granted by the next attempt");
                    helper.assertTrue(diamondsOnDisk(durable) == DIAMONDS, "items given once");
                }, durable.server));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void rewardThatNoLongerFitsOnceClaimedWaitsForRoom(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        Run run = new Run(durable, null) {
            @Override
            public CompletableFuture<ClaimResult> claim(long rewardId, UUID uuid, String key) {
                if (durable.claimedWith == null) {
                    for (int slot = 0; slot < 36; slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
                    }
                }
                return super.claim(rewardId, uuid, key);
            }
        };

        succeedAfter(helper, run.play().thenRunAsync(() -> {
            helper.assertTrue(run.player.getInventory().countItem(Items.DIAMOND) == 0, "no room, nothing given");
            helper.assertTrue(!durable.permissionStored, "no permission either while the claim waits");
            helper.assertTrue(!LootStash.has(run.player), "its claim stays open instead of going to the stash");
            run.player.getInventory().setItem(5, ItemStack.EMPTY);
        }, durable.server).thenComposeAsync(ignored -> run.handler.claimRewardsForPlayer(run.player), durable.server)
                .thenRunAsync(() -> helper.assertTrue(diamondsOnDisk(durable) == DIAMONDS, "given once there is room"), durable.server));
    }

    /** The write is cut after the file was opened: the player file must still be the previous one, whole. */
    @GameTest(template = "platform")
    public static void crashWhileThePlayerFileIsWrittenLeavesThePreviousOne(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        Tag cut = (Tag) Proxy.newProxyInstance(Tag.class.getClassLoader(), new Class<?>[]{Tag.class}, (proxy, method, args) -> switch (method.getName()) {
            case "write" -> throw new Killed();
            case "getId" -> Tag.TAG_STRING;
            default -> null;
        });
        ServerPlayer player = new FakePlayer(helper.getLevel(), durable.profile) {
            @Override
            public CompoundTag saveWithoutId(CompoundTag tag) {
                CompoundTag saved = super.saveWithoutId(tag);
                if (getInventory().countItem(Items.DIAMOND) > 1) {
                    saved.put("cut", cut);
                }
                return saved;
            }
        };
        PlayerFile file = PlayerFile.of(durable.server);
        player.getInventory().add(new ItemStack(Items.DIAMOND));
        try {
            file.save(player);
            player.getInventory().add(new ItemStack(Items.DIAMOND));
            file.save(player);
            helper.fail("the write was not cut");
        } catch (Killed expected) {
            helper.assertTrue(diamondsOnDisk(durable) == 1, "the previous file, got " + diamondsOnDisk(durable) + " diamonds");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("save failed: " + e);
        }
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void claimLeftOpenByAPlayerWhoDiesIsFinishedAfterTheRespawn(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        ServerPlayer[] online = {durable.loadPlayer()};
        Run website = new Run(durable, null) {
            @Override
            public CompletableFuture<ClaimResult> claim(long rewardId, UUID uuid, String key) {
                if (durable.claimedWith == null) {
                    online[0].setHealth(0);
                }
                return super.claim(rewardId, uuid, key);
            }
        };
        RewardHandler handler = new RewardHandler(website, durable.server, uuid -> online[0], (buyer, reward) -> {
        }, website, website);

        succeedAfter(helper, handler.claimRewardsForPlayer(online[0]).thenComposeAsync(ignored -> {
            helper.assertTrue(durable.claimedWith != null && online[0].getInventory().countItem(Items.DIAMOND) == 0, "claimed, not given to the dead player");
            ServerPlayer respawned = new FakePlayer(helper.getLevel(), durable.profile);
            respawned.restoreFrom(online[0], false);
            online[0] = respawned;
            return handler.claimRewardsForPlayer(respawned);
        }, durable.server).thenRunAsync(() -> helper.assertTrue(diamondsOnDisk(durable) == DIAMONDS && durable.refusedClaims == 0, "given once after the respawn"), durable.server));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void luckyBoxOfAnOpenClaimIsNotRolledAnew(GameTestHelper helper) {
        PendingReward boxes = new PendingReward(GameTestIds.next(), "streak", List.of(new RewardEntry.LuckyBox("arffornia:streak", 6)));
        List<List<String>> given = new ArrayList<>();
        CompletableFuture<Void> scenario = CompletableFuture.completedFuture(null);
        Durable first = new Durable(helper, boxes);
        for (int attempt = 0; attempt < 3; attempt++) {
            scenario = scenario.thenComposeAsync(ignored -> {
                Durable again = new Durable(helper, boxes);
                again.claimedWith = first.claimedWith == null ? first.claimedWith = UUID.randomUUID().toString() : first.claimedWith;
                Run run = new Run(again, null);
                run.player.setData(ModAttachments.REWARD_CLAIMS, RewardClaims.NONE.importing(List.of()).opening(Map.of(boxes.id(), first.claimedWith)));
                return run.handler.claimRewardsForPlayer(run.player).thenRunAsync(() -> given.add(run.player.getInventory().items.stream()
                        .filter(stack -> !stack.isEmpty()).map(ItemStack::toString).toList()), again.server);
            }, first.server);
        }
        succeedAfter(helper, scenario.thenRunAsync(() -> helper.assertTrue(!given.getFirst().isEmpty() && given.stream().distinct().count() == 1,
                "the same claim gives the same items, got " + given), first.server));
    }

    /** The world file of the previous version of the mod still lists the claim, and is never rewritten. */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void claimLeftOpenByThePreviousVersionIsFinishedOnce(GameTestHelper helper) {
        Durable durable = new Durable(helper, reward());
        durable.claimedWith = UUID.randomUUID().toString();
        CompoundTag claim = new CompoundTag();
        claim.putLong("reward", durable.reward.id());
        claim.putUUID("player", durable.profile.getId());
        claim.putString("key", durable.claimedWith);
        ListTag claims = new ListTag();
        claims.add(claim);
        CompoundTag file = new CompoundTag();
        file.put("claims", claims);
        durable.server.overworld().getDataStorage().set(RewardClaimLedger.NAME, RewardClaimLedger.load(file, durable.server.registryAccess()));

        succeedAfter(helper, new Run(durable, Kill.BEFORE_THE_ITEMS_ARE_SAVED).play()
                .thenComposeAsync(ignored -> new Run(durable, null).play(), durable.server)
                .thenComposeAsync(ignored -> new Run(durable, null).play(), durable.server)
                .thenRunAsync(() -> {
                    helper.assertTrue(durable.refusedClaims == 0, "replayed with the recorded key");
                    helper.assertTrue(diamondsOnDisk(durable) == DIAMONDS, "given once, got " + diamondsOnDisk(durable));
                }, durable.server));
    }
}
