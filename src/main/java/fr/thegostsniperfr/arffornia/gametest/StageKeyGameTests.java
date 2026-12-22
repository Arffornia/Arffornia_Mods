package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsJoin;
import fr.thegostsniperfr.arffornia.crate.CrateKey;
import fr.thegostsniperfr.arffornia.crate.StageKeyLedger;
import fr.thegostsniperfr.arffornia.crate.StageKeys;
import fr.thegostsniperfr.arffornia.item.CrateKeyItem;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.tutorial.SavedInventory;

/** Stage Crate keys: one per current team member when the team completes a stage, offline members at login. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class StageKeyGameTests {
    private static final String PLATFORM = "platform";

    private StageKeyGameTests() {
    }

    private static ServerPlayer join(GameTestHelper helper, GameProfile profile) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        TeamManagerImpl teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        if (teams.getTeamForPlayerID(player.getUUID()).isEmpty()) {
            teams.playerLoggedIn(player, player.getUUID(), profile.getName());
        }
        return player;
    }

    private static ServerPlayer newPlayer(GameTestHelper helper, long progressionId) {
        ServerPlayer player = join(helper, new GameProfile(UUID.randomUUID(), "stagekey" + GameTestIds.next()));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progressionId);
        return player;
    }

    private static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    private static long progressionAtStage1(MinecraftServer server) {
        long id = GameTestIds.next();
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(), 1));
        return id;
    }

    /** Stores the progression again, as a refresh does: the online players become its roster. */
    private static void refresh(MinecraftServer server, long id) {
        Progressions.store(server, Progressions.find(server, id).orElseThrow());
    }

    private static void openStage(MinecraftServer server, long id, int stage) {
        Progressions.store(server, Progressions.find(server, id).orElseThrow().withOpenStage(stage));
    }

    private static int stageKeys(ServerPlayer player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            CrateKey key = CrateKeyItem.keyOf(stack);
            if (key != null && key.crate().equals(StageKeys.CRATE) && key.owner().equals(player.getUUID())) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static FTBTeamsJoin.Result party(ServerPlayer owner, ServerPlayer joiner) {
        return FTBTeamsJoin.join(owner, joiner);
    }

    @GameTest(template = PLATFORM)
    public static void everyOnlineMemberGetsOneKeyWhenTheTeamCompletesAStage(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progressionAtStage1(server);
        ServerPlayer owner = newPlayer(helper, id);
        ServerPlayer mate = newPlayer(helper, id);
        FTBTeamsJoin.Result joined = party(owner, mate);

        openStage(server, id, 2);

        int ownerKeys = stageKeys(owner);
        int mateKeys = stageKeys(mate);
        leave(owner);
        leave(mate);
        helper.assertTrue(joined == FTBTeamsJoin.Result.JOINED, "party joined, got " + joined);
        helper.assertTrue(ownerKeys == 1, "owner keys: " + ownerKeys);
        helper.assertTrue(mateKeys == 1, "mate keys: " + mateKeys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aSoloPlayerGetsOneKeyPerCompletedStage(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progressionAtStage1(server);
        ServerPlayer solo = newPlayer(helper, id);

        openStage(server, id, 3);

        int keys = stageKeys(solo);
        leave(solo);
        helper.assertTrue(keys == 2, "stages 1 and 2 completed, keys: " + keys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anOfflineMemberGetsTheKeyAtLoginExactlyOnce(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progressionAtStage1(server);
        ServerPlayer owner = newPlayer(helper, id);
        ServerPlayer mate = newPlayer(helper, id);
        FTBTeamsJoin.Result joined = party(owner, mate);
        refresh(server, id);
        GameProfile mateProfile = mate.getGameProfile();
        leave(mate);

        openStage(server, id, 2);
        List<Integer> waiting = StageKeyLedger.get(server).owed(mateProfile.getId(), Set.of()).stream().map(StageKeyLedger.Owed::stage).toList();
        ServerPlayer back = join(helper, mateProfile);
        int atLogin = stageKeys(back);
        StageKeys.deliver(back);
        openStage(server, id, 1);
        openStage(server, id, 2);
        int afterAgain = stageKeys(back);

        leave(owner);
        leave(back);
        helper.assertTrue(joined == FTBTeamsJoin.Result.JOINED, "party joined, got " + joined);
        helper.assertTrue(waiting.equals(List.of(1)), "stage 1 waits for the offline mate, got " + waiting);
        helper.assertTrue(atLogin == 1, "keys at login: " + atLogin);
        helper.assertTrue(afterAgain == 1, "keys after another delivery and a re-sync: " + afterAgain);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aStageOpenedWhileTheWholeTeamIsAwayReachesEachMemberAtLogin(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progressionAtStage1(server);
        ServerPlayer owner = newPlayer(helper, id);
        ServerPlayer mate = newPlayer(helper, id);
        FTBTeamsJoin.Result joined = party(owner, mate);
        refresh(server, id);
        GameProfile ownerProfile = owner.getGameProfile();
        GameProfile mateProfile = mate.getGameProfile();
        leave(owner);
        leave(mate);

        openStage(server, id, 2);
        ServerPlayer ownerBack = join(helper, ownerProfile);
        ServerPlayer mateBack = join(helper, mateProfile);

        int ownerKeys = stageKeys(ownerBack);
        int mateKeys = stageKeys(mateBack);
        leave(ownerBack);
        leave(mateBack);
        helper.assertTrue(joined == FTBTeamsJoin.Result.JOINED, "party joined, got " + joined);
        helper.assertTrue(ownerKeys == 1, "owner keys: " + ownerKeys);
        helper.assertTrue(mateKeys == 1, "mate keys: " + mateKeys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aPlayerWhoJoinsTheTeamLaterGetsNoKey(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progressionAtStage1(server);
        ServerPlayer owner = newPlayer(helper, id);
        openStage(server, id, 2);

        ServerPlayer late = newPlayer(helper, id);
        FTBTeamsJoin.Result joined = party(owner, late);
        refresh(server, id);
        GameProfile lateProfile = late.getGameProfile();
        leave(late);
        ServerPlayer back = join(helper, lateProfile);

        int ownerKeys = stageKeys(owner);
        int lateKeys = stageKeys(back);
        leave(owner);
        leave(back);
        helper.assertTrue(joined == FTBTeamsJoin.Result.JOINED, "party joined, got " + joined);
        helper.assertTrue(ownerKeys == 1, "owner keys: " + ownerKeys);
        helper.assertTrue(lateKeys == 0, "late joiner keys: " + lateKeys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aRepeatedStageOpeningGivesNothingMore(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = progressionAtStage1(server);
        ServerPlayer solo = newPlayer(helper, id);

        openStage(server, id, 2);
        openStage(server, id, 1);
        openStage(server, id, 2);
        StageKeys.stagesCompleted(server, id, 1, 2);

        int keys = stageKeys(solo);
        leave(solo);
        helper.assertTrue(keys == 1, "keys: " + keys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aPlayerWhoChangesTeamGetsTheKeyOfTheNewTeamsStage(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long first = progressionAtStage1(server);
        ServerPlayer player = newPlayer(helper, first);
        openStage(server, first, 2);
        long second = progressionAtStage1(server);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, second);

        openStage(server, second, 2);

        int keys = stageKeys(player);
        leave(player);
        helper.assertTrue(keys == 2, "stage 1 of each progression, keys: " + keys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void owedKeysAndRostersSurviveARestart(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        UUID player = UUID.randomUUID();
        long id = GameTestIds.next();
        StageKeyLedger.Roster roster = new StageKeyLedger.Roster(Optional.of(UUID.randomUUID()), Set.of(player));
        StageKeyLedger before = StageKeyLedger.load(new CompoundTag(), registries);
        before.grant(id, 4, player);
        before.remember(id, roster);

        StageKeyLedger after = StageKeyLedger.load(before.save(new CompoundTag(), registries), registries);

        helper.assertTrue(after.owed(player, Set.of()).equals(List.of(new StageKeyLedger.Owed(id + "|4", 4))), "owed after reload: " + after.owed(player, Set.of()));
        helper.assertTrue(!after.grant(id, 4, player), "a reloaded grant is not given twice");
        helper.assertTrue(after.roster(id).equals(Optional.of(roster)), "roster after reload: " + after.roster(id));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aStageKeyIsGivenOnceWhicheverPlayerFileACrashLeaves(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long id = GameTestIds.next();
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "stagecrash"));
        StageKeyLedger.get(server).grant(id, 1, player.getUUID());

        CompoundTag before = player.saveWithoutId(new CompoundTag());
        StageKeys.deliver(player);
        CompoundTag after = player.saveWithoutId(new CompoundTag());

        for (CompoundTag file : List.of(before, after)) {
            ServerPlayer again = new FakePlayer(helper.getLevel(), player.getGameProfile());
            again.load(file);
            StageKeys.deliver(again);
            StageKeys.deliver(again);
            helper.assertTrue(stageKeys(again) == 1, "one key after a restart, got " + stageKeys(again));
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aLedgerOfThePreviousVersionOwesOnlyItsPendingKeys(GameTestHelper helper) {
        UUID player = UUID.randomUUID();
        CompoundTag file = new CompoundTag();
        ListTag granted = new ListTag();
        granted.add(StringTag.valueOf("7|1|" + player));
        granted.add(StringTag.valueOf("7|2|" + player));
        file.put("granted", granted);
        CompoundTag pending = new CompoundTag();
        pending.putIntArray(player.toString(), new int[]{2});
        file.put("pending", pending);

        var registries = helper.getLevel().registryAccess();
        StageKeyLedger ledger = StageKeyLedger.load(StageKeyLedger.load(file, registries).save(new CompoundTag(), registries), registries);
        ledger.grant(7, 3, player);

        List<Integer> owed = ledger.owed(player, Set.of()).stream().map(StageKeyLedger.Owed::stage).toList();
        helper.assertTrue(owed.equals(List.of(2, 3)), "stage 2 was pending and stage 3 is new, got " + owed);
        helper.succeed();
    }

    private static ServerPlayer owedOneKey(GameTestHelper helper, String name) {
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        StageKeyLedger.get(player.server).grant(GameTestIds.next(), 1, player.getUUID());
        return player;
    }

    private static ServerPlayer respawn(GameTestHelper helper, ServerPlayer dead) {
        ServerPlayer respawned = new FakePlayer(helper.getLevel(), dead.getGameProfile());
        respawned.restoreFrom(dead, false);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(respawned, false));
        return respawned;
    }

    @GameTest(template = PLATFORM)
    public static void aDeadPlayerGetsTheStageKeyWhenTheyRespawnAndNotAgainAfterAnotherDeath(GameTestHelper helper) {
        ServerPlayer player = owedOneKey(helper, "stagedead");
        player.setHealth(0);

        StageKeys.deliver(player);
        ServerPlayer respawned = respawn(helper, player);
        int first = stageKeys(respawned);
        ServerPlayer again = respawn(helper, respawned);

        helper.assertTrue(first == 1, "one key at the respawn, got " + first);
        helper.assertTrue(stageKeys(again) == 0, "the key lost in the second death is not given again, got " + stageKeys(again));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aStageKeyThatDoesNotFitWaits(GameTestHelper helper) {
        ServerPlayer player = owedOneKey(helper, "stagefull");
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }

        StageKeys.deliver(player);
        player.getInventory().setItem(0, ItemStack.EMPTY);
        LootStash.deliver(player);

        helper.assertTrue(stageKeys(player) == 1, "one key once there is room, got " + stageKeys(player));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aStageKeyEarnedInATutorialPlotWaitsForTheRealInventory(GameTestHelper helper) {
        ServerPlayer player = owedOneKey(helper, "stageplot");
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.of(SavedInventory.capture(player))));

        StageKeys.deliver(player);
        int inPlot = stageKeys(player);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.empty()));
        LootStash.deliver(player);

        helper.assertTrue(inPlot == 0 && stageKeys(player) == 1, "none in the plot, one after it, got " + inPlot + " and " + stageKeys(player));
        helper.succeed();
    }
}
