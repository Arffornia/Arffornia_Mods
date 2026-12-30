package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.TutorialConfig;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.PendingReward;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.shop.RewardDelivery;
import fr.thegostsniperfr.arffornia.tutorial.PlotAllocator;
import fr.thegostsniperfr.arffornia.tutorial.RocketIsland;
import fr.thegostsniperfr.arffornia.tutorial.RocketIsland.Visit;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/** {@code /rocket}: a walk on the rocket's island that costs nothing and brings nothing back, whatever way it ends. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RocketIslandGameTests {
    private static final String OPEN = "rocket_island_open", CLOSED = "rocket_island_closed";

    private RocketIslandGameTests() {
    }

    @BeforeBatch(batch = OPEN)
    public static void open(ServerLevel level) {
        TutorialConfig.ROCKET_ISLAND.set(true);
    }

    @AfterBatch(batch = OPEN)
    public static void closeAgain(ServerLevel level) {
        TutorialConfig.ROCKET_ISLAND.set(false);
    }

    @AfterBatch(batch = CLOSED)
    public static void closeAfterTheSwitch(ServerLevel level) {
        TutorialConfig.ROCKET_ISLAND.set(false);
    }

    /** Where a player was and what they had, to compare with once they are back. */
    private record Before(List<ItemStack> items, Vec3 at, float yaw, float pitch) {
        static Before of(ServerPlayer player) {
            return new Before(TutorialPlotGameTests.snapshot(player), player.position(), player.getYRot(), player.getXRot());
        }

        void assertBack(GameTestHelper helper, ServerPlayer player) {
            helper.assertTrue(player.level() == helper.getLevel(), "back in the world they left, in " + player.level().dimension().location());
            helper.assertTrue(player.position().distanceTo(at) < 0.01, "back at " + at + ", got " + player.position());
            helper.assertTrue(player.getYRot() == yaw && player.getXRot() == pitch, "looking the same way");
            TutorialPlotGameTests.assertSameInventory(helper, items, player);
            helper.assertTrue(player.getData(ModAttachments.TUTORIALS).savedInventory().isEmpty(), "nothing left saved");
        }
    }

    private static ServerPlayer standing(GameTestHelper helper) {
        ServerPlayer player = TutorialPlotGameTests.equipped(helper);
        player.moveTo(player.getX() + 0.2, player.getY(), player.getZ() - 0.1, 37, 12);
        player.setOnGround(true);
        return player;
    }

    private static void go(GameTestHelper helper, ServerPlayer player) {
        Visit visit = RocketIsland.visit(player);
        helper.assertTrue(visit == Visit.ARRIVED && RocketIsland.isOn(player), "on the island, got " + visit);
        // A client says it arrived; until then nothing can hurt the player, /kill included.
        player.hasChangedDimension();
    }

    private static boolean stands(ServerPlayer player) {
        return player.serverLevel().getBlockState(player.blockPosition().below()).isSolid()
                && player.serverLevel().getBlockState(player.blockPosition()).isAir();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 400)
    public static void aVisitorComesBackWhereTheyWereWithWhatTheyHadAndNothingMore(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        Before before = Before.of(player);

        go(helper, player);
        helper.assertTrue(player.getInventory().isEmpty() && player.experienceLevel == 0, "their items stay home");
        helper.assertTrue(stands(player), "standing on the island at " + player.position());
        player.getInventory().add(new ItemStack(Items.NETHERITE_INGOT, 5));
        RocketIsland.leave(player);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(player), "still on the island"))
                .thenExecute(() -> {
                    before.assertBack(helper, player);
                    helper.assertTrue(player.getInventory().countItem(Items.NETHERITE_INGOT) == 0, "nothing comes out of the island");
                    GameTestPlayers.leave(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 400)
    public static void aFallFromTheIslandPutsTheVisitorBackOnItUnhurt(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        Before before = Before.of(player);
        go(helper, player);
        float health = player.getHealth();

        player.moveTo(player.getX() + 60, 20, player.getZ());

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(RocketIsland.isOn(player) && player.getY() == RocketIsland.CONTROLLER.getY() && stands(player),
                        "back on the island, at " + player.position()))
                .thenExecute(() -> {
                    helper.assertTrue(player.isAlive() && player.getHealth() == health && player.fallDistance == 0, "unhurt");
                    RocketIsland.leave(player);
                })
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(player), "still on the island"))
                .thenExecute(() -> {
                    before.assertBack(helper, player);
                    GameTestPlayers.leave(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 400)
    public static void aVisitorWhoGoesHomeWhileFallingLandsUnhurt(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        go(helper, player);

        player.fallDistance = 12;
        RocketIsland.leave(player);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(player), "still on the island"))
                .thenExecute(() -> {
                    float carried = player.fallDistance;
                    GameTestPlayers.leave(player);
                    helper.assertTrue(carried == 0, "the fall stays there, got " + carried);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aLessonFollowedAtHomeWaitsDuringTheWalkAndSurvivesADeath(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        TutorialDef lesson = TutorialEngineGameTests.register("arffornia_test:island_lesson", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Lesson"}, "minutes": 1,
                 "space": {"type": "world"}, "rewards": [], "steps": STEPS}
                """.replace("STEPS", TutorialPlotGameTests.WAIT_FOREVER));
        Tutorials.begin(player, lesson.id(), "command");
        go(helper, player);

        boolean isTargeted = TutorialSandbox.target(player, "tutorial/first_power");
        boolean isDelivered = TutorialSandbox.deliver(player, "tutorial/first_power") == MilestoneResult.COMPLETED;
        player.kill();
        ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);

        boolean isStillFollowed = Tutorials.sessionOf(player.getUUID()).filter(session -> session.def().id().equals(lesson.id())).isPresent();
        GameTestPlayers.leave(respawned);
        helper.assertTrue(!isTargeted && !isDelivered, "no goal of the real world moves from the island");
        helper.assertTrue(isStillFollowed, "the lesson goes on at home");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aPlayerWithAParrotOnTheShoulderIsAskedToLetItDown(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        CompoundTag parrot = new CompoundTag();
        parrot.putString("id", "minecraft:parrot");
        helper.assertTrue(player.setEntityOnShoulder(parrot), "a parrot on the shoulder");

        Visit visit = RocketIsland.visit(player);

        boolean isKept = !player.getShoulderEntityLeft().isEmpty();
        GameTestPlayers.leave(player);
        helper.assertTrue(visit == Visit.WITH_A_PARROT && isKept, "refused with the parrot kept, got " + visit);
        helper.succeed();
    }

    /** An operator can leave the dimension with a command of their own; the walk still ends with {@code /rocket}. */
    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aVisitorWhoLeftAnotherWayStillGetsTheirItemsBack(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        Before before = Before.of(player);
        go(helper, player);
        // The test server gives a new operator no level.
        player.server.getPlayerList().getOps().add(new ServerOpListEntry(player.getGameProfile(), 4, false));
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(helper.getLevel(), before.at().x + 3, before.at().y, before.at().z, 0, 0);
        helper.assertTrue(!TutorialDimension.isIn(player), "left with a teleport of their own");

        RocketIsland.toggle(player);

        player.server.getPlayerList().deop(player.getGameProfile());
        before.assertBack(helper, player);
        GameTestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aVisitorWhoDisconnectsIsHomeAtTheNextLogin(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        GameProfile profile = player.getGameProfile();
        Before before = Before.of(player);
        go(helper, player);
        GameTestPlayers.leave(player);

        ServerPlayer again = TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel());

        before.assertBack(helper, again);
        GameTestPlayers.leave(again);
        helper.succeed();
    }

    /** The server died: the last save of the player is from the walk, and no logout ran. */
    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aVisitorIsHomeAfterTheServerCrashed(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        GameProfile profile = player.getGameProfile();
        Before before = Before.of(player);
        go(helper, player);
        var walking = player.saveWithoutId(new CompoundTag());
        GameTestPlayers.leave(player);
        writePlayerFile(helper, player, walking);

        ServerPlayer again = TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel());

        before.assertBack(helper, again);
        GameTestPlayers.leave(again);
        helper.succeed();
    }

    private static void writePlayerFile(GameTestHelper helper, ServerPlayer player, CompoundTag tag) {
        try {
            NbtIo.writeCompressed(tag, helper.getLevel().getServer()
                    .getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aVisitorWhoDiesRespawnsHomeWithTheirItems(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        Before before = Before.of(player);
        go(helper, player);

        player.kill();
        helper.assertTrue(player.isDeadOrDying(), "dead, health " + player.getHealth());
        ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);

        before.assertBack(helper, respawned);
        GameTestPlayers.leave(respawned);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aVisitorWhoDiesAndDisconnectsKeepsTheirItems(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        GameProfile profile = player.getGameProfile();
        Before before = Before.of(player);
        go(helper, player);
        player.kill();
        helper.assertTrue(player.isDeadOrDying(), "dead, health " + player.getHealth());
        GameTestPlayers.leave(player);

        ServerPlayer dead = TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel());
        ServerPlayer respawned = dead.server.getPlayerList().respawn(dead, false, Entity.RemovalReason.KILLED);

        before.assertBack(helper, respawned);
        GameTestPlayers.leave(respawned);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 400)
    public static void twoVisitorsShareTheIslandAndEachGoesHomeAlone(GameTestHelper helper) {
        ServerPlayer first = standing(helper);
        ServerPlayer second = standing(helper);
        second.getInventory().setItem(5, new ItemStack(Items.GOLD_INGOT, 3));
        second.moveTo(second.getX() + 1, second.getY(), second.getZ() + 1, 90, 0);
        Before firstBefore = Before.of(first), secondBefore = Before.of(second);
        go(helper, first);
        go(helper, second);
        helper.assertTrue(first.distanceTo(second) < 5, "on the same island");

        RocketIsland.leave(first);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(first), "the first is still on the island"))
                .thenExecute(() -> {
                    firstBefore.assertBack(helper, first);
                    helper.assertTrue(RocketIsland.isOn(second), "the second stays");
                    RocketIsland.leave(second);
                })
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(second), "the second is still on the island"))
                .thenExecute(() -> {
                    secondBefore.assertBack(helper, second);
                    GameTestPlayers.leave(first);
                    GameTestPlayers.leave(second);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void nothingIsBrokenPlacedOrOpenedOnTheIsland(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        go(helper, player);
        ServerLevel island = player.serverLevel();
        BlockPos floor = player.blockPosition().below();
        BlockSnapshot spot = BlockSnapshot.create(island.dimension(), island, floor.above());

        boolean isBreakRefused = CommonHooks.fireBlockBreak(island, player.gameMode.getGameModeForPlayer(), player, floor, island.getBlockState(floor)).isCanceled();
        boolean isUseRefused = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, RocketIsland.CONTROLLER,
                new BlockHitResult(Vec3.atCenterOf(RocketIsland.CONTROLLER), Direction.SOUTH, RocketIsland.CONTROLLER, false)).isCanceled();
        island.setBlockAndUpdate(floor.above(), Blocks.HOPPER.defaultBlockState());
        boolean isPlaceRefused = EventHooks.onBlockPlace(player, spot, Direction.UP);
        island.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());

        GameTestPlayers.leave(player);
        helper.assertTrue(isBreakRefused, "breaking is refused");
        helper.assertTrue(isUseRefused, "the launch post does not open");
        helper.assertTrue(isPlaceRefused, "placing is refused, even a block the tour allows");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aPlayerInTheAirOrJustHurtCannotEscapeToTheIsland(GameTestHelper helper) {
        ServerPlayer player = standing(helper);

        player.setOnGround(false);
        Visit falling = RocketIsland.visit(player);
        player.setOnGround(true);
        // A player who just joined takes no other damage.
        player.hurt(player.damageSources().genericKill(), 1);
        Visit hurt = RocketIsland.visit(player);

        boolean isStillThere = player.level() == helper.getLevel();
        GameTestPlayers.leave(player);
        helper.assertTrue(falling == Visit.NOT_STANDING && hurt == Visit.HURT && isStillThere, "refused, got " + falling + " and " + hurt);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 400)
    public static void aVisitorWaitsBeforeTheNextWalkButNeverToComeBack(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        player.setOnGround(false);
        RocketIsland.visit(player);
        player.setOnGround(true);
        go(helper, player);

        RocketIsland.toggle(player);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(player), "still on the island"))
                .thenExecute(() -> {
                    player.setOnGround(true);
                    Visit again = RocketIsland.visit(player);
                    boolean isHome = player.level() == helper.getLevel();
                    GameTestPlayers.leave(player);
                    helper.assertTrue(again == Visit.TOO_SOON && isHome, "too soon for another walk, got " + again);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 400)
    public static void aRewardGivenDuringTheWalkIsWaitingAtHome(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        go(helper, player);

        new RewardDelivery(player.server).deliver(player, new PendingReward(0, "island", List.of(new RewardEntry.Item("minecraft:diamond", 5))));

        int there = player.getInventory().countItem(Items.DIAMOND);
        RocketIsland.leave(player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(player), "still on the island"))
                .thenExecute(() -> {
                    int home = player.getInventory().countItem(Items.DIAMOND);
                    boolean isStashEmpty = LootStash.waiting(player).isEmpty();
                    GameTestPlayers.leave(player);
                    helper.assertTrue(there == 0 && home == 5 && isStashEmpty, "5 diamonds at home, got " + there + " there and " + home + " at home");
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OPEN, timeoutTicks = 100)
    public static void aPlayerWaitingForATutorialRoomKeepsTheirPlace(GameTestHelper helper) {
        PlotAllocator plots = PlotAllocator.current().orElseThrow();
        ResourceLocation tutorial = TutorialPlotGameTests.instanced(TutorialPlotGameTests.WAIT_FOREVER, "[]").id();
        List<ServerPlayer> arrivals = new ArrayList<>();
        do {
            arrivals.add(standing(helper));
            Tutorials.begin(arrivals.getLast(), tutorial, "command");
        } while (plots.positionOf(arrivals.getLast().getUUID()) == 0 && arrivals.size() <= TutorialConfig.MAX_PLOTS.get());
        ServerPlayer player = arrivals.getLast();
        int place = plots.positionOf(player.getUUID());

        Visit visit = RocketIsland.visit(player);

        int placeAfter = plots.positionOf(player.getUUID());
        arrivals.forEach(GameTestPlayers::leave);
        helper.assertTrue(place > 0, "waiting for a room");
        helper.assertTrue(visit == Visit.IN_QUEUE && placeAfter == place, "refused with the place kept, got " + visit + ", place " + place + " then " + placeAfter);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = CLOSED, timeoutTicks = 400)
    public static void theIslandIsClosedByDefaultAndClosingItSendsVisitorsHome(GameTestHelper helper) {
        ServerPlayer player = standing(helper);
        Before before = Before.of(player);
        helper.assertTrue(!TutorialConfig.ROCKET_ISLAND.getDefault(), "off by default");
        Visit refused = RocketIsland.visit(player);
        helper.assertTrue(refused == Visit.OFF && !TutorialDimension.isIn(player), "nobody goes while it is off, got " + refused);
        before.assertBack(helper, player);

        TutorialConfig.ROCKET_ISLAND.set(true);
        go(helper, player);
        TutorialConfig.ROCKET_ISLAND.set(false);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!RocketIsland.isOn(player), "still on the island"))
                .thenExecute(() -> {
                    before.assertBack(helper, player);
                    GameTestPlayers.leave(player);
                })
                .thenSucceed();
    }
}
