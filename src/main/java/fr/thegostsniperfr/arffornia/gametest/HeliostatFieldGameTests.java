package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.heliostat.HeliostatMath;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorCheck;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity.LinkResult;
import fr.thegostsniperfr.arffornia.machine.heliostat.SkyConditions;
import fr.thegostsniperfr.arffornia.machine.heliostat.SteamTurbineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStat;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The Heliostat Field (spec 022): a receiver in the middle of a 35x10x35 platform, mirrors placed around it on the
 * floor. Tests that read heat set noon and clear weather themselves and run in their own batches, because the time
 * and the weather belong to the whole level.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class HeliostatFieldGameTests {
    private static final String FIELD = "platform_field";
    private static final String SUN_BATCH = "heliostat_sun";
    private static final String WEATHER_BATCH = "heliostat_weather";
    private static final BlockPos RECEIVER = new BlockPos(17, 5, 17);
    private static final double EPSILON = 0.02;

    private HeliostatFieldGameTests() {
    }

    private static ReceiverBlockEntity receiver(GameTestHelper helper) {
        helper.setBlock(RECEIVER, ModBlocks.HELIOSTAT_RECEIVER.get());
        return (ReceiverBlockEntity) helper.getBlockEntity(RECEIVER);
    }

    /** Places a mirror on the floor at ({@code x}, 1, {@code z}) and links it straight through the receiver. */
    private static ReceiverBlockEntity.Link mirror(GameTestHelper helper, ReceiverBlockEntity receiver, int x, int z) {
        BlockPos pos = new BlockPos(x, 1, z);
        helper.setBlock(pos, ModBlocks.HELIOSTAT_MIRROR.get());
        return receiver.link(helper.getLevel(), helper.absolutePos(pos));
    }

    /** The first {@code count} floor cells around the receiver's column, nearest rings first. */
    private static List<BlockPos> floorCells(int count) {
        List<BlockPos> cells = new ArrayList<>();
        for (int ring = 2; cells.size() < count; ring++) {
            for (int x = RECEIVER.getX() - ring; x <= RECEIVER.getX() + ring && cells.size() < count; x++) {
                for (int z = RECEIVER.getZ() - ring; z <= RECEIVER.getZ() + ring && cells.size() < count; z++) {
                    if (Math.max(Math.abs(x - RECEIVER.getX()), Math.abs(z - RECEIVER.getZ())) == ring && (x + z) % 2 == 0) {
                        cells.add(new BlockPos(x, 1, z));
                    }
                }
            }
        }
        return cells;
    }

    private static void linkField(GameTestHelper helper, ReceiverBlockEntity receiver, int count) {
        for (BlockPos cell : floorCells(count)) {
            ReceiverBlockEntity.Link link = mirror(helper, receiver, cell.getX(), cell.getZ());
            helper.assertTrue(link.result() == LinkResult.LINKED, "Mirror " + cell + " should link, got " + link);
        }
    }

    private static void noonClearSky(ServerLevel level) {
        level.setDayTime(6000);
        level.setWeatherParameters(1_000_000, 0, false, false);
        level.setRainLevel(0);
        level.setThunderLevel(0);
    }

    private static MachineStats receiverStats() {
        return MachineStats.of(ModBlocks.HELIOSTAT_RECEIVER.get());
    }

    private static double expectedHeat(int mirrors, double sun, double weather) {
        MachineStats stats = receiverStats();
        return HeliostatMath.cappedHeat(mirrors * stats.get(MachineStat.MIRROR_HEAT) * sun * weather, stats.get(MachineStat.HEAT_CAP));
    }

    // ---- linking ---------------------------------------------------------------------------------------------------

    @GameTest(template = FIELD)
    public static void wrenchOnAMirrorThenTheReceiverLinksIt(GameTestHelper helper) {
        FakePlayer player = teamPlayer(helper, GameTestIds.next());
        placeAs(helper, player, RECEIVER, ModBlocks.HELIOSTAT_RECEIVER.get());
        ReceiverBlockEntity receiver = (ReceiverBlockEntity) helper.getBlockEntity(RECEIVER);
        BlockPos mirrorPos = new BlockPos(14, 1, 17);
        placeAs(helper, player, mirrorPos, ModBlocks.HELIOSTAT_MIRROR.get());

        useWrench(helper, player, mirrorPos);
        useWrench(helper, player, RECEIVER);

        MirrorBlockEntity mirror = (MirrorBlockEntity) helper.getBlockEntity(mirrorPos);
        helper.assertTrue(receiver.linkedMirrors() == 1, "The receiver should list the mirror, has " + receiver.linkedMirrors());
        helper.assertTrue(mirror.receiver().equals(Optional.of(helper.absolutePos(RECEIVER))), "The mirror should point at its receiver");
        helper.succeed();
    }

    private static void useWrench(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        UseOnContext context = new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, player.getMainHandItem(),
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        player.getMainHandItem().onItemUseFirst(context);
    }

    @GameTest(template = FIELD)
    public static void mirrorServesOnlyTheReceiverItWasLinkedToLast(GameTestHelper helper) {
        ReceiverBlockEntity first = receiver(helper);
        BlockPos secondPos = RECEIVER.east(4);
        helper.setBlock(secondPos, ModBlocks.HELIOSTAT_RECEIVER.get());
        ReceiverBlockEntity second = (ReceiverBlockEntity) helper.getBlockEntity(secondPos);
        mirror(helper, first, 19, 17);

        second.link(helper.getLevel(), helper.absolutePos(new BlockPos(19, 1, 17)));

        helper.assertTrue(first.linkedMirrors() == 0, "The first receiver must lose the mirror");
        helper.assertTrue(second.linkedMirrors() == 1, "The second receiver should have it");
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void mirrorSixteenBlocksAwayLinksAndSeventeenIsRefused(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);

        ReceiverBlockEntity.Link atReach = mirror(helper, receiver, 17, 17 - 15);
        ReceiverBlockEntity.Link pastReach = mirror(helper, receiver, 34, 17);

        helper.assertTrue(helper.absolutePos(RECEIVER).distSqr(helper.absolutePos(new BlockPos(17, 1, 2))) <= 256, "fixture: 16 blocks or less");
        helper.assertTrue(atReach.result() == LinkResult.LINKED, "A mirror within 16 blocks should link, got " + atReach);
        helper.assertTrue(pastReach.result() == LinkResult.TOO_FAR, "A mirror 17 blocks away must be refused, got " + pastReach);
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void receiverTakesFortyEightMirrorsAndRefusesTheNext(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        int cap = (int) receiverStats().get(MachineStat.MAX_MIRRORS);
        List<BlockPos> cells = floorCells(cap + 1);

        for (BlockPos cell : cells.subList(0, cap)) {
            ReceiverBlockEntity.Link link = mirror(helper, receiver, cell.getX(), cell.getZ());
            helper.assertTrue(link.result() == LinkResult.LINKED, "Mirror " + cell + " is within the cap and should link, got " + link);
        }
        BlockPos extra = cells.get(cap);
        ReceiverBlockEntity.Link past = mirror(helper, receiver, extra.getX(), extra.getZ());

        helper.assertTrue(cap == MachineStat.MAX_MIRRORS.max(), "The shipped data should keep the code cap of 48, got " + cap);
        helper.assertTrue(past.result() == LinkResult.FULL, "Mirror " + (cap + 1) + " must be refused, got " + past);
        helper.assertTrue(receiver.linkedMirrors() == cap, "The receiver must stay at " + cap + " mirrors");
        helper.succeed();
    }

    // ---- validity --------------------------------------------------------------------------------------------------

    @GameTest(template = FIELD)
    public static void mirrorUnderARoofDoesNotCount(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        mirror(helper, receiver, 14, 17);
        helper.setBlock(new BlockPos(14, 3, 17), Blocks.STONE);

        helper.succeedWhen(() -> {
            MirrorCheck.Outcome outcome = MirrorCheck.check(helper.getLevel(), helper.getLevel()::isLoaded, helper.absolutePos(RECEIVER),
                    receiver.fieldId(), helper.absolutePos(new BlockPos(14, 1, 17)));
            helper.assertTrue(outcome.result() == MirrorCheck.Result.NO_SKY, "A mirror under a roof should not count, got " + outcome);
            helper.assertTrue(receiver.validMirrors() == 0, "The receiver should stop counting it, counts " + receiver.validMirrors());
        });
    }

    @GameTest(template = FIELD)
    public static void mirrorBehindAWallDoesNotCount(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        for (int y = 1; y <= 6; y++) {
            helper.setBlock(new BlockPos(15, y, 17), Blocks.STONE);
        }

        ReceiverBlockEntity.Link link = mirror(helper, receiver, 13, 17);

        helper.assertTrue(link.check() == MirrorCheck.Result.BLOCKED, "A wall between mirror and receiver should block it, got " + link);
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void mirrorBehindAMachinePortDoesNotCount(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        for (int y = 1; y <= 6; y++) {
            helper.setBlock(new BlockPos(15, y, 17), ModBlocks.ITEM_INPUT_PORT.get());
        }

        ReceiverBlockEntity.Link link = mirror(helper, receiver, 13, 17);

        helper.assertTrue(link.check() == MirrorCheck.Result.BLOCKED, "A solid port should block the beam, got " + link);
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void glassBetweenMirrorAndReceiverLetsTheLightThrough(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        for (int y = 1; y <= 6; y++) {
            helper.setBlock(new BlockPos(15, y, 17), Blocks.GLASS);
        }

        ReceiverBlockEntity.Link link = mirror(helper, receiver, 13, 17);

        helper.assertTrue(link.check() == MirrorCheck.Result.VALID, "Glass should not block the beam, got " + link);
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void brokenMirrorStopsCountingAtOnce(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, 3);
        helper.assertTrue(receiver.validMirrors() == 3, "fixture: three valid mirrors, got " + receiver.validMirrors());

        helper.destroyBlock(floorCells(1).getFirst());

        helper.assertTrue(receiver.linkedMirrors() == 2 && receiver.validMirrors() == 2,
                "A broken mirror must leave the field in the same tick, field has " + receiver.linkedMirrors());
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void mirrorInAnUnloadedChunkIsNeverReadAndDoesNotCount(GameTestHelper helper) {
        BlockPos receiverPos = helper.absolutePos(RECEIVER);
        BlockPos mirrorPos = helper.absolutePos(new BlockPos(14, 1, 17));
        helper.setBlock(new BlockPos(14, 1, 17), ModBlocks.HELIOSTAT_MIRROR.get());

        MirrorCheck.Outcome mirrorUnloaded = MirrorCheck.check(helper.getLevel(), pos -> false, receiverPos, 1, mirrorPos);
        MirrorCheck.Outcome lineUnloaded = MirrorCheck.check(helper.getLevel(), pos -> pos.equals(mirrorPos), receiverPos, 1, mirrorPos);

        helper.assertTrue(mirrorUnloaded.result() == MirrorCheck.Result.UNLOADED && mirrorUnloaded.reads() == 0,
                "An unloaded mirror is not valid and is never read: " + mirrorUnloaded);
        helper.assertTrue(lineUnloaded.result() != MirrorCheck.Result.VALID, "A line through an unloaded chunk is not valid: " + lineUnloaded);
        helper.succeed();
    }

    // ---- revalidation budget ---------------------------------------------------------------------------------------

    @GameTest(template = FIELD, timeoutTicks = 400)
    public static void receiverRechecksOneMirrorPerSecond(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, 6);
        long[] start = new long[1];

        helper.startSequence()
                .thenIdle(25)
                .thenExecute(() -> start[0] = receiver.checks())
                .thenIdle(100)
                .thenExecute(() -> {
                    long checks = receiver.checks() - start[0];
                    helper.assertTrue(checks >= 4 && checks <= 6, "100 ticks should recheck 5 mirrors (one per second), rechecked " + checks);
                    helper.assertTrue(receiver.lastCheckReads() <= MirrorCheck.MAX_READS,
                            "One check reads at most " + MirrorCheck.MAX_READS + " blocks, read " + receiver.lastCheckReads());
                })
                .thenSucceed();
    }

    @GameTest(template = FIELD, timeoutTicks = 400)
    public static void coveredMirrorStopsCountingWithinOneRoundOfChecks(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, 6);
        BlockPos covered = floorCells(6).get(3);

        long[] coveredAt = new long[1];

        helper.startSequence()
                .thenExecute(() -> {
                    helper.setBlock(covered.above(2), Blocks.STONE);
                    coveredAt[0] = helper.getTick();
                })
                .thenWaitUntil(() -> helper.assertTrue(receiver.validMirrors() == 5,
                        "The covered mirror should stop counting once the round-robin reaches it, valid " + receiver.validMirrors()))
                .thenExecute(() -> helper.assertTrue(helper.getTick() - coveredAt[0] <= 7 * 20,
                        "Six mirrors are all rechecked within 6 s, took " + (helper.getTick() - coveredAt[0]) + " ticks"))
                .thenSucceed();
    }

    @GameTest(template = FIELD, timeoutTicks = 200)
    public static void receiverWorkCostStaysWithinTheServerBudget(GameTestHelper helper) {
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, (int) MachineStat.MAX_MIRRORS.max());
        ServerLevel level = helper.getLevel();
        for (int i = 0; i < 2_000; i++) {
            receiver.update(level);
        }

        int runs = 2_000;
        long started = System.nanoTime();
        for (int i = 0; i < runs; i++) {
            receiver.update(level);
        }
        double secondNanos = (System.nanoTime() - started) / (double) runs;

        List<BlockPos> mirrors = floorCells(48).stream().map(helper::absolutePos).toList();
        BlockPos receiverPos = helper.absolutePos(RECEIVER);
        int reads = 0;
        long fullStarted = System.nanoTime();
        for (BlockPos mirror : mirrors) {
            reads += MirrorCheck.check(level, level::isLoaded, receiverPos, receiver.fieldId(), mirror).reads();
        }
        double fullNanos = System.nanoTime() - fullStarted;

        Arffornia.LOGGER.info("Heliostat budget: one receiver second with 48 mirrors {} us ({} us per tick); "
                        + "48 mirror checks ({} block reads) {} us; 20 full fields {} us per tick",
                String.format("%.2f", secondNanos / 1_000), String.format("%.3f", secondNanos / 1_000 / 20),
                reads, String.format("%.1f", fullNanos / 1_000), String.format("%.2f", 20 * secondNanos / 1_000 / 20));
        helper.assertTrue(reads <= 48 * MirrorCheck.MAX_READS, "A full field check reads at most 48 x " + MirrorCheck.MAX_READS + " blocks, read " + reads);
        helper.assertTrue(secondNanos < 100_000, "One receiver second must cost under 0.1 ms, took " + secondNanos / 1_000 + " us");
        helper.assertTrue(fullNanos < 1_000_000, "Checking all 48 mirrors at once must cost under 1 ms, took " + fullNanos / 1_000 + " us");
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void skyIsComputedOncePerSecondForAllReceivers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SkyConditions.of(level);
        long before = SkyConditions.computations();

        for (int i = 0; i < 100; i++) {
            SkyConditions.of(level);
        }

        helper.assertTrue(SkyConditions.computations() == before, "Repeated reads in one second must share one computation");
        helper.succeed();
    }

    // ---- heat, steam and power (need the sun) ----------------------------------------------------------------------

    @GameTest(template = FIELD, batch = SUN_BATCH, timeoutTicks = 200)
    public static void receiverTurnsWaterIntoSteamInSunlight(GameTestHelper helper) {
        noonClearSky(helper.getLevel());
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, 8);
        IFluidHandler ports = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(RECEIVER), Direction.UP);
        helper.assertTrue(ports != null, "The receiver should expose a fluid port");
        int filled = ports.fill(new FluidStack(Fluids.WATER, 4_000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filled == 4_000, "The receiver should take water, took " + filled);

        helper.succeedWhen(() -> {
            helper.assertTrue(receiver.steam().getFluidAmount() > 0, "Steam should build up");
            helper.assertTrue(receiver.water().getFluidAmount() + receiver.steam().getFluidAmount() == 4_000,
                    "Each mB of steam comes from one mB of water");
        });
    }

    @GameTest(template = FIELD, batch = SUN_BATCH, timeoutTicks = 200)
    public static void receiverWithoutWaterMakesNoSteam(GameTestHelper helper) {
        noonClearSky(helper.getLevel());
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, 8);

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(receiver.heat() > 0, "fixture: the field should be hot");
            helper.assertTrue(receiver.steam().isEmpty(), "No water, no steam");
            helper.succeed();
        });
    }

    @GameTest(template = FIELD, batch = SUN_BATCH, timeoutTicks = 300)
    public static void steamFromTheReceiverDrivesATurbineNextToIt(GameTestHelper helper) {
        noonClearSky(helper.getLevel());
        ReceiverBlockEntity receiver = receiver(helper);
        helper.setBlock(RECEIVER.east(), ModBlocks.STEAM_TURBINE.get());
        linkField(helper, receiver, 8);
        receiver.water().fill(new FluidStack(Fluids.WATER, 8_000), IFluidHandler.FluidAction.EXECUTE);
        SteamTurbineBlockEntity turbine = (SteamTurbineBlockEntity) helper.getBlockEntity(RECEIVER.east());

        helper.succeedWhen(() -> helper.assertTrue(turbine.energy().getEnergyStored() > 0, "The turbine should make FE from the receiver's steam"));
    }

    @GameTest(template = FIELD, batch = SUN_BATCH, timeoutTicks = 200)
    public static void fullFieldStaysBelowTheReceiverHeatCap(GameTestHelper helper) {
        noonClearSky(helper.getLevel());
        ReceiverBlockEntity receiver = receiver(helper);
        int cap = (int) MachineStat.MAX_MIRRORS.max();
        linkField(helper, receiver, cap);
        double heatCap = receiverStats().get(MachineStat.HEAT_CAP);

        helper.runAfterDelay(41, () -> {
            double lastMirror = expectedHeat(cap, 1, 1) - expectedHeat(cap - 1, 1, 1);
            double firstMirror = expectedHeat(1, 1, 1);
            helper.assertTrue(receiver.heat() > 0 && receiver.heat() < heatCap, "48 mirrors must stay below the cap " + heatCap + ", heat " + receiver.heat());
            helper.assertTrue(lastMirror < firstMirror / 2, "The 48th mirror must add far less than the first: " + lastMirror + " vs " + firstMirror);
            helper.assertTrue(HeliostatMath.cappedHeat(1e9, heatCap) <= heatCap, "No amount of mirror heat passes the cap");
            helper.succeed();
        });
    }

    @GameTest(template = FIELD, batch = WEATHER_BATCH, timeoutTicks = 600)
    public static void heatFollowsTheSunRainAndThunder(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        noonClearSky(level);
        ReceiverBlockEntity receiver = receiver(helper);
        linkField(helper, receiver, 8);
        MachineStats stats = receiverStats();
        double rain = stats.get(MachineStat.RAIN_FACTOR);
        double thunder = stats.get(MachineStat.THUNDER_FACTOR);

        helper.startSequence()
                .thenWaitUntil(() -> assertHeat(helper, receiver, expectedHeat(8, sun(level), 1), "noon, clear"))
                .thenExecute(() -> level.setDayTime(9000))
                .thenWaitUntil(() -> assertHeat(helper, receiver, expectedHeat(8, sun(level), 1), "afternoon, clear"))
                .thenExecute(() -> helper.assertTrue(sun(level) > 0.2 && sun(level) < 0.95, "fixture: the afternoon sun is partial, " + sun(level)))
                .thenExecute(() -> {
                    level.setDayTime(6000);
                    level.setWeatherParameters(0, 1_000_000, true, false);
                    level.setRainLevel(1);
                })
                .thenWaitUntil(() -> assertHeat(helper, receiver, expectedHeat(8, sun(level), rain), "noon, rain"))
                .thenExecute(() -> {
                    level.setWeatherParameters(0, 1_000_000, true, true);
                    level.setThunderLevel(1);
                })
                .thenWaitUntil(() -> assertHeat(helper, receiver, expectedHeat(8, sun(level), thunder), "noon, thunder"))
                .thenExecute(() -> {
                    noonClearSky(level);
                    level.setDayTime(18000);
                })
                .thenWaitUntil(() -> helper.assertTrue(receiver.heat() == 0, "At midnight the field must be cold, heat " + receiver.heat()))
                .thenExecute(() -> noonClearSky(level))
                .thenSucceed();
    }

    private static double sun(ServerLevel level) {
        return HeliostatMath.sunFactor(level.getSunAngle(1.0F));
    }

    private static void assertHeat(GameTestHelper helper, ReceiverBlockEntity receiver, double expected, String when) {
        helper.assertTrue(Math.abs(receiver.heat() - expected) <= Math.max(0.5, expected * EPSILON),
                when + ": heat should be " + expected + ", is " + receiver.heat());
    }

    // ---- team ownership (D9) ---------------------------------------------------------------------------------------

    /** A player of team {@code team} holding the Wrench. */
    private static FakePlayer teamPlayer(GameTestHelper helper, long team) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "heliostat" + team));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));
        return player;
    }

    /** Places {@code block} at {@code relative} as {@code placer} would. */
    private static void placeAs(GameTestHelper helper, FakePlayer placer, BlockPos relative, Block block) {
        helper.setBlock(relative, block);
        block.setPlacedBy(helper.getLevel(), helper.absolutePos(relative), block.defaultBlockState(), placer, new ItemStack(block));
    }

    @GameTest(template = FIELD)
    public static void anotherTeamCannotTakeAMirrorForItsReceiver(GameTestHelper helper) {
        FakePlayer owner = teamPlayer(helper, GameTestIds.next());
        FakePlayer stranger = teamPlayer(helper, GameTestIds.next());
        BlockPos mirrorPos = new BlockPos(14, 1, 17);
        BlockPos theirReceiver = new BlockPos(17, 5, 14);
        placeAs(helper, owner, mirrorPos, ModBlocks.HELIOSTAT_MIRROR.get());
        placeAs(helper, stranger, theirReceiver, ModBlocks.HELIOSTAT_RECEIVER.get());

        useWrench(helper, stranger, mirrorPos);
        useWrench(helper, stranger, theirReceiver);

        ReceiverBlockEntity receiver = (ReceiverBlockEntity) helper.getBlockEntity(theirReceiver);
        helper.assertTrue(receiver.linkedMirrors() == 0, "Another team's mirror must not be linked, got " + receiver.linkedMirrors());
        helper.assertTrue(((MirrorBlockEntity) helper.getBlockEntity(mirrorPos)).receiver().isEmpty(), "The mirror stays free");
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void anotherTeamCannotLinkAMirrorToItsReceiver(GameTestHelper helper) {
        FakePlayer owner = teamPlayer(helper, GameTestIds.next());
        FakePlayer stranger = teamPlayer(helper, GameTestIds.next());
        BlockPos mirrorPos = new BlockPos(14, 1, 17);
        placeAs(helper, owner, RECEIVER, ModBlocks.HELIOSTAT_RECEIVER.get());
        placeAs(helper, stranger, mirrorPos, ModBlocks.HELIOSTAT_MIRROR.get());

        useWrench(helper, stranger, mirrorPos);
        useWrench(helper, stranger, RECEIVER);

        ReceiverBlockEntity receiver = (ReceiverBlockEntity) helper.getBlockEntity(RECEIVER);
        helper.assertTrue(receiver.linkedMirrors() == 0, "Another team's receiver must refuse the link, got " + receiver.linkedMirrors());
        useWrench(helper, owner, mirrorPos);
        useWrench(helper, owner, RECEIVER);
        helper.assertTrue(receiver.linkedMirrors() == 0, "The receiver's team cannot take the stranger's mirror either");
        helper.succeed();
    }

    /** A mirror from before heliostats had owners is linked by no team, so no team can take it: it is placed again. */
    @GameTest(template = FIELD)
    public static void aMirrorWithoutAnOwnerIsLinkedByNoTeam(GameTestHelper helper) {
        FakePlayer player = teamPlayer(helper, GameTestIds.next());
        BlockPos ownMirror = new BlockPos(14, 1, 17);
        BlockPos oldMirror = new BlockPos(20, 1, 17);
        placeAs(helper, player, RECEIVER, ModBlocks.HELIOSTAT_RECEIVER.get());
        placeAs(helper, player, ownMirror, ModBlocks.HELIOSTAT_MIRROR.get());
        helper.setBlock(oldMirror, ModBlocks.HELIOSTAT_MIRROR.get());

        useWrench(helper, player, oldMirror);
        useWrench(helper, player, RECEIVER);
        useWrench(helper, player, ownMirror);
        useWrench(helper, player, RECEIVER);

        ReceiverBlockEntity receiver = (ReceiverBlockEntity) helper.getBlockEntity(RECEIVER);
        helper.assertTrue(receiver.linkedMirrors() == 1, "Only the team's own mirror links, got " + receiver.linkedMirrors());
        helper.assertTrue(((MirrorBlockEntity) helper.getBlockEntity(oldMirror)).receiver().isEmpty(), "The unowned mirror stays free");
        helper.succeed();
    }

    @GameTest(template = FIELD)
    public static void aHeliostatIsNotPlacedWithoutAProgression(GameTestHelper helper) {
        FakePlayer player = teamPlayer(helper, ModAttachments.NO_PROGRESSION);
        BlockPos floor = helper.absolutePos(new BlockPos(14, 0, 17));
        BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.HELIOSTAT_MIRROR.get()),
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));

        helper.assertTrue(ModBlocks.HELIOSTAT_MIRROR.get().getStateForPlacement(context) == null, "A mirror must not be placed without an owner");
        helper.assertTrue(ModBlocks.HELIOSTAT_RECEIVER.get().getStateForPlacement(context) == null, "Nor a receiver");
        helper.succeed();
    }
}
