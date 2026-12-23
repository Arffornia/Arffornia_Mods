package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.command.admin.AccountResetCommand;
import fr.thegostsniperfr.arffornia.gift.MilestoneGift;
import fr.thegostsniperfr.arffornia.gift.MilestoneGiftLedger;
import fr.thegostsniperfr.arffornia.gift.MilestoneGiftLoader;
import fr.thegostsniperfr.arffornia.gift.MilestoneGifts;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.tutorial.SavedInventory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Milestone gifts: the shipped compass and burner, one of each per team, whoever is online. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class MilestoneGiftGameTests {
    private static final String PLATFORM = "platform";
    private static final String COMPASS_MILESTONE = "tutorial/first_automation";
    private static final String BURNER_MILESTONE = "create/fluid_pipe";
    private static final String COMPASS = "ae2:meteorite_compass";
    private static final String BURNER = "create:blaze_burner";
    private static final ResourceLocation COMPASS_GIFT = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "meteorite_compass");

    private MilestoneGiftGameTests() {
    }

    private static InMemoryProgressionBackend backend() {
        return ProgressionBackends.fake();
    }

    private static long newTeam(MinecraftServer server) {
        long id = GameTestIds.next();
        backend().createProgression(id);
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(), 1));
        return id;
    }

    private static ServerPlayer member(GameTestHelper helper, long team) {
        ServerPlayer player = AccountResetGameTests.joined(helper, "gift" + GameTestIds.next());
        backend().linkPlayer(player.getUUID(), team);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        return player;
    }

    private static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    /** As the website reports it: the game does not know who completed the milestone. */
    private static void completedOnTheWebsite(MinecraftServer server, long team, String key) {
        Progressions.store(server, Progressions.find(server, team).orElseThrow().withCompletedKey(key));
    }

    private static MilestoneResult deliverPipes(MinecraftServer server, long team, UUID actor) {
        backend().putModelMilestone(BURNER_MILESTONE, 1);
        ProgressionModels.apply(server, ProgressionModel.of(backend().model(), "gift-" + team));
        return ProgressionEventSender.milestoneCompleted(server, team, BURNER_MILESTONE, actor);
    }

    private static int count(ServerPlayer player, String item) {
        return player.getInventory().items.stream().filter(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(item))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static void fillInventory(ServerPlayer player) {
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
    }

    @GameTest(template = PLATFORM)
    public static void theShippedGiftsAreACompassAfterFirstAutomationAndALitBurnerAfterCopperVeins(GameTestHelper helper) {
        Map<String, String> shipped = MilestoneGifts.gifts().stream().filter(gift -> gift.id().getNamespace().equals(Arffornia.MODID))
                .collect(Collectors.toMap(MilestoneGift::milestone, gift -> gift.items().stream()
                        .map(stack -> stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem())).collect(Collectors.joining(", "))));

        helper.assertTrue(shipped.equals(Map.of(COMPASS_MILESTONE, "1 " + COMPASS, BURNER_MILESTONE, "1 " + BURNER)), "shipped gifts: " + shipped);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void thePlayerWhoCompletesTheMilestoneGetsTheOnlyGiftOfTheTeam(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer mate = member(helper, team);
        ServerPlayer actor = member(helper, team);
        ServerPlayer stranger = member(helper, newTeam(server));

        MilestoneResult result = deliverPipes(server, team, actor.getUUID());
        MilestoneGifts.deliverWaiting(server);
        MilestoneGifts.deliverWaiting(server);

        List<Integer> burners = List.of(count(actor, BURNER), count(mate, BURNER), count(stranger, BURNER));
        leave(mate);
        leave(actor);
        leave(stranger);
        helper.assertTrue(result.isCompleted(), "milestone completed, got " + result);
        helper.assertTrue(burners.equals(List.of(1, 0, 0)), "burners of the actor, the mate and another team: " + burners);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theServerTickHandsTheGiftOver(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer player = member(helper, team);

        completedOnTheWebsite(server, team, COMPASS_MILESTONE);

        helper.succeedWhen(() -> {
            helper.assertTrue(count(player, COMPASS) == 1, "compasses: " + count(player, COMPASS));
            leave(player);
        });
    }

    @GameTest(template = PLATFORM)
    public static void aMilestoneRefusedByTheWebsiteAndDeliveredAgainGivesNothingMore(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer player = member(helper, team);
        deliverPipes(server, team, player.getUUID());
        MilestoneGifts.deliverWaiting(server);

        Progressions.dropCompletedKey(server, team, BURNER_MILESTONE);
        MilestoneResult again = deliverPipes(server, team, player.getUUID());
        MilestoneGifts.deliverWaiting(server);

        int burners = count(player, BURNER);
        leave(player);
        helper.assertTrue(again.isCompleted(), "completed a second time, got " + again);
        helper.assertTrue(burners == 1, "burners: " + burners);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void withNobodyOnlineTheFirstMemberBackGetsTheGift(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);

        completedOnTheWebsite(server, team, COMPASS_MILESTONE);
        MilestoneGifts.deliverWaiting(server);
        ServerPlayer first = member(helper, team);
        MilestoneGifts.deliverWaiting(server);
        ServerPlayer second = member(helper, team);
        MilestoneGifts.deliverWaiting(server);

        List<Integer> compasses = List.of(count(first, COMPASS), count(second, COMPASS));
        leave(first);
        leave(second);
        helper.assertTrue(compasses.equals(List.of(1, 0)), "compasses of the first and the second back: " + compasses);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aGiftThatDoesNotFitWaitsForRoom(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer player = member(helper, team);
        fillInventory(player);

        completedOnTheWebsite(server, team, COMPASS_MILESTONE);
        MilestoneGifts.deliverWaiting(server);
        int whileFull = count(player, COMPASS);
        player.getInventory().setItem(0, ItemStack.EMPTY);
        LootStash.deliver(player);
        LootStash.deliver(player);

        int withRoom = count(player, COMPASS);
        leave(player);
        helper.assertTrue(whileFull == 0 && withRoom == 1, "compasses while full and with room: " + whileFull + ", " + withRoom);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aPlayerInATutorialPlotIsPassedOverUntilTheyAreBack(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer player = member(helper, team);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.of(SavedInventory.capture(player))));

        completedOnTheWebsite(server, team, COMPASS_MILESTONE);
        MilestoneGifts.deliverWaiting(server);
        int inPlot = count(player, COMPASS);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.empty()));
        MilestoneGifts.deliverWaiting(server);

        int back = count(player, COMPASS);
        leave(player);
        helper.assertTrue(inPlot == 0 && back == 1, "compasses in the plot and after it: " + inPlot + ", " + back);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aRestartKeepsWhatWaitsAndNeverGrantsAGiftAgain(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        long given = GameTestIds.next();
        long waiting = GameTestIds.next();
        UUID player = UUID.randomUUID();
        MilestoneGiftLedger before = MilestoneGiftLedger.load(new CompoundTag(), registries);
        before.grant(given, COMPASS_GIFT, Optional.of(player));
        before.assign(before.waiting().getFirst(), player);
        before.grant(waiting, COMPASS_GIFT, Optional.empty());

        MilestoneGiftLedger after = MilestoneGiftLedger.load(before.save(new CompoundTag(), registries), registries);
        after.grant(given, COMPASS_GIFT, Optional.of(player));
        after.grant(waiting, COMPASS_GIFT, Optional.empty());

        List<Long> stillWaiting = after.waiting().stream().map(MilestoneGiftLedger.Grant::progressionId).toList();
        helper.assertTrue(stillWaiting.equals(List.of(waiting)), "progressions with a waiting gift after a restart: " + stillWaiting + ", expected " + waiting);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aGiftIsGivenOnceWhicheverPlayerFileACrashLeaves(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer player = member(helper, team);
        completedOnTheWebsite(server, team, COMPASS_MILESTONE);
        CompoundTag before = player.saveWithoutId(new CompoundTag());
        MilestoneGifts.deliverWaiting(server);
        CompoundTag after = player.saveWithoutId(new CompoundTag());
        GameProfile profile = player.getGameProfile();
        leave(player);

        for (CompoundTag file : List.of(before, after)) {
            ServerPlayer again = new FakePlayer(helper.getLevel(), profile);
            again.load(file);
            MilestoneGifts.deliverOwed(again);
            MilestoneGifts.deliverOwed(again);
            helper.assertTrue(count(again, COMPASS) == 1, "one compass after a restart, got " + count(again, COMPASS));
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anAccountResetLetsTheTeamEarnItsGiftsAgain(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = newTeam(server);
        ServerPlayer player = member(helper, team);
        completedOnTheWebsite(server, team, COMPASS_MILESTONE);
        MilestoneGifts.deliverWaiting(server);

        AccountResetCommand.reset(player).thenAccept(done -> {
            Progressions.dropCompletedKey(server, team, COMPASS_MILESTONE);
            completedOnTheWebsite(server, team, COMPASS_MILESTONE);
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(count(player, COMPASS) == 2, "compasses, one per run: " + count(player, COMPASS));
            leave(player);
        });
    }

    @GameTest(template = PLATFORM)
    public static void aGiftOfAMissingModIsLeftOutAndTheOthersStillLoad(GameTestHelper helper) {
        String text = "\"text\": {\"en\": \"a\", \"fr\": \"b\"}";
        ResourceLocation good = ResourceLocation.fromNamespaceAndPath("gametest", "good");
        Map<ResourceLocation, JsonElement> files = Map.of(
                good, JsonParser.parseString("{\"milestone\": \"a/b\", \"items\": [{\"id\": \"minecraft:stick\", \"count\": 2}], " + text + "}"),
                good.withPath("missing_mod"), JsonParser.parseString("{\"neoforge:conditions\": [{\"type\": \"neoforge:mod_loaded\", \"modid\": \"notinstalled\"}], "
                        + "\"milestone\": \"a/b\", \"items\": [{\"id\": \"notinstalled:thing\"}], " + text + "}"),
                good.withPath("unknown_item"), JsonParser.parseString("{\"milestone\": \"a/b\", \"items\": [{\"id\": \"minecraft:stick\"}, {\"id\": \"notinstalled:thing\"}], " + text + "}"),
                good.withPath("english_only"), JsonParser.parseString("{\"milestone\": \"a/b\", \"items\": [{\"id\": \"minecraft:stick\"}], \"text\": {\"en\": \"a\"}}"));

        Set<ResourceLocation> loaded = MilestoneGiftLoader.parse(files,
                new ConditionalOps<>(RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), ICondition.IContext.EMPTY)).keySet();

        helper.assertTrue(loaded.equals(Set.of(good)), "loaded: " + loaded);
        helper.succeed();
    }
}
