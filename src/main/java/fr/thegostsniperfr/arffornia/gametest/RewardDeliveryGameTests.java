package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.crate.CrateKey;
import fr.thegostsniperfr.arffornia.item.CrateKeyItem;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.shop.InventoryRoom;
import fr.thegostsniperfr.arffornia.shop.LegacyLootStash;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.shop.PendingReward;
import fr.thegostsniperfr.arffornia.shop.PermissionGrants;
import fr.thegostsniperfr.arffornia.shop.RewardDelivery;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.shop.ShopConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RewardDeliveryGameTests {

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rewardee"));
        player.getInventory().clearContent();
        player.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        return player;
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        return player.getInventory().countItem(item);
    }

    @GameTest(template = "platform")
    public static void itemRewardsAreSplitIntoStacks(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer());
        RewardEntry diamonds = new RewardEntry.Item("minecraft:diamond", 130);

        delivery.deliver(player, new PendingReward(1, "shop", List.of(diamonds)));

        helper.assertTrue(InventoryRoom.slotsFor(delivery.prepare(player, new PendingReward(1, "shop", List.of(diamonds))).stacks()) == 3,
                "130 diamonds need 3 slots");
        helper.assertTrue(count(player, Items.DIAMOND) == 130, "130 diamonds delivered, got " + count(player, Items.DIAMOND));
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void streakLuckyBoxRollsTheShippedLootTable(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer());
        RewardEntry box = new RewardEntry.LuckyBox("arffornia:streak", 3);

        helper.assertTrue(delivery.whyUndeliverable(box) == null, "streak box is deliverable");
        delivery.deliver(player, new PendingReward(2, "streak", List.of(box)));

        int stacks = 0;
        for (int i = 0; i < 36; i++) {
            if (!player.getInventory().getItem(i).isEmpty()) {
                stacks++;
            }
        }
        helper.assertTrue(stacks >= 1, "three rolls put loot in the inventory");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void unknownItemsBoxesAndTypesAreUndeliverable(GameTestHelper helper) {
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer());

        helper.assertTrue(delivery.whyUndeliverable(new RewardEntry.Item("othermod:gone", 1)) != null, "unknown item");
        helper.assertTrue(delivery.whyUndeliverable(new RewardEntry.LuckyBox("arffornia:missing", 1)) != null, "unknown box");
        helper.assertTrue(delivery.whyUndeliverable(new RewardEntry.Unsupported("pet", "unknown type")) != null, "unknown type");
        helper.assertTrue(delivery.whyUndeliverable(new RewardEntry.Permission("cosmetic.hat", true)) != null, "no LuckPerms in tests");
        helper.assertTrue(delivery.whyUndeliverable(new RewardEntry.Key("arffornia:missing", 1)) != null, "unknown crate");
        helper.assertTrue(delivery.whyUndeliverable(new RewardEntry.Key("arffornia:streak", 1)) == null, "shipped streak crate");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void keyRewardsGiveKeysBoundToThePlayerInStacksOf64(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer());

        delivery.deliver(player, new PendingReward(3, "streak", List.of(new RewardEntry.Key("arffornia:streak", 40), new RewardEntry.Key("arffornia:streak", 30))));

        helper.assertTrue(player.getInventory().countItem(ModItems.CRATE_KEY.get()) == 70, "70 keys");
        ItemStack first = player.getInventory().getItem(0);
        CrateKey key = CrateKeyItem.keyOf(first);
        helper.assertTrue(first.getCount() == 64, "keys of one crate and owner stack to 64, got " + first.getCount());
        helper.assertTrue(key != null && key.isOwnedBy(player.getUUID()), "bound to the receiver");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void whatNoLongerFitsAtDeliveryIsStashedNotDropped(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        for (int i = 0; i < 36; i++) {
            player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        }
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer());

        delivery.deliver(player, new PendingReward(4, "shop", List.of(new RewardEntry.Item("minecraft:diamond", 5))));

        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "no room, nothing given");
        helper.assertTrue(LootStash.waiting(player).stream().mapToInt(ItemStack::getCount).sum() == 5,
                "5 diamonds stashed");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8)).isEmpty(), "nothing dropped");
        player.getInventory().setItem(0, ItemStack.EMPTY);
        helper.assertTrue(LootStash.deliver(player) == 0, "stash emptied once there is room");
        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 5, "stashed diamonds given");
        helper.succeed();
    }

    /** A LuckPerms that knows the vip group and remembers who joined what. */
    private static final class Groups implements PermissionGrants {
        private final List<String> joined = new ArrayList<>();

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public boolean groupExists(String group) {
            return "vip".equals(group);
        }

        @Override
        public CompletableFuture<Void> setPermission(UUID player, String node, boolean value) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public String groupName(String group) {
            return "vip".equals(group) ? "Friend of the server" : group;
        }

        @Override
        public CompletableFuture<Void> addGroup(UUID player, String group) {
            joined.add(player + " " + group);
            return CompletableFuture.completedFuture(null);
        }
    }

    @GameTest(template = "platform")
    public static void rankRewardsPutThePlayerInTheGroup(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Groups groups = new Groups();

        new RewardDelivery(helper.getLevel().getServer(), groups).deliver(player, new PendingReward(5, "shop", List.of(new RewardEntry.Rank("vip"))));

        helper.assertTrue(groups.joined.equals(List.of(player.getUUID() + " vip")), "in the vip group, once, got " + groups.joined);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aRankAndAPermissionAreNamedInTheChat(GameTestHelper helper) {
        ServerPlayer player = TutorialContentGameTests.playerOn(helper);
        Groups groups = new Groups();
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer(), groups);

        delivery.deliver(player, new PendingReward(6, "shop", List.of(new RewardEntry.Rank("vip"), new RewardEntry.Permission("arffornia.trail", true),
                new RewardEntry.Permission("arffornia.old", false))));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(LaunchEffectsGameTests.chat(player).stream().anyMatch(line -> line.contains("arffornia.trail")), "the permission is named"))
                .thenExecute(() -> {
                    List<String> said = LaunchEffectsGameTests.chat(player);
                    helper.assertTrue(said.stream().filter(line -> line.contains("Friend of the server")).count() == 1, "the rank is named once, as players know it, got " + said);
                    helper.assertTrue(said.stream().noneMatch(line -> line.contains("arffornia.old")), "a permission taken away is not announced as received, got " + said);
                    TutorialContentGameTests.leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform")
    public static void onlyAllowedRanksThatExistAreDeliverable(GameTestHelper helper) {
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer(), new Groups());
        List<? extends String> before = ShopConfig.ALLOWED_RANK_GROUPS.get();

        String notAllowed = delivery.whyUndeliverable(new RewardEntry.Rank("vip"));
        ShopConfig.ALLOWED_RANK_GROUPS.set(List.of("vip", "gone"));
        String allowed = delivery.whyUndeliverable(new RewardEntry.Rank("vip"));
        String missing = delivery.whyUndeliverable(new RewardEntry.Rank("gone"));
        String other = delivery.whyUndeliverable(new RewardEntry.Rank("admin"));
        ShopConfig.ALLOWED_RANK_GROUPS.set(before);

        helper.assertTrue(notAllowed != null && other != null, "a group the server does not allow waits on the website");
        helper.assertTrue(allowed == null, "an allowed group is delivered, got " + allowed);
        helper.assertTrue(missing != null, "a group LuckPerms does not have waits on the website");
        helper.succeed();
    }

    /** What the player file holds, loaded as after a crash. */
    private static ServerPlayer restart(GameTestHelper helper, ServerPlayer player, CompoundTag file) {
        ServerPlayer again = new FakePlayer(helper.getLevel(), player.getGameProfile());
        again.load(file);
        return again;
    }

    private static CompoundTag playerFile(ServerPlayer player) {
        return player.saveWithoutId(new CompoundTag());
    }

    @GameTest(template = "platform")
    public static void stashedLootIsGivenOnceWhicheverPlayerFileACrashLeaves(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LootStash.add(player, List.of(new ItemStack(Items.DIAMOND, 5)));

        CompoundTag before = playerFile(player);
        LootStash.deliver(player);
        CompoundTag after = playerFile(player);

        for (CompoundTag file : List.of(before, after)) {
            ServerPlayer again = restart(helper, player, file);
            LootStash.deliver(again);
            LootStash.deliver(again);
            helper.assertTrue(count(again, Items.DIAMOND) == 5, "5 diamonds after a restart, got " + count(again, Items.DIAMOND));
        }
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void stashedLootFollowsThePlayerThroughDeath(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LootStash.add(player, List.of(new ItemStack(Items.DIAMOND, 5)));
        ServerPlayer respawned = new FakePlayer(helper.getLevel(), player.getGameProfile());

        respawned.restoreFrom(player, false);
        EventHooks.onPlayerClone(respawned, player, true);
        LootStash.deliver(respawned);

        helper.assertTrue(count(respawned, Items.DIAMOND) == 5, "5 diamonds after a death, got " + count(respawned, Items.DIAMOND));
        helper.succeed();
    }

    /** The world file of earlier versions is never rewritten, so it still lists the items after they were given. */
    @GameTest(template = "platform")
    public static void lootStashedByThePreviousVersionIsGivenOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        MinecraftServer server = helper.getLevel().getServer();
        ListTag stacks = new ListTag();
        stacks.add(new ItemStack(Items.DIAMOND, 5).save(server.registryAccess()));
        CompoundTag entry = new CompoundTag();
        entry.putLong("id", 1);
        entry.putUUID("player", player.getUUID());
        entry.put("stacks", stacks);
        ListTag entries = new ListTag();
        entries.add(entry);
        CompoundTag world = new CompoundTag();
        world.put("entries", entries);
        server.overworld().getDataStorage().set(LegacyLootStash.NAME, LegacyLootStash.load(world, server.registryAccess()));

        CompoundTag before = playerFile(player);
        LootStash.deliver(player);
        CompoundTag after = playerFile(player);

        for (CompoundTag file : List.of(before, after)) {
            ServerPlayer again = restart(helper, player, file);
            LootStash.deliver(again);
            helper.assertTrue(count(again, Items.DIAMOND) == 5, "5 diamonds, got " + count(again, Items.DIAMOND));
        }
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void stashedLootIsNotGivenToADeadPlayer(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LootStash.add(player, List.of(new ItemStack(Items.DIAMOND, 5)));
        player.setHealth(0);
        LootStash.deliver(player);
        ServerPlayer respawned = new FakePlayer(helper.getLevel(), player.getGameProfile());

        respawned.restoreFrom(player, false);
        LootStash.deliver(respawned);

        helper.assertTrue(count(respawned, Items.DIAMOND) == 5, "5 diamonds after the respawn, got " + count(respawned, Items.DIAMOND));
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void stashedLootThatOnlyPartlyFitsKeepsTheRest(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        for (int slot = 1; slot < 36; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        LootStash.add(player, List.of(new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.DIAMOND, 6)));

        int missing = LootStash.deliver(player);
        int first = count(player, Items.DIAMOND);
        player.getInventory().setItem(1, ItemStack.EMPTY);
        LootStash.deliver(player);

        helper.assertTrue(missing == 1 && first == 64, "one stack given, one slot missing, got " + first + " and " + missing);
        helper.assertTrue(count(player, Items.DIAMOND) == 70, "the rest once there is room, got " + count(player, Items.DIAMOND));
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aLuckyBoxGivesTheSameItemsEachTimeItsRewardIsTried(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        RewardDelivery delivery = new RewardDelivery(helper.getLevel().getServer());
        PendingReward reward = boxes(GameTestIds.next());

        List<String> rolls = Stream.generate(() -> delivery.prepare(player, reward).stacks().toString()).limit(5).distinct().toList();
        String other = delivery.prepare(player, boxes(GameTestIds.next())).stacks().toString();

        helper.assertTrue(rolls.size() == 1, "one roll for one reward, got " + rolls);
        helper.assertTrue(!rolls.contains(other), "another reward has its own roll, got " + other + " twice");
        helper.succeed();
    }

    private static PendingReward boxes(long id) {
        return new PendingReward(id, "streak", List.of(new RewardEntry.LuckyBox("arffornia:streak", 20)));
    }
}
