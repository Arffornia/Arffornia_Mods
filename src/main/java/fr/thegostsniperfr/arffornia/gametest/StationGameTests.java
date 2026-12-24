package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.item.StationCompassItem;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.station.StationEvents;
import fr.thegostsniperfr.arffornia.station.StationTeleport;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The station hub on a real server with real players: a recorded zone is safe (no hostile spawn, no damage, no
 * building for non-ops), {@code /station} waits standing still then lands on the spawn point with a cooldown, the
 * first-join kit is given once, the Station Compass points to the recorded station.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class StationGameTests {
    private static final BlockPos SPAWN = new BlockPos(2, 1, 2);
    private static final float YAW = 135f;

    private StationGameTests() {
    }

    // ------------------------------------------------------------------ helpers

    /** Records the test structure as a placed zone with its own id, so parallel tests never share one. */
    private static PlacedZones.Placed station(GameTestHelper helper, ResourceLocation zone) {
        AABB bounds = helper.getBounds();
        BoundingBox box = new BoundingBox((int) bounds.minX, (int) bounds.minY, (int) bounds.minZ,
                (int) bounds.maxX - 1, (int) bounds.maxY - 1, (int) bounds.maxZ - 1);
        PlacedZones.Placed placed = new PlacedZones.Placed(zone, helper.getLevel().dimension(), helper.absolutePos(SPAWN),
                helper.absolutePos(SPAWN), YAW, box);
        PlacedZones.get(helper.getLevel().getServer()).put(placed);
        return placed;
    }

    private static ResourceLocation testZone() {
        return ResourceLocation.fromNamespaceAndPath("arffornia_test", "station_" + GameTestIds.next());
    }

    private static void forget(GameTestHelper helper, ResourceLocation zone) {
        PlacedZones.get(helper.getLevel().getServer()).forget(zone);
    }

    private static ServerPlayer survivor(GameTestHelper helper, BlockPos absolute) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "station" + GameTestIds.next());
        ServerPlayer player = TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel());
        player.setGameMode(GameType.SURVIVAL);
        player.teleportTo(helper.getLevel(), absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5, 0, 0);
        return player;
    }

    /** The GameTest server gives ops level 0, so the entry carries its own level. */
    private static void op(ServerPlayer player) {
        player.server.getPlayerList().getOps().add(new ServerOpListEntry(player.getGameProfile(), 4, false));
    }

    /** A joined player is invulnerable for 60 ticks; a mock connection never ticks them, so run those ticks here. */
    private static void outlastSpawnProtection(ServerPlayer player) {
        for (int i = 0; i < 61; i++) {
            player.tick();
        }
    }

    /** High above the structures, so inside no test's recorded zone. */
    private static BlockPos outside(GameTestHelper helper) {
        return helper.absolutePos(new BlockPos(1, 100, 1));
    }

    // ------------------------------------------------------------------ protection

    @GameTest(template = "platform")
    public static void hostileMobsCannotSpawnInsideTheStationButCanOutside(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        station(helper, zone);
        ServerLevel level = helper.getLevel();
        BlockPos inside = helper.absolutePos(new BlockPos(1, 1, 1));

        boolean zombieInside = EventHooks.checkSpawnPlacements(EntityType.ZOMBIE, level, MobSpawnType.NATURAL, inside, level.getRandom(), true);
        boolean creeperFromSpawner = EventHooks.checkSpawnPlacements(EntityType.CREEPER, level, MobSpawnType.SPAWNER, inside, level.getRandom(), true);
        boolean cowInside = EventHooks.checkSpawnPlacements(EntityType.COW, level, MobSpawnType.NATURAL, inside, level.getRandom(), true);
        boolean zombieOutside = EventHooks.checkSpawnPlacements(EntityType.ZOMBIE, level, MobSpawnType.NATURAL, outside(helper), level.getRandom(), true);
        boolean zombieFromEgg = EventHooks.checkSpawnPlacements(EntityType.ZOMBIE, level, MobSpawnType.SPAWN_EGG, inside, level.getRandom(), true);
        forget(helper, zone);

        helper.assertFalse(zombieInside, "a natural zombie spawn inside the station is refused");
        helper.assertFalse(creeperFromSpawner, "a spawner creeper inside the station is refused");
        helper.assertTrue(cowInside, "passive mobs still spawn");
        helper.assertTrue(zombieOutside, "outside the station nothing changes");
        helper.assertTrue(zombieFromEgg, "an operator's spawn egg still works");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aNonOpCannotBreakOrPlaceInsideTheStationAndIsToldOnce(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        station(helper, zone);
        BlockPos target = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.getLevel().setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        ServerPlayer player = survivor(helper, helper.absolutePos(SPAWN));

        boolean broken = player.gameMode.destroyBlock(target);
        boolean told = player.getData(ModAttachments.STATION).protectionTold();
        boolean brokenAgain = player.gameMode.destroyBlock(target);

        helper.assertFalse(broken || brokenAgain, "the break is refused");
        helper.assertTrue(helper.getLevel().getBlockState(target).is(Blocks.STONE), "the block is still there");
        helper.assertTrue(told, "the player is told the first time");
        forget(helper, zone);
        TutorialPlotGameTests.leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void anOpBreaksInsideTheStation(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        station(helper, zone);
        BlockPos target = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.getLevel().setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        ServerPlayer player = survivor(helper, helper.absolutePos(SPAWN));
        op(player);

        boolean broken = player.gameMode.destroyBlock(target);

        player.server.getPlayerList().getOps().remove(player.getGameProfile());
        forget(helper, zone);
        TutorialPlotGameTests.leaveServer(player);
        helper.assertTrue(broken, "an operator bypasses the protection");
        helper.assertTrue(helper.getLevel().getBlockState(target).isAir(), "the block is gone");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void explosionsLeaveTheStationIntact(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        station(helper, zone);
        BlockPos target = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.getLevel().setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());

        helper.getLevel().explode(null, target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5, 3f, Level.ExplosionInteraction.TNT);

        forget(helper, zone);
        helper.assertTrue(helper.getLevel().getBlockState(target).is(Blocks.STONE), "the explosion broke nothing in the station");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void playersTakeNoFallFireOrMobDamageInsideTheStation(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        station(helper, zone);
        ServerPlayer inside = survivor(helper, helper.absolutePos(SPAWN));
        ServerPlayer outside = survivor(helper, outside(helper));
        outlastSpawnProtection(inside);
        outlastSpawnProtection(outside);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));

        inside.hurt(inside.damageSources().fall(), 4);
        inside.hurt(inside.damageSources().inFire(), 4);
        inside.hurt(inside.damageSources().mobAttack(zombie), 4);
        outside.hurt(outside.damageSources().fall(), 4);

        float insideHealth = inside.getHealth();
        float outsideHealth = outside.getHealth();
        zombie.discard();
        forget(helper, zone);
        TutorialPlotGameTests.leaveServer(inside);
        TutorialPlotGameTests.leaveServer(outside);
        helper.assertTrue(insideHealth == inside.getMaxHealth(), "no damage inside the station, health " + insideHealth);
        helper.assertTrue(outsideHealth < outside.getMaxHealth(), "outside, the fall hurts, health " + outsideHealth);
        helper.succeed();
    }

    // ------------------------------------------------------------------ /station

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void stationWaitsStandingStillThenLandsOnTheSpawnFacingItsYaw(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        PlacedZones.Placed placed = station(helper, zone);
        ServerPlayer player = survivor(helper, outside(helper));

        StationTeleport.Start start = StationTeleport.start(player, zone);

        helper.assertTrue(start == StationTeleport.Start.STARTED, "started, got " + start);
        helper.runAfterDelay(StationConfig.WARMUP_SECONDS.get() * 20L - 10, () ->
                helper.assertTrue(StationTeleport.isWaiting(player) && player.blockPosition().getY() > placed.spawn().getY() + 50,
                        "still waiting before the warm-up ends"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(player.blockPosition().equals(placed.spawn()), "at the spawn, got " + player.blockPosition()))
                .thenExecute(() -> {
                    helper.assertTrue(Math.abs(player.getYRot() - YAW) < 0.01, "facing the manifest yaw, got " + player.getYRot());
                    forget(helper, zone);
                    TutorialPlotGameTests.leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void stationIsRefusedDuringTheCooldown(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        PlacedZones.Placed placed = station(helper, zone);
        ServerPlayer player = survivor(helper, outside(helper));
        AtomicReference<StationTeleport.Start> again = new AtomicReference<>();

        StationTeleport.start(player, zone);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(player.blockPosition().equals(placed.spawn()), "arrived"))
                .thenExecute(() -> {
                    player.teleportTo(helper.getLevel(), player.getX() + 3, player.getY(), player.getZ(), 0, 0);
                    again.set(StationTeleport.start(player, zone));
                    forget(helper, zone);
                    TutorialPlotGameTests.leaveServer(player);
                    helper.assertTrue(again.get() == StationTeleport.Start.COOLDOWN, "a second /station right away waits, got " + again.get());
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void movingDuringTheWarmupCancelsIt(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        PlacedZones.Placed placed = station(helper, zone);
        ServerPlayer player = survivor(helper, outside(helper));

        StationTeleport.start(player, zone);
        player.teleportTo(helper.getLevel(), player.getX() + 2, player.getY(), player.getZ(), 0, 0);

        helper.runAfterDelay(StationConfig.WARMUP_SECONDS.get() * 20L + 20, () -> {
            boolean waiting = StationTeleport.isWaiting(player);
            boolean arrived = player.blockPosition().equals(placed.spawn());
            forget(helper, zone);
            TutorialPlotGameTests.leaveServer(player);
            helper.assertFalse(waiting || arrived, "moving cancels the teleport");
            helper.succeed();
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void takingDamageDuringTheWarmupCancelsIt(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        PlacedZones.Placed placed = station(helper, zone);
        ServerPlayer player = survivor(helper, outside(helper));
        outlastSpawnProtection(player);

        StationTeleport.start(player, zone);
        player.hurt(player.damageSources().generic(), 1);
        boolean waitingAfterHit = StationTeleport.isWaiting(player);

        helper.runAfterDelay(StationConfig.WARMUP_SECONDS.get() * 20L + 20, () -> {
            boolean arrived = player.blockPosition().equals(placed.spawn());
            forget(helper, zone);
            TutorialPlotGameTests.leaveServer(player);
            helper.assertFalse(waitingAfterHit, "the hit cancels the warm-up at once");
            helper.assertFalse(arrived, "no teleport after a hit");
            helper.succeed();
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void stationIsRefusedInsideTheTutorialDimension(GameTestHelper helper) {
        ResourceLocation zone = testZone();
        station(helper, zone);
        ServerPlayer player = survivor(helper, outside(helper));
        ServerLevel tutorial = helper.getLevel().getServer().getLevel(TutorialDimension.LEVEL);
        op(player);
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(tutorial, 0.5, 100, 0.5, 0, 0);
        player.server.getPlayerList().getOps().remove(player.getGameProfile());

        boolean inTutorial = TutorialDimension.isIn(player);
        StationTeleport.Start start = StationTeleport.start(player, zone);

        forget(helper, zone);
        TutorialPlotGameTests.leaveServer(player);
        helper.assertTrue(inTutorial, "the player reached the tutorial dimension");
        helper.assertTrue(start == StationTeleport.Start.IN_TUTORIAL, "refused in a tutorial, got " + start);
        helper.succeed();
    }

    // ------------------------------------------------------------------ kit and compass

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theStarterKitIsGivenOnTheFirstJoinOnly(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "kit" + GameTestIds.next());
        ServerPlayer first = TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel());
        int compasses = first.getInventory().countItem(ModItems.STATION_COMPASS.get());
        int food = first.getInventory().countItem(Items.COOKED_BEEF);
        first.getInventory().clearContent();
        TutorialPlotGameTests.leaveServer(first);
        AtomicReference<ServerPlayer> second = new AtomicReference<>();

        helper.startSequence()
                .thenExecute(() -> second.set(TutorialPlotGameTests.join(helper.getLevel().getServer(), profile, helper.getLevel())))
                .thenExecute(() -> {
                    ServerPlayer again = second.get();
                    boolean emptyAgain = again.getInventory().isEmpty();
                    TutorialPlotGameTests.leaveServer(again);
                    helper.assertTrue(compasses == 1, "one Station Compass on the first join, got " + compasses);
                    helper.assertTrue(food == 16, "the starter food on the first join, got " + food);
                    helper.assertTrue(emptyAgain, "nothing given on the second join");
                })
                .thenSucceed();
    }

    /** Uses the configured station zone, so it runs alone in its batch. */
    @GameTest(template = "platform", timeoutTicks = 400, batch = "station_compass")
    public static void theCompassPointsToTheRecordedStationOrElseTheWorldSpawn(GameTestHelper helper) {
        ResourceLocation zone = StationConfig.zone();
        PlacedZones zones = PlacedZones.get(helper.getLevel().getServer());
        PlacedZones.Placed before = zones.find(zone).orElse(null);
        zones.forget(zone);
        ServerPlayer player = survivor(helper, outside(helper));
        ItemStack compass = new ItemStack(ModItems.STATION_COMPASS.get());
        ServerLevel overworld = helper.getLevel().getServer().overworld();

        compass.inventoryTick(player.level(), player, 0, true);
        GlobalPos withoutStation = StationCompassItem.target(compass).orElse(null);
        PlacedZones.Placed placed = station(helper, zone);
        player.tickCount = 40;
        compass.inventoryTick(player.level(), player, 0, true);
        GlobalPos withStation = StationCompassItem.target(compass).orElse(null);

        zones.forget(zone);
        if (before != null) {
            zones.put(before);
        }
        TutorialPlotGameTests.leaveServer(player);
        helper.assertTrue(GlobalPos.of(overworld.dimension(), overworld.getSharedSpawnPos()).equals(withoutStation),
                "no station: the world spawn, got " + withoutStation);
        helper.assertTrue(GlobalPos.of(placed.dimension(), placed.spawn()).equals(withStation), "the station's spawn, got " + withStation);
        helper.succeed();
    }

    /** Uses the configured station zone, so it runs alone in its batch. */
    @GameTest(template = "platform", batch = "station_first_look")
    public static void aNewPlayerLooksAtTheStationButOneElsewhereIsLeftAlone(GameTestHelper helper) {
        ResourceLocation zone = StationConfig.zone();
        PlacedZones zones = PlacedZones.get(helper.getLevel().getServer());
        PlacedZones.Placed before = zones.find(zone).orElse(null);
        station(helper, zone);
        ServerPlayer arriving = survivor(helper, helper.absolutePos(SPAWN));
        ServerPlayer elsewhere = survivor(helper, outside(helper));

        StationEvents.faceStation(arriving);
        StationEvents.faceStation(elsewhere);
        float arrivingYaw = arriving.getYRot();
        float elsewhereYaw = elsewhere.getYRot();

        zones.forget(zone);
        if (before != null) {
            zones.put(before);
        }
        TutorialPlotGameTests.leaveServer(arriving);
        TutorialPlotGameTests.leaveServer(elsewhere);
        helper.assertTrue(arrivingYaw == YAW, "the new player faces the station's yaw, got " + arrivingYaw);
        helper.assertTrue(elsewhereYaw == 0, "a player away from the spawn keeps their view, got " + elsewhereYaw);
        helper.succeed();
    }

    /** HUB-08: walking out of the station the first time shows the way back once. */
    @GameTest(template = "platform", timeoutTicks = 400, batch = "station_compass")
    public static void leavingTheStationShowsTheWayBackOnce(GameTestHelper helper) {
        ResourceLocation zone = StationConfig.zone();
        PlacedZones zones = PlacedZones.get(helper.getLevel().getServer());
        PlacedZones.Placed before = zones.find(zone).orElse(null);
        station(helper, zone);
        ServerPlayer player = survivor(helper, helper.absolutePos(SPAWN));
        String tip = "arffornia:field_guide/station_left";

        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> player.teleportTo(helper.getLevel(), player.getX(), player.getY() + 100, player.getZ(), 0, 0))
                .thenWaitUntil(() -> helper.assertTrue(player.getData(ModAttachments.STATION).leftOnce(), "left once"))
                .thenExecute(() -> {
                    boolean seen = player.getData(ModAttachments.TUTORIALS).tipSeen(tip);
                    zones.forget(zone);
                    if (before != null) {
                        zones.put(before);
                    }
                    TutorialPlotGameTests.leaveServer(player);
                    helper.assertTrue(seen, "the compass tip was shown");
                })
                .thenSucceed();
    }
}
