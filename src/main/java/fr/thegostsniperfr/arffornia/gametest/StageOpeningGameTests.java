package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.network.ClientboundCargoShotPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundStageOpenedPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.StageNews;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.tutorial.SavedInventory;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** A stage that opens: the biggest flight, whatever the rocket was doing, and the news told once to everybody in the team. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class StageOpeningGameTests {
    private static final String PLATFORM = SpaceElevatorBuildGameTests.PLATFORM, BATCH = "stage_opening";

    private StageOpeningGameTests() {
    }

    private record Site(GameTestHelper helper, int team, FakePlayer builder, SpaceElevatorBlockEntity elevator) {
        static Site atStageOne(GameTestHelper helper) {
            int team = GameTestIds.next();
            FakePlayer builder = SpaceElevatorBuildGameTests.builder(helper, team);
            SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, builder, team, new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron", 1));
            elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            return new Site(helper, team, builder, elevator);
        }

        /** The website said that the team is at {@code stage}. */
        void open(int stage) {
            ProgressionBackends.fake().setStage(team, stage, 0, 5, 0.8, "arffornia:seed_core", 4);
            ProgressionSnapshot now = Progressions.find(helper.getLevel().getServer(), team).orElseThrow();
            Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, now.completedMilestones(), now.currentMilestoneId(), false, now.completedKeys(), stage, now.targetKey()));
        }

        long now() {
            return helper.getLevel().getGameTime();
        }

        /** Jumps to {@code seconds} into the flight under way. */
        void jump(double seconds) {
            RocketShow show = elevator.pad().show();
            elevator.pad().setShow(RocketShow.at(show.size(), show.level(), now() - Math.round(seconds * 20)));
            elevator.flightChanged();
        }

        ServerPlayer mate() {
            ServerPlayer mate = TeamGoalGameTests.join(helper, team);
            mate.setData(ModAttachments.ACTIVE_PROGRESSION, (long) team);
            StageNews.tell(mate);
            return mate;
        }

        RocketShow.Size flight() {
            return elevator.pad().show() == null ? null : elevator.pad().show().size();
        }

        void done(ServerPlayer... mates) {
            List.of(mates).forEach(mate -> mate.server.getPlayerList().remove(mate));
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.succeed();
        }
    }

    private static List<ClientboundStageOpenedPacket> news(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundStageOpenedPacket.class).toList();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aStageThatOpensSendsTheRocketUpAndLeavesTheGoalOnTheQuay(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.pad().bringModule(1, "arffornia:seed_core");

        site.open(2);

        helper.assertTrue(site.flight() == RocketShow.Size.STAGE, "the biggest flight leaves by itself, got " + site.flight());
        helper.assertTrue(site.elevator.pad().aboard().equals(List.of("arffornia:seed_core")), "with the module, got " + site.elevator.pad().aboard());
        helper.assertTrue(site.elevator.countItems(Items.IRON_INGOT) == 1, "the goal waits on the quay for its own flight");
        site.done();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theGoalFlightThatOpensAStageBecomesTheBigOne(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.launch(site.builder);
        long lever = site.elevator.pad().show().leverTick();

        site.open(2);

        helper.assertTrue(site.flight() == RocketShow.Size.STAGE && site.elevator.pad().show().leverTick() == lever, "one flight for both, got " + site.elevator.pad().show());
        site.done();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aStageOpenedDuringAFlightIsFlownWhenTheRocketIsBack(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.launch(site.builder);
        site.jump(30);

        site.open(2);
        RocketShow.Size during = site.flight();
        site.jump(site.elevator.pad().show().timing().end - 0.5);

        helper.runAfterDelay(15, () -> {
            helper.assertTrue(during == RocketShow.Size.ORDINARY, "the flight under way goes on, got " + during);
            helper.assertTrue(site.flight() == RocketShow.Size.STAGE && site.elevator.pad().isBusy(site.now()), "then the big one leaves by itself, got " + site.elevator.pad().show());
            site.done();
        });
    }

    @GameTest(template = "platform_elevator_grown", batch = BATCH, timeoutTicks = 200)
    public static void theSiteGrowsOnceTheBigFlightIsOverAndNotBefore(GameTestHelper helper) {
        int team = GameTestIds.next();
        FakePlayer builder = SpaceElevatorBuildGameTests.builder(helper, team);
        Site site = new Site(helper, team, builder, RocketElevatorGameTests.grownSite(helper, builder, team, 1));
        List<Integer> before = new ArrayList<>();
        site.open(2);
        RocketMotion.Timing flight = site.elevator.pad().show().timing();

        helper.runAfterDelay(5, () -> {
            before.add(site.elevator.level());
            site.jump(flight.liftoff);
        });
        helper.runAfterDelay(10, () -> {
            before.add(site.elevator.level());
            site.jump(flight.seated());
        });
        helper.runAfterDelay(15, () -> {
            before.add(site.elevator.level());
            helper.assertTrue(site.flight() == RocketShow.Size.STAGE, "one big flight all along, got " + site.flight());
            site.jump(flight.end - 0.5);
        });
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(before.equals(List.of(0, 0, 0)), "small on the crane, in the air and while it is fuelled, got " + before);
            helper.assertTrue(site.elevator.level() == 1 && !site.elevator.pad().isBusy(site.now()), "then grown, with the rocket at rest, got level " + site.elevator.level());
            site.done();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aFlightStillOwedLeavesAfterTheSiteIsLoadedAgain(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.pad().stageWas(1);
        CompoundTag saved = site.elevator.saveWithoutMetadata(helper.getLevel().registryAccess());
        site.open(2);
        site.elevator.loadWithComponents(saved, helper.getLevel().registryAccess());
        RocketShow.Size loaded = site.flight();

        site.elevator.tick();

        helper.assertTrue(loaded == null && site.flight() == RocketShow.Size.STAGE, "the server stopped before the flight, which leaves now, got " + loaded + " then " + site.flight());
        site.done();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aSiteFinishedAfterItsStageOpenedDoesNotFlyForIt(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.assumeBuilt(ElevatorPhases.FOUNDATION);
        site.open(2);
        RocketShow.Size unfinished = site.flight();

        site.elevator.assumeBuilt(ElevatorPhases.LAST);
        site.elevator.tick();

        helper.assertTrue(unfinished == null && site.flight() == null, "nothing old is celebrated, got " + unfinished + " then " + site.flight());
        site.done();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void theTeamReadsTheTitleOnceAtLiftoff(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        ServerPlayer mate = site.mate();
        site.open(2);

        helper.runAfterDelay(5, () -> {
            helper.assertTrue(news(mate).isEmpty(), "nothing during the countdown, got " + news(mate));
            site.jump(site.elevator.pad().show().timing().liftoff);
        });
        helper.runAfterDelay(20, () -> {
            List<ClientboundStageOpenedPacket> news = news(mate);
            helper.assertTrue(news.size() == 1 && news.getFirst().stage() == 2 && news.getFirst().isLiftingOff(), "once, at lift-off, got " + news);
            site.done(mate);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void afterARestartThePlayerAtTheSiteStillReadsTheTitleAtLiftoff(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.pad().stageWas(1);
        CompoundTag saved = site.elevator.saveWithFullMetadata(helper.getLevel().registryAccess());
        BlockPos post = site.elevator.getBlockPos();
        ServerPlayer mate = site.mate();
        site.open(2);
        helper.getLevel().removeBlockEntity(post);
        helper.getLevel().setBlockEntity(BlockEntity.loadStatic(post, helper.getLevel().getBlockState(post), saved, helper.getLevel().registryAccess()));
        Site loaded = new Site(helper, site.team, site.builder, (SpaceElevatorBlockEntity) helper.getLevel().getBlockEntity(post));

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(loaded.flight() == RocketShow.Size.STAGE && news(mate).isEmpty(), "the flight gets ready and the title waits for it, got " + loaded.flight() + " and " + news(mate));
            loaded.jump(loaded.elevator.pad().show().timing().liftoff);
        });
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(news(mate).size() == 1 && news(mate).getFirst().isLiftingOff(), "once, at lift-off, got " + news(mate));
            loaded.done(mate);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void aMemberInATutorialReadsTheTitleOnceOutOfIt(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.assumeBuilt(ElevatorPhases.FOUNDATION);
        ServerPlayer mate = site.mate();
        mate.setData(ModAttachments.TUTORIALS, mate.getData(ModAttachments.TUTORIALS).withSaved(Optional.of(SavedInventory.capture(mate))));
        site.open(2);

        StageNews.tell(mate);
        int during = news(mate).size();
        mate.setData(ModAttachments.TUTORIALS, mate.getData(ModAttachments.TUTORIALS).withSaved(Optional.empty()));
        StageNews.tell(mate);
        StageNews.tell(mate);

        helper.assertTrue(during == 0 && news(mate).size() == 1, "none in the plot, one after it, got " + during + " and " + news(mate));
        helper.assertFalse(news(mate).getFirst().isLiftingOff(), "and no lift-off is claimed");
        site.done(mate);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theTitleCountsTheGoalsThisTeamCanPickNotAllThoseOfTheStage(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.assumeBuilt(ElevatorPhases.FOUNDATION);
        ServerPlayer mate = site.mate();
        MinecraftServer server = helper.getLevel().getServer();
        ProgressionModel before = ProgressionModels.current(server);
        String open = "gametest/open_" + site.team, waiting = "gametest/waiting_" + site.team;
        ProgressionModels.apply(server, new ProgressionModel(before.version(), before.etag(), Map.of(open, rule(), waiting, rule(open))));

        site.open(2);
        StageNews.tell(mate);

        ProgressionModels.apply(server, before);
        helper.assertTrue(news(mate).size() == 1 && news(mate).getFirst().goals() == 1, "one of the two goals waits for the other, got " + news(mate));
        site.done(mate);
    }

    private static ProgressionModel.Rule rule(String... requires) {
        return new ProgressionModel.Rule(2, List.of(requires), Map.of(), "", Map.of(), List.of());
    }

    /** What a member was told is saved with them, so the same comparison serves somebody who was offline. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aMemberWhoWasOfflineReadsTheTitleWhenBackAndNobodyReadsAnOldOne(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.assumeBuilt(ElevatorPhases.FOUNDATION);
        ServerPlayer away = site.mate();
        CompoundTag saved = away.saveWithoutId(new CompoundTag());
        away.server.getPlayerList().remove(away);
        site.open(2);

        ServerPlayer back = TeamGoalGameTests.join(helper, site.team);
        back.load(saved);
        StageNews.tell(back);
        ServerPlayer newcomer = site.mate();

        helper.assertTrue(news(back).size() == 1, "the one who was away reads it once, got " + news(back));
        helper.assertTrue(news(newcomer).isEmpty(), "who joins a team at stage 2 is told nothing, got " + news(newcomer));
        site.done(back, newcomer);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aGoalFromASiteWithoutARocketShootsItsPalletsUp(GameTestHelper helper) {
        Site site = Site.atStageOne(helper);
        site.elevator.assumeBuilt(ElevatorPhases.FOUNDATION);
        ServerPlayer mate = site.mate();
        BlockPos post = site.elevator.getBlockPos();
        mate.teleportTo(helper.getLevel(), post.getX() + 0.5, post.getY() + 3, post.getZ() + 0.5, 0, 0);

        site.elevator.launch(site.builder);

        List<ClientboundCargoShotPacket> shots = ClientPackets.sentTo(mate, ClientboundCargoShotPacket.class).filter(shot -> shot.post().equals(post)).toList();
        helper.assertTrue(shots.size() == 1 && shots.getFirst().goods().getFirst().is(Items.IRON_INGOT), "one shot with the goal's iron, got " + shots);
        helper.assertTrue(site.flight() == null, "and no rocket");
        site.done(mate);
    }
}
