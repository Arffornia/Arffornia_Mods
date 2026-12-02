package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementCatalogue;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialBot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialFormatException;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialParser;
import fr.thegostsniperfr.arffornia.tutorial.TutorialRegistry;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Spec 023 engine on a real server, in the real world: steps, triggers, checkpoints, rewards once, tips, the bot. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialEngineGameTests {
    private TutorialEngineGameTests() {
    }

    static FakePlayer player(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    static TutorialDef register(String id, String json) {
        try {
            TutorialDef def = TutorialParser.parse(ResourceLocation.parse(id), JsonParser.parseString(json.replace("$ID", id)));
            TutorialRegistry.put(def);
            Tutorials.onReload();
            return def;
        } catch (TutorialFormatException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /**
     * Runs the bot and checks its result from the GameTest ticker: a test must not succeed from a server tick
     * callback, or its batch never finishes.
     */
    static void runBot(GameTestHelper helper, FakePlayer player, ResourceLocation id, Consumer<TutorialBot.Result> check) {
        AtomicReference<TutorialBot.Result> result = new AtomicReference<>();
        TutorialBot.start(player, id, result::set);
        helper.succeedWhen(() -> {
            helper.assertTrue(result.get() != null, "the bot is still playing");
            check.accept(result.get());
        });
    }

    private static String pos(BlockPos pos) {
        return "[" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]";
    }

    /** A world tutorial using every bot action that works outside a plot. */
    static TutorialDef worldTutorial(GameTestHelper helper, String id) {
        BlockPos place = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos area = helper.absolutePos(new BlockPos(3, 2, 3));
        return register(id, """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Test"}, "minutes": 1,
                 "space": {"type": "world"},
                 "rewards": [{"type": "item", "item": "minecraft:diamond", "count": 1}],
                 "steps": [
                   {"id": "place", "objective": {"en": "Place"}, "complete_when": {"trigger": "place_block", "block": "minecraft:oak_planks"},
                    "solution": [{"type": "place_block", "pos": PLACE, "block": "minecraft:oak_planks"}]},
                   {"id": "obtain", "objective": {"en": "Pick up"}, "complete_when": {"trigger": "item_obtained", "item": "#minecraft:logs", "count": 2},
                    "solution": [{"type": "obtain_item", "item": "minecraft:oak_log", "count": 2}]},
                   {"id": "screen", "objective": {"en": "Look"}, "complete_when": {"trigger": "screen_opened", "screen": "viewer"},
                    "solution": [{"type": "client_report", "trigger": "screen_opened", "screen": "viewer"}]},
                   {"id": "walk", "objective": {"en": "Walk"},
                    "complete_when": {"trigger": "enter_area", "area": {"from": AREA, "to": AREA, "relative": false}},
                    "solution": [{"type": "move_to", "pos": AREA}]},
                   {"id": "rest", "objective": {"en": "Wait"}, "checkpoint": false, "complete_when": {"trigger": "wait", "seconds": 0.5},
                    "solution": [{"type": "wait", "seconds": 0.5}]},
                   {"id": "break", "objective": {"en": "Break"}, "complete_when": {"trigger": "break_block", "block": "minecraft:oak_planks"},
                    "solution": [{"type": "break_block", "pos": PLACE}]}
                 ]}
                """.replace("PLACE", pos(place)).replace("AREA", pos(area)));
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aWorldTutorialPassesWithItsSolutionBot(GameTestHelper helper) {
        FakePlayer player = player(helper, "tutobot");
        TutorialDef def = worldTutorial(helper, "arffornia_test:bot_world");

        runBot(helper, player, def.id(), result -> {
            helper.assertTrue(result.passed(), "bot failed at " + result.step() + ": " + result.reason());
            helper.assertTrue(Tutorials.progress(player, def.id()).status() == TutorialStatus.COMPLETED, "completed");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 1, "reward granted");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 400)
    public static void theRewardIsGrantedOnceEvenOnReplay(GameTestHelper helper) {
        FakePlayer player = player(helper, "replayer");
        TutorialDef def = worldTutorial(helper, "arffornia_test:replay");

        AtomicReference<TutorialBot.Result> first = new AtomicReference<>();
        AtomicReference<TutorialBot.Result> second = new AtomicReference<>();
        TutorialBot.start(player, def.id(), done -> {
            first.set(done);
            helper.getLevel().setBlockAndUpdate(helper.absolutePos(new BlockPos(1, 2, 2)), Blocks.AIR.defaultBlockState());
            TutorialBot.start(player, def.id(), second::set);
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(second.get() != null, "the bot is still playing");
            helper.assertTrue(first.get().passed(), "first run: " + first.get().reason());
            helper.assertTrue(second.get().passed(), "replay: " + second.get().reason());
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 1, "one diamond, got " + player.getInventory().countItem(Items.DIAMOND));
            helper.assertTrue(Tutorials.progress(player, def.id()).attempts() == 2, "two attempts");
        });
    }

    @GameTest(template = "platform")
    public static void leavingPausesAtTheLastCheckpointAndBeginResumesThere(GameTestHelper helper) {
        FakePlayer player = player(helper, "resumer");
        TutorialDef def = worldTutorial(helper, "arffornia_test:resume");
        Tutorials.begin(player, def.id(), "command");
        Tutorials.skipStep(player);
        Tutorials.skipStep(player);

        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        helper.assertTrue(Tutorials.progress(player, def.id()).status() == TutorialStatus.PAUSED, "paused");
        helper.assertTrue("screen".equals(Tutorials.progress(player, def.id()).step()), "checkpoint screen");
        Tutorials.Begin begin = Tutorials.begin(player, def.id(), "command");

        helper.assertTrue(begin.outcome() == Tutorials.Outcome.RESUMED, "resumed, got " + begin.outcome());
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("screen"), "at screen");
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aNonCheckpointStepResumesAtThePreviousCheckpoint(GameTestHelper helper) {
        FakePlayer player = player(helper, "checkpoint");
        TutorialDef def = worldTutorial(helper, "arffornia_test:checkpoint");
        Tutorials.begin(player, def.id(), "command");
        Tutorials.goTo(player, "walk");
        Tutorials.goTo(player, "rest");

        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);

        helper.assertTrue("walk".equals(Tutorials.progress(player, def.id()).step()), "rest is no checkpoint, got " + Tutorials.progress(player, def.id()).step());
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aClientReportNeverCompletesAServerStepAndTheReverse(GameTestHelper helper) {
        FakePlayer player = player(helper, "cheater");
        TutorialDef def = worldTutorial(helper, "arffornia_test:client");
        Tutorials.begin(player, def.id(), "command");

        Tutorials.clientReport(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:oak_planks")));
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("place"), "a client cannot report a placement");
        Tutorials.goTo(player, "screen");
        TriggerBus.fire(player, TriggerEvent.of("screen_opened", Map.of("screen", "viewer")));
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("screen"), "a game event cannot fake a client report");
        Tutorials.clientReport(player, TriggerEvent.of("screen_opened", Map.of("screen", "viewer")));

        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("walk"), "the report paces the step");
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void skipTutorialMarksItSkippedAndEndsTheSession(GameTestHelper helper) {
        FakePlayer player = player(helper, "skipper");
        TutorialDef def = worldTutorial(helper, "arffornia_test:skip");
        Tutorials.begin(player, def.id(), "command");

        Tutorials.skipTutorial(player, def.id());

        helper.assertTrue(Tutorials.progress(player, def.id()).status() == TutorialStatus.SKIPPED, "skipped");
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "no session");
        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "no reward for skipping");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aStepWhoseSkipConditionHoldsIsDoneAtOnce(GameTestHelper helper) {
        FakePlayer player = player(helper, "ahead");
        player.getInventory().add(Items.EMERALD.getDefaultInstance());
        TutorialDef def = register("arffornia_test:skip_ahead", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Test"}, "minutes": 1, "space": {"type": "world"},
                 "steps": [
                   {"id": "get_emerald", "objective": {"en": "Get one"}, "skip_if": [{"type": "has_item", "item": "minecraft:emerald"}],
                    "complete_when": {"trigger": "item_obtained", "item": "minecraft:emerald"},
                    "solution": [{"type": "obtain_item", "item": "minecraft:emerald"}]},
                   {"id": "confirm", "objective": {"en": "Continue"}, "complete_when": {"trigger": "confirm"},
                    "solution": [{"type": "client_report", "trigger": "confirm"}]}
                 ]}
                """);

        Tutorials.begin(player, def.id(), "command");

        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("confirm"), "first step skipped");
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aTipFiresOnceAndGoesToTheLog(GameTestHelper helper) {
        FakePlayer player = player(helper, "tipped");
        register("arffornia_test:tips", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Tips"}, "minutes": 1, "space": {"type": "tips"},
                 "steps": [
                   {"id": "sponge", "objective": {"en": "A sponge"}, "category": "factory", "priority": "high",
                    "complete_when": {"trigger": "place_block", "block": "minecraft:wet_sponge"},
                    "on_complete": [{"type": "toast", "text": {"en": "A sponge"}}],
                    "solution": [{"type": "place_block", "pos": [0, 0, 0], "block": "minecraft:wet_sponge"}]}
                 ]}
                """);
        int[] shown = {0};
        TutorialHooks counter = new TutorialHooks() {
            @Override
            public void tipShown(net.minecraft.server.level.ServerPlayer target, TutorialDef def, fr.thegostsniperfr.arffornia.tutorial.TutorialStep tip) {
                if (target == player) {
                    shown[0]++;
                }
            }
        };
        Tutorials.addHooks(counter);
        TriggerEvent sponge = TriggerEvent.of("place_block", Map.of("block", "minecraft:wet_sponge"));

        TriggerBus.fire(player, sponge);
        TriggerBus.fire(player, sponge);
        Tutorials.removeHooks(counter);

        helper.assertTrue(shown[0] == 1, "shown once, got " + shown[0]);
        helper.assertTrue(player.getData(ModAttachments.TUTORIALS).tipsLog().contains("arffornia_test:tips/sponge"), "in the log");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aSwitchedOffCategoryShowsNoTip(GameTestHelper helper) {
        FakePlayer player = player(helper, "builder");
        register("arffornia_test:tips_off", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Tips"}, "minutes": 1, "space": {"type": "tips"},
                 "steps": [
                   {"id": "slime", "objective": {"en": "Slime"}, "category": "factory", "priority": "high",
                    "complete_when": {"trigger": "place_block", "block": "minecraft:slime_block"},
                    "solution": [{"type": "place_block", "pos": [0, 0, 0], "block": "minecraft:slime_block"}]}
                 ]}
                """);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withCategory("factory", false));

        TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "minecraft:slime_block")));

        helper.assertTrue(player.getData(ModAttachments.TUTORIALS).tipsSeen().isEmpty(), "no tip in a category switched off");
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void finishingTheBaseTutorialUnlocksLiftoffThroughTheTriggerBus(GameTestHelper helper) {
        FakePlayer player = player(helper, "liftoff");
        Achievements.useCatalogue(AchievementCatalogue.bundled());
        java.util.Optional<TutorialDef> shipped = TutorialRegistry.get(ResourceLocation.parse("arffornia:new_player"));
        TutorialDef def = register("arffornia:new_player", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Test"}, "minutes": 1, "space": {"type": "world"},
                 "steps": [{"id": "rest", "objective": {"en": "Wait"}, "complete_when": {"trigger": "wait", "seconds": 0.2},
                            "solution": [{"type": "wait", "seconds": 0.2}]}]}
                """);

        runBot(helper, player, def.id(), result -> {
            TutorialRegistry.remove(java.util.Set.of(def.id()));
            shipped.ifPresent(TutorialRegistry::put);
            Tutorials.onReload();
            helper.assertTrue(result.passed(), result.reason());
            helper.assertTrue(player.getData(ModAttachments.ACHIEVEMENTS).has("arffornia:liftoff", 1), "liftoff unlocked");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theBotReportsTheStepThatDoesNotComplete(GameTestHelper helper) {
        FakePlayer player = player(helper, "stuck");
        TutorialDef def = register("arffornia_test:stuck", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Test"}, "minutes": 1, "space": {"type": "world"},
                 "steps": [{"id": "wrong", "objective": {"en": "Craft"}, "complete_when": {"trigger": "item_crafted", "item": "minecraft:diamond_block"},
                            "solution": [{"type": "craft_item", "item": "minecraft:gold_block"}]}]}
                """);

        runBot(helper, player, def.id(), result ->
                helper.assertTrue(!result.passed() && "wrong".equals(result.step()), "fails at wrong, got " + result));
    }
}
