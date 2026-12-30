package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementState;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.help.NextSteps;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.paths.InMemoryPathsClient;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.paths.PathState;
import fr.thegostsniperfr.arffornia.paths.PlayerPath;
import fr.thegostsniperfr.arffornia.paths.QuestCatalogue;
import fr.thegostsniperfr.arffornia.paths.QuestDef;
import fr.thegostsniperfr.arffornia.paths.QuestOutbox;
import fr.thegostsniperfr.arffornia.paths.Quests;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.stats.Stats;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** The quests of a path: counted by the game, given by the website, each once whatever happens on the way. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class QuestGameTests {
    private static final String BATCH = "quests";
    private static final String COGS = "arffornia:workshop/test_cogs";
    private static final String ADVANCEMENT = "arffornia:workshop/test_advancement";
    private static final String PIPES = "arffornia:workshop/test_pipes";
    private static final String PARTS = "arffornia:workshop/test_parts";
    private static final String MORE_PARTS = "arffornia:workshop/test_more_parts";
    private static final String EGGS = "arffornia:workshop/test_eggs";
    private static final String WHEEL = "arffornia:workshop/test_wheel";
    private static final String WHEAT = "arffornia:workshop/test_wheat";

    private QuestGameTests() {
    }

    private static String quest(String key, int target, String criteria) {
        return """
                {"key": "%s", "path": "workshop", "band": "early", "xp": 50, "arffs": 30, "version": 1,
                 "name": {"en": "Test", "fr": "Essai"}, "target": %d, "criteria": %s}""".formatted(key, target, criteria);
    }

    @BeforeBatch(batch = BATCH)
    public static void publish(ServerLevel level) {
        Quests.useCatalogue(QuestCatalogue.parse("{\"version\": \"test\", \"quests\": [" + String.join(",",
                quest("arffornia:workshop/test_future_trigger", 5, "{\"trigger\": \"market_delivered\", \"count\": true}"),
                quest("arffornia:workshop/test_future_condition", 1, "{\"trigger\": \"item_crafted\", \"conditions\": [{\"type\": \"distance_from_home\", \"min\": 200}]}"),
                quest("arffornia:workshop/test_future_argument", 1, "{\"trigger\": \"interact_block\", \"block_prefix\": \"comforts:\"}"),
                quest(COGS, 3, "{\"trigger\": \"item_crafted\", \"item\": \"minecraft:clock\", \"count\": true}"),
                quest(ADVANCEMENT, 1, "{\"trigger\": \"advancement_earned\", \"advancement\": \"minecraft:story/root\"}"),
                quest(PIPES, 2, "{\"trigger\": \"place_block\", \"block\": \"minecraft:stone\", \"count\": true, \"distinct_positions\": true}"),
                quest(WHEAT, 1000, "{\"trigger\": \"item_obtained\", \"item\": \"minecraft:wheat\", \"count\": true}"),
                quest("arffornia:workshop/test_later", 1,
                        "{\"trigger\": \"item_crafted\", \"item\": \"minecraft:clock\", \"conditions\": [{\"type\": \"stage_at_least\", \"n\": 2}]}"),
                quest("arffornia:workshop/test_unknown_stat", 5, "{\"trigger\": \"stat_reached\", \"stat\": \"minecraft:custom:minecraft.not_a_stat\"}"),
                quest(PARTS, 10, "{\"trigger\": \"machine_output\", \"count\": true}"),
                quest("arffornia:workshop/test_many_apples", 32, "{\"trigger\": \"item_obtained\", \"item\": \"minecraft:apple\", \"count\": true}"),
                quest("arffornia:workshop/test_few_apples", 8, "{\"trigger\": \"item_obtained\", \"item\": \"minecraft:apple\", \"count\": true}"),
                quest(WHEEL, 1, "{\"trigger\": \"place_block\", \"block\": \"minecraft:barrel\", \"conditions\": [{\"type\": \"team_has\", \"milestone\": \"tutorial/first_power\"}]}"),
                quest("arffornia:workshop/test_few_eggs", 8, "{\"trigger\": \"item_obtained\", \"item\": \"minecraft:egg\", \"count\": true, \"conditions\": [{\"type\": \"team_has\", \"milestone\": \"tutorial/first_power\"}]}"),
                quest(EGGS, 32, "{\"trigger\": \"item_obtained\", \"item\": \"minecraft:egg\", \"count\": true}"),
                quest(MORE_PARTS, 100, "{\"trigger\": \"machine_output\", \"count\": true, \"conditions\": []}"),
                quest("arffornia:workshop/test_missing_mod", 1, "{\"trigger\": \"item_crafted\", \"item\": \"not_installed:gear\"}")) + "]}"));
    }

    @AfterBatch(batch = BATCH)
    public static void unpublish(ServerLevel level) {
        Quests.useCatalogue(QuestCatalogue.EMPTY);
    }

    private static InMemoryPathsClient website() {
        return (InMemoryPathsClient) PathMeeting.client();
    }

    private static ServerPlayer onWorkshopPath(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        website().switchTo(player.getUUID(), "workshop");
        Quests.onJoin(player);
        return player;
    }

    private static void craftClocks(ServerPlayer player, int count) {
        TriggerBus.fire(player, TriggerEvent.of("item_crafted", Map.of("item", "minecraft:clock")).withAmount(count));
    }

    private static boolean isDone(ServerPlayer player, String quest) {
        return player.getData(ModAttachments.QUESTS).has(quest, QuestDef.DONE);
    }

    private static List<QuestOutbox.Entry> unsent(ServerPlayer player) {
        return QuestOutbox.get(player.server).of(player.getUUID());
    }

    private static int xp(ServerPlayer player) {
        return website().xpOf(player.getUUID(), "workshop");
    }

    private static List<String> reports(ServerPlayer player) {
        return website().reportsOf(player.getUUID());
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestCountsToItsTargetAndIsSentOnce(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);

        craftClocks(player, 2);
        boolean early = isDone(player, COGS);
        craftClocks(player, 1);
        craftClocks(player, 64);
        Quests.onJoin(player);
        craftClocks(player, 64);

        helper.assertTrue(!early, "2 of 3 is not done");
        helper.assertTrue(isDone(player, COGS), "3 of 3 is done");
        helper.assertTrue(reports(player).equals(List.of(COGS)), "sent once, also after coming back, got " + reports(player));
        helper.assertTrue(xp(player) == 50 && player.getData(ModAttachments.PATHS).standings().get("workshop").xp() == 50, "its points are on both sides");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestDoneDuringAnOutageIsSentAfterARestart(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        website().goDownFor(player.getUUID());
        craftClocks(player, 3);

        CompoundTag saved = QuestOutbox.get(player.server).save(new CompoundTag(), player.registryAccess());
        List<QuestOutbox.Entry> reloaded = QuestOutbox.load(saved, player.registryAccess()).of(player.getUUID());
        List<QuestOutbox.Entry> waiting = unsent(player);
        website().answerAgainFor(player.getUUID());
        Quests.flush(player.server, player.getUUID());

        helper.assertTrue(waiting.size() == 1 && reloaded.equals(waiting), "the world keeps what was not sent, got " + reloaded);
        helper.assertTrue(xp(player) == 50 && unsent(player).isEmpty(), "sent once the website answers");
        leaveServer(player);
        helper.succeed();
    }

    /** The player file is saved without the world's: a crash in between forgets the entry but not the quest. */
    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestLostFromTheOutboxByACrashIsSentAtTheNextJoin(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        website().goDownFor(player.getUUID());
        craftClocks(player, 3);
        QuestOutbox.get(player.server).forget(player.getUUID());
        website().answerAgainFor(player.getUUID());

        Quests.onJoin(player);

        helper.assertTrue(xp(player) == 50 && unsent(player).isEmpty(), "sent at the join, got " + xp(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aRetryAfterALostAnswerDoesNotCountTwice(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        website().loseAnswersFor(player.getUUID());
        craftClocks(player, 3);
        int waiting = unsent(player).size();
        website().answerAgainFor(player.getUUID());

        Quests.flush(player.server, player.getUUID());

        helper.assertTrue(waiting == 1, "kept while no answer came");
        helper.assertTrue(reports(player).equals(List.of(COGS, COGS)), "sent again, got " + reports(player));
        helper.assertTrue(xp(player) == 50 && unsent(player).isEmpty(), "counted once, got " + xp(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void onlyTheQuestsThisServerCanFollowAreShown(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);

        List<String> shown = Quests.open(player).stream().map(QuestDef::id).toList();
        craftClocks(player, 1);

        helper.assertTrue(shown.equals(List.of(COGS, ADVANCEMENT, PIPES, WHEAT, PARTS, "arffornia:workshop/test_many_apples", "arffornia:workshop/test_few_apples", EGGS, MORE_PARTS)), "nothing unreadable, locked or from a missing mod, got " + shown);
        helper.assertTrue(reports(player).isEmpty(), "and none of those is finished by accident, got " + reports(player));
        helper.assertTrue(Quests.open(player).stream().filter(quest -> quest.id().equals(COGS)).mapToLong(quest -> Quests.progress(player, quest)).sum() == 1,
                "the others still count");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void anAdvancementEarnedBeforeThePickFinishesItsQuest(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        AdvancementHolder root = player.server.getAdvancements().get(ResourceLocation.withDefaultNamespace("story/root"));
        root.value().criteria().keySet().forEach(criterion -> player.getAdvancements().award(root, criterion));
        boolean before = isDone(player, ADVANCEMENT);

        PathMeeting.choose(player, "workshop");

        helper.assertTrue(!before, "no quest without a path");
        helper.assertTrue(isDone(player, ADVANCEMENT) && xp(player) == 50, "finished by the pick, got " + xp(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestOfAnotherPathWaitsForThePlayerToComeBackToIt(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        website().switchTo(player.getUUID(), "arcane");
        craftClocks(player, 3);
        List<QuestOutbox.Entry> kept = unsent(player);
        Quests.flush(player.server, player.getUUID());
        int reportsWhileAway = reports(player).size();
        website().switchTo(player.getUUID(), "workshop");

        Quests.onJoin(player);

        helper.assertTrue(kept.size() == 1 && kept.getFirst().held(), "kept, got " + kept);
        helper.assertTrue(reportsWhileAway == 1, "not sent again while away, got " + reportsWhileAway);
        helper.assertTrue(xp(player) == 50 && unsent(player).isEmpty(), "counted once back, got " + xp(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestTheWebsiteNoLongerKnowsIsDropped(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        // Placed blocks: no other test of this batch finishes this quest.
        website().retire(PIPES);
        TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:stone")).at(new BlockPos(1, 1, 1)));
        TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:stone")).at(new BlockPos(1, 1, 1)));
        boolean samePlaceTwice = isDone(player, PIPES);
        TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:stone")).at(new BlockPos(2, 1, 1)));

        Quests.onJoin(player);

        helper.assertTrue(!samePlaceTwice && isDone(player, PIPES), "a place counts once");
        helper.assertTrue(reports(player).equals(List.of(PIPES)) && unsent(player).isEmpty(), "asked once, then forgotten, got " + reports(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void whatIsDoneGoesOutBeforeAnotherPathIsAsked(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        website().goDownFor(player.getUUID());
        craftClocks(player, 3);
        website().answerAgainFor(player.getUUID());

        PathMeeting.choose(player, "arcane");

        helper.assertTrue(xp(player) == 50 && unsent(player).isEmpty(), "sent with the choice, got " + xp(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aResetThatEndsAfterThePlayerLeftClearsTheirQuestsAtTheNextJoin(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        craftClocks(player, 3);
        leaveServer(player);
        Quests.forget(player.server, player.getUUID());
        ServerPlayer back = TutorialPlotGameTests.join(player.server, player.getGameProfile(), helper.getLevel());
        boolean stillInTheFile = isDone(back, COGS);

        Quests.onJoin(back);

        helper.assertTrue(stillInTheFile, "the player file kept the quest");
        helper.assertTrue(!isDone(back, COGS), "the quest can be done again");
        leaveServer(back);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void theScreenShowsWhereThePlayerStandsWithTheMostAdvancedQuestFirst(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        craftClocks(player, 2);

        PathMeeting.open(player);

        ClientboundPathsPacket.Standing standing = PathMeetingGameTests.shown(player).flatMap(ClientboundPathsPacket::standing).orElseThrow();
        ClientboundPathsPacket.Quest first = standing.quests().getFirst();
        helper.assertTrue(standing.level() == 1 && standing.nextLevelXp() == 200 && standing.quests().size() == 3, "level and open quests, got " + standing);
        helper.assertTrue(first.progress() == 2 && first.target() == 3 && first.icon().is(Items.CLOCK), "the nearest to its end comes first, got " + first);
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aPathAnsweredAfterARespawnGoesToThePlayerWhoCameBack(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        CompletableFuture<Void> answer = website().delayChoiceOf(player.getUUID());
        PathMeeting.choose(player, "workshop");
        ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);

        answer.complete(null);

        helper.assertTrue(PathMeeting.known(respawned).equals(Optional.of(PlayerPath.WORKSHOP)), "on the path they chose");
        leaveServer(respawned);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void theTitleOfTheLevelStandsBesideTheNameInThePlayerListOnly(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        player.refreshTabListName();
        Component before = player.getTabListDisplayName();

        PathMeeting.choose(player, "workshop");

        Component listed = player.getTabListDisplayName();
        helper.assertTrue(before == null, "no title without a path, got " + before);
        helper.assertTrue(listed != null && listed.getString().endsWith("Tinkerer"), "the first title, got " + listed);
        helper.assertTrue(!player.getDisplayName().getString().contains("Tinkerer"), "the name used in chat stays bare");
        leaveServer(player);
        helper.succeed();
    }

    private static long toasts(ServerPlayer player, ClientboundAchievementToastPacket.Kind kind) {
        return ClientPackets.sentTo(player, ClientboundAchievementToastPacket.class).filter(toast -> toast.kind() == kind).count();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aFinishedQuestIsToldOnceAndTheFirstPickGivesNoNewTitle(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        PathMeeting.choose(player, "workshop");

        craftClocks(player, 3);
        Quests.onJoin(player);

        helper.assertTrue(toasts(player, ClientboundAchievementToastPacket.Kind.QUEST) == 1, "one toast for the quest");
        helper.assertTrue(toasts(player, ClientboundAchievementToastPacket.Kind.LEVEL) == 0, "the first title comes with the path");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void anOldReadThatArrivesLateDoesNotTakeBackTheNewLevel(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        TriggerBus.fire(player, TriggerEvent.of("tutorial_completed", Map.of("tutorial", TutorialUi.NEW_PLAYER.toString(), "party", 1)));
        craftClocks(player, 3);
        CompletableFuture<Void> oldRead = website().delayMeetingOf(player.getUUID());
        Quests.onJoin(player);
        TriggerBus.fire(player, TriggerEvent.of("advancement_earned", Map.of("advancement", "minecraft:story/root")));

        oldRead.complete(null);
        int level = player.getData(ModAttachments.PATHS).levelOf("workshop");
        Quests.onJoin(player);

        helper.assertTrue(level == 2, "still at the second level, got " + level);
        helper.assertTrue(toasts(player, ClientboundAchievementToastPacket.Kind.LEVEL) == 1, "told once");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void comingBackToAPathPromisesNoSecondKit(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        website().switchTo(player.getUUID(), "arcane");
        Quests.onJoin(player);
        website().switchTo(player.getUUID(), "workshop");

        PathMeeting.choose(player, "workshop");

        ClientboundPathsPacket shown = PathMeetingGameTests.shown(player).orElseThrow();
        helper.assertTrue(shown.status() == ClientboundPathsPacket.Status.RETURNED, "back, not chosen, got " + shown.status());
        helper.assertTrue(shown.offers().stream().filter(ClientboundPathsPacket.Offer::started).count() == 2, "two paths already started");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void theHelpProposesTheMostAdvancedQuest(GameTestHelper helper) {
        ServerPlayer player = NextStepsGameTests.withoutTheTour(helper);
        website().switchTo(player.getUUID(), "workshop");
        Quests.onJoin(player);
        craftClocks(player, 2);

        helper.assertTrue(NextSteps.of(player).stream().anyMatch(step -> step.show() == NextStep.Show.PATHS && step.icon().is(Items.CLOCK)),
                "the clocks are proposed, got " + NextSteps.of(player));
        leaveServer(player);
        helper.succeed();
    }

    /** A new explorer saw "6 biomes", "30 biomes" and "45 biomes", and none of the easy quests beside them. */
    @GameTest(template = "platform", batch = BATCH)
    public static void theSameThingToDoIsProposedOnceWithItsNearestTarget(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        TriggerBus.fire(player, TriggerEvent.of("machine_output", Map.of("machine", "arffornia:smelter")).withAmount(5));

        List<String> proposed = Quests.next(player).stream().map(QuestDef::id).toList();
        long further = Quests.open(player).stream().filter(quest -> quest.id().equals(MORE_PARTS)).mapToLong(quest -> Quests.progress(player, quest)).sum();

        helper.assertTrue(proposed.size() == 3 && proposed.getFirst().equals(PARTS) && !proposed.contains(MORE_PARTS), "the nearest one and two other quests, got " + proposed);
        helper.assertTrue(further == 5, "the further one still counts, got " + further);
        leaveServer(player);
        helper.succeed();
    }

    private static List<String> proposed(ServerPlayer player) {
        return Quests.next(player).stream().map(QuestDef::id).toList();
    }

    private static String missing(ServerPlayer player, String quest) {
        return Quests.catalogue().quests().stream().filter(def -> def.id().equals(quest)).findFirst().flatMap(def -> Quests.missing(player, def))
                .map(Component::getString).orElse("");
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void ofTwoTargetsNotStartedTheSmallerIsProposed(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        List<String> easy = List.of(COGS, ADVANCEMENT, PIPES, WHEAT);
        AchievementState done = player.getData(ModAttachments.QUESTS);
        for (String quest : easy) {
            done = done.withUnlock(quest, QuestDef.DONE, 1L);
        }
        player.setData(ModAttachments.QUESTS, done);

        List<String> proposed = proposed(player);

        helper.assertTrue(proposed.contains("arffornia:workshop/test_few_apples") && !proposed.contains("arffornia:workshop/test_many_apples"), "8 apples, not 32, got " + proposed);
        leaveServer(player);
        helper.succeed();
    }

    /** "First batch" stood before "Alloy run" for a player without any machine. */
    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestThatNeedsAMachineComesAfterTheOthersAndSaysSo(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        List<String> without = proposed(player);
        String said = missing(player, PARTS);
        player.awardStat(Stats.ITEM_USED.get(ModBlocks.SMELTER_CONTROLLER.get().asItem()));

        helper.assertTrue(!without.contains(PARTS), "three quests can be done without a machine, got " + without);
        helper.assertTrue(!said.isEmpty(), "the machine is named");
        helper.assertTrue(missing(player, PARTS).isEmpty(), "nothing is missing once a Smelter stands");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestThatWaitsForAGoalIsShownLastWithTheNameOfTheGoal(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        AchievementState done = player.getData(ModAttachments.QUESTS);
        for (QuestDef quest : Quests.open(player)) {
            if (!quest.id().equals(COGS)) {
                done = done.withUnlock(quest.id(), QuestDef.DONE, 1L);
            }
        }
        player.setData(ModAttachments.QUESTS, done);
        String goal = ProgressionModels.current(player.server).titleOf("tutorial/first_power", "en_us");

        List<String> before = proposed(player);
        PathMeeting.open(player);
        List<ClientboundPathsPacket.Quest> shown = PathMeetingGameTests.shown(player).flatMap(ClientboundPathsPacket::standing).orElseThrow().quests();
        Progressions.recordCompletedKey(player.server, Progressions.activeProgressionOf(player), "tutorial/first_power");

        helper.assertTrue(before.getFirst().equals(COGS) && before.contains(WHEEL), "what can be done first, then the one that waits, got " + before);
        helper.assertTrue(shown.getFirst().missing().isEmpty() && shown.getLast().missing().map(Component::getString).orElse("").contains(goal), "the goal is named, got " + shown);
        helper.assertTrue(missing(player, WHEEL).isEmpty(), "nothing is missing once the goal is done");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aQuestThatWaitsDoesNotHideTheSameThingThatCanBeDone(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        AchievementState done = player.getData(ModAttachments.QUESTS);
        for (QuestDef quest : Quests.open(player)) {
            if (!quest.id().equals(EGGS)) {
                done = done.withUnlock(quest.id(), QuestDef.DONE, 1L);
            }
        }
        player.setData(ModAttachments.QUESTS, done);

        List<String> proposed = proposed(player);

        helper.assertTrue(proposed.equals(List.of(EGGS, WHEEL)), "32 eggs can be done, 8 eggs wait for a goal, got " + proposed);
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 200)
    public static void aChoiceReadWithThePathsAskedMeanwhileStaysOnScreen(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    PathMeeting.forget(player.getUUID());
                    CompletableFuture<Void> read = website().delayMeetingOf(player.getUUID());
                    PathMeeting.choose(player, "workshop");
                    helper.runAfterDelay(5, () -> PathMeeting.open(player));
                    helper.runAfterDelay(10, () -> read.complete(null));
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    Optional<ClientboundPathsPacket.Status> last = PathMeetingGameTests.shown(player).map(ClientboundPathsPacket::status);
                    helper.assertTrue(last.equals(Optional.of(ClientboundPathsPacket.Status.CHOSEN)), "the choice is what they read, got " + last);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void theScreenOffersTheKitOnlyWhileItWaits(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        AtomicBoolean waits = new AtomicBoolean(true);
        PathMeeting.askKitWith(asked -> CompletableFuture.completedFuture(waits.get() && asked.equals(player.getUUID())));

        PathMeeting.open(player);
        boolean before = PathMeetingGameTests.shown(player).flatMap(ClientboundPathsPacket::standing).orElseThrow().kitWaits();
        waits.set(false);
        PathMeeting.open(player);
        boolean after = PathMeetingGameTests.shown(player).flatMap(ClientboundPathsPacket::standing).orElseThrow().kitWaits();
        PathMeeting.askKitWith(asked -> CompletableFuture.completedFuture(false));

        helper.assertTrue(before && !after, "offered while it waits, gone once taken, got " + before + " then " + after);
        leaveServer(player);
        helper.succeed();
    }

    /** Escape, then "My path" again while the choice is on its way: the choice is what the player must read. */
    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 200)
    public static void aChoiceAnsweredAfterThePathsWereAskedAgainStaysOnScreen(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        CompletableFuture<Void> answer = website().delayChoiceOf(player.getUUID());
        PathMeeting.choose(player, "workshop");
        PathMeeting.open(player);

        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> answer.complete(null))
                .thenWaitUntil(() -> helper.assertTrue(PathMeetingGameTests.shown(player).map(ClientboundPathsPacket::status).equals(Optional.of(ClientboundPathsPacket.Status.CHOSEN)), "chosen"))
                .thenIdle(45)
                .thenExecute(() -> {
                    ClientboundPathsPacket.Status last = PathMeetingGameTests.shown(player).orElseThrow().status();
                    helper.assertTrue(last == ClientboundPathsPacket.Status.CHOSEN, "still chosen, got " + last);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = BATCH, timeoutTicks = 200)
    public static void aFrozenWebsiteStillLetsThePlayerReadTheirQuests(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        PathMeeting.forget(player.getUUID());
        CompletableFuture<Void> answer = website().delayMeetingOf(player.getUUID());

        PathMeeting.open(player);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(PathMeetingGameTests.shown(player).isPresent(), "the screen opens without the website"))
                .thenExecute(() -> {
                    ClientboundPathsPacket shown = PathMeetingGameTests.shown(player).orElseThrow();
                    helper.assertTrue(shown.status() == ClientboundPathsPacket.Status.UNAVAILABLE, "says the website is silent, got " + shown.status());
                    helper.assertTrue(shown.standing().filter(mine -> !mine.quests().isEmpty()).isPresent(), "with the quests the game remembers");
                    answer.complete(null);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(PathMeetingGameTests.shown(player).orElseThrow().status() == ClientboundPathsPacket.Status.UNAVAILABLE,
                            "a late answer does not open the screen again");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void theTourGivesItsPointsOnceEvenBeforeThePick(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        TriggerEvent done = TriggerEvent.of("tutorial_completed", Map.of("tutorial", TutorialUi.NEW_PLAYER.toString(), "party", 1));

        TriggerBus.fire(player, done);
        TriggerBus.fire(player, done);
        PathMeeting.choose(player, "workshop");

        helper.assertTrue(xp(player) == 100 && unsent(player).isEmpty(), "100 points wait for the pick, got " + xp(player));
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aCreativePlayerFinishesNothing(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        player.setGameMode(GameType.CREATIVE);

        craftClocks(player, 3);

        helper.assertTrue(!isDone(player, COGS) && reports(player).isEmpty(), "nothing counts in creative");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void resettingThePathsForgetsTheQuests(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        UUID id = player.getUUID();
        website().goDownFor(id);
        craftClocks(player, 3);

        Quests.forget(player.server, id);

        helper.assertTrue(unsent(player).isEmpty() && player.getData(ModAttachments.QUESTS).equals(AchievementState.EMPTY)
                && player.getData(ModAttachments.PATHS).equals(PathState.EMPTY), "a first join again");
        leaveServer(player);
        helper.succeed();
    }

    private static ServerPlayer onPlatform(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        player.setPos(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        return player;
    }

    private static void pickUp(ServerPlayer player, ItemEntity item) {
        item.setNoPickUpDelay();
        item.playerTouch(player);
    }

    private static void pickHarvestedWheat(ServerPlayer player, int count) {
        pickUp(player, new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(Items.WHEAT, count)));
    }

    private static long wheatCounted(ServerPlayer player) {
        return player.getData(ModAttachments.QUESTS).progressOf(WHEAT);
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aStackAPlayerThrewDoesNotCountAsObtainedForAnyone(GameTestHelper helper) {
        ServerPlayer player = onPlatform(helper);
        ServerPlayer friend = onPlatform(helper);

        pickHarvestedWheat(player, 5);
        pickUp(player, player.drop(new ItemStack(Items.WHEAT, 64), true));
        pickUp(player, player.drop(new ItemStack(Items.WHEAT, 64), false));
        pickUp(friend, player.drop(new ItemStack(Items.WHEAT, 64), true));

        helper.assertTrue(wheatCounted(player) == 5, "only the harvest counts, got " + wheatCounted(player));
        helper.assertTrue(wheatCounted(friend) == 0, "nothing for a friend, got " + wheatCounted(friend));
        leaveServer(player);
        leaveServer(friend);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void whatAPlayerDropsByDyingDoesNotCountAsObtained(GameTestHelper helper) {
        ServerPlayer player = onPlatform(helper);
        ServerPlayer friend = onPlatform(helper);
        player.getInventory().add(new ItemStack(Items.WHEAT, 64));

        player.die(player.damageSources().generic());
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3), item -> item.getItem().is(Items.WHEAT));
        dropped.forEach(item -> pickUp(friend, item));

        helper.assertTrue(friend.getInventory().countItem(Items.WHEAT) == 64, "the friend took the 64 wheat");
        helper.assertTrue(wheatCounted(friend) == 0, "none counts, got " + wheatCounted(friend));
        leaveServer(player);
        leaveServer(friend);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aResetReachesThePlayerWhoRespawnedDuringTheLogin(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        craftClocks(player, 3);
        leaveServer(player);
        Quests.forget(player.server, player.getUUID());
        ServerPlayer loggedIn = TutorialPlotGameTests.join(player.server, player.getGameProfile(), helper.getLevel());
        ServerPlayer respawned = player.server.getPlayerList().respawn(loggedIn, false, Entity.RemovalReason.KILLED);
        boolean stillHad = isDone(respawned, COGS);

        Quests.onJoin(loggedIn);

        helper.assertTrue(stillHad, "the respawned player had the quest");
        helper.assertTrue(!isDone(respawned, COGS), "the quest can be done again");
        leaveServer(respawned);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void anErrorWhileTakingAnAnswerDoesNotBlockTheNextReports(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        TriggerBus.fire(player, TriggerEvent.of("tutorial_completed", Map.of("tutorial", TutorialUi.NEW_PLAYER.toString(), "party", 1)));
        craftClocks(player, 3);
        Quests.onKitWaiting(ignored -> {
            throw new IllegalStateException("thrown by the test");
        });
        try {
            TriggerBus.fire(player, TriggerEvent.of("advancement_earned", Map.of("advancement", "minecraft:story/root")));
        } finally {
            Quests.onKitWaiting(ignored -> {
            });
        }

        TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:stone")).at(new BlockPos(1, 1, 1)));
        TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:stone")).at(new BlockPos(2, 1, 1)));

        helper.assertTrue(reports(player).contains(PIPES) && unsent(player).isEmpty(), "the next quest is sent, got " + reports(player));
        leaveServer(player);
        helper.succeed();
    }

    /** They had played the first steps before: only their path is left to say what to do. */
    @GameTest(template = "platform", timeoutTicks = 900, batch = BATCH)
    public static void whoReplaysTheTourToItsEndIsToldTheNextQuestOfTheirPath(GameTestHelper helper) {
        ServerPlayer player = onWorkshopPath(helper);
        Tutorials.begin(player, TutorialUi.FIRST_STEPS, "test");
        Tutorials.leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "in the plot"))
                .thenExecute(() -> Tutorials.goTo(player, "liftoff"))
                .thenWaitUntil(() -> helper.assertTrue(PathMeetingGameTests.toldNext(player).isPresent(), "told what is next"))
                .thenExecute(() -> {
                    helper.assertTrue(!TutorialDimension.isIn(player), "home");
                    helper.assertTrue(PathMeetingGameTests.shown(player).isEmpty(), "their path is not asked again");
                    helper.assertTrue(PathMeetingGameTests.toldNext(player).get().show() == NextStep.Show.PATHS && PathMeetingGameTests.toldNext(player).get().arg().startsWith("arffornia:workshop/"), "a quest of their path, got " + PathMeetingGameTests.toldNext(player).get());
                    leaveServer(player);
                })
                .thenSucceed();
    }
}
