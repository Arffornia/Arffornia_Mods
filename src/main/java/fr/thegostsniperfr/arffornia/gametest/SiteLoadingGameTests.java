package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;

/**
 * What a launch site does when its chunks come back. These sites stand far from every platform, in chunks the test holds
 * loaded and lets go: only a real unload saves the block's pending tick and brings it back as the game does.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SiteLoadingGameTests {
    private static final String PLATFORM = "platform", GROWN = "platform_elevator_grown", BATCH = "elevator_loading";
    private static final int AWAY = 200;
    /** Loaded without ticking, as chunks are at the edge of what a player who comes back sees. */
    private static final TicketType<BlockPos> IN_SIGHT = TicketType.create("arffornia_test_in_sight", Vec3i::compareTo);

    private SiteLoadingGameTests() {
    }

    /** The last column of a chunk, so that the far side of the site is as many chunks away as it can be. */
    private static BlockPos farAway(GameTestHelper helper, int blocks) {
        ChunkPos chunk = new ChunkPos(helper.absolutePos(BlockPos.ZERO).offset(blocks, 0, 0));
        return new BlockPos(chunk.getMaxBlockX(), 100, chunk.getMaxBlockZ());
    }

    private static void hold(ServerLevel level, BoundingBox ground, boolean isHeld) {
        for (int x = SectionPos.blockToSectionCoord(ground.minX()); x <= SectionPos.blockToSectionCoord(ground.maxX()); x++) {
            for (int z = SectionPos.blockToSectionCoord(ground.minZ()); z <= SectionPos.blockToSectionCoord(ground.maxZ()); z++) {
                level.setChunkForced(x, z, isHeld);
                if (isHeld) {
                    // Now: the test server ticks as fast as it can and would outrun the loading.
                    level.getChunk(x, z);
                }
            }
        }
    }

    /** Lets the site go and waits until it is unloaded: the test server never has time left for that, which a save of the level does. */
    private static GameTestSequence away(GameTestHelper helper, GameTestSequence sequence, SpaceElevatorBlockEntity elevator, BoundingBox ground) {
        return sequence.thenExecute(() -> hold(helper.getLevel(), ground, false)).thenWaitUntil(() -> {
            if (!elevator.isRemoved()) {
                helper.getLevel().getChunkSource().save(true);
            }
            helper.assertTrue(elevator.isRemoved(), "the site is unloaded");
        }).thenIdle(AWAY);
    }

    /** Blocks tick in a chunk only once its entities are there too. */
    private static void assertTicks(GameTestHelper helper, BlockPos at) {
        long chunk = ChunkPos.asLong(at);
        helper.assertTrue(helper.getLevel().areEntitiesLoaded(chunk) && helper.getLevel().getChunkSource().isPositionTicking(chunk), "the chunk ticks");
    }

    private static SpaceElevatorBlockEntity finished(ServerLevel level, BlockPos at, long team, int stage) {
        level.setBlockAndUpdate(at, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, Direction.NORTH));
        level.setBlockAndUpdate(at.above(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState());
        SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) level.getBlockEntity(at);
        elevator.linkToProgression(team);
        elevator.assumeBuilt(ElevatorPhases.LAST);
        Progressions.store(level.getServer(), atStage(team, stage));
        return elevator;
    }

    private static ProgressionSnapshot atStage(long team, int stage) {
        return new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), stage, null);
    }

    private static boolean isLoaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) != null;
    }

    private static boolean isPart(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof SpaceElevatorPartBlock;
    }

    /** The tick saved with the chunk still counted what was left when everybody went away. */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 1200)
    public static void aFlightThatEndedWhileNobodyWasThereIsOverOnReturn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = farAway(helper, 6_000);
        BoundingBox ground = ElevatorLayout.footprint(at, Direction.NORTH, 1);
        hold(level, ground, true);
        SpaceElevatorBlockEntity elevator = finished(level, at, GameTestIds.next(), 1);

        GameTestSequence flight = helper.startSequence().thenWaitUntil(() -> assertTicks(helper, at)).thenIdle(20).thenExecute(() -> {
            RocketShow show = RocketShow.at(RocketShow.Size.ORDINARY, 0, 0);
            elevator.pad().setShow(show.jump(show.timing().end - AWAY / 20.0, level.getGameTime()));
            elevator.flightChanged();
            Progressions.store(level.getServer(), atStage(elevator.getLinkedProgressionId(), 2));
        });
        away(helper, flight, elevator, ground).thenExecute(() -> {
            level.getChunkSource().addRegionTicket(IN_SIGHT, new ChunkPos(at), 0, at);
            level.getChunk(at);
        }).thenIdle(20).thenExecute(() -> hold(level, ground, true)).thenWaitUntil(() -> assertTicks(helper, at)).thenIdle(40).thenExecute(() -> {
            level.getChunkSource().removeRegionTicket(IN_SIGHT, new ChunkPos(at), 0, at);
            RocketShow show = ((SpaceElevatorBlockEntity) level.getBlockEntity(at)).pad().show();
            hold(level, ground, false);
            helper.assertTrue(show != null && show.size() == RocketShow.Size.STAGE && show.leverTick() > level.getGameTime(),
                    "the flight ended long ago: the one for the stage opened meanwhile gets ready, got " + show);
        }).thenSucceed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 1200)
    public static void aLostBlockIsPutBackWhenTheSiteLoadsAgain(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = farAway(helper, 9_000);
        BoundingBox ground = ElevatorLayout.footprint(at, Direction.NORTH, RocketSite.LAST_LEVEL);
        hold(level, ground, true);
        SpaceElevatorBlockEntity elevator = finished(level, at, GameTestIds.next(), 4);
        elevator.resize(RocketSite.LAST_LEVEL);
        BlockPos lost = ElevatorLayout.upTo(RocketSite.LAST_LEVEL, ElevatorPhases.LAST).stream().filter(ElevatorLayout.Cell::isPart)
                .map(cell -> ElevatorLayout.toWorld(at, Direction.NORTH, cell.local())).max(Comparator.comparingInt(BlockPos::getX)).orElseThrow();

        GameTestSequence loss = helper.startSequence().thenWaitUntil(() -> assertTicks(helper, at)).thenIdle(20)
                .thenExecute(() -> level.setBlock(lost, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        away(helper, loss, elevator, ground).thenExecute(() -> hold(level, ground, true)).thenWaitUntil(() -> assertTicks(helper, at)).thenIdle(60).thenExecute(() -> {
            boolean isBack = isPart(level, lost);
            hold(level, ground, false);
            helper.assertTrue(isBack, "the missing block is back");
        }).thenSucceed();
    }

    /** The blocks of a neighbour whose post is not loaded look like the site's own: it waits until they can be told apart. */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 400)
    public static void aSiteDoesNotGrowWhileANeighboursPostIsNotLoaded(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // The game loads two chunks more than it ticks: the front of the site on a chunk's edge leaves the neighbour just outside.
        BlockPos any = farAway(helper, 12_000), at = any.north(ElevatorLayout.footprint(any, Direction.NORTH, 1).minZ() & 15);
        BoundingBox ground = ElevatorLayout.footprint(at, Direction.NORTH, 1);
        GlobalPos neighbour = GlobalPos.of(level.dimension(), at.north(2 * ElevatorLayout.REACH - 1));
        hold(level, ground, true);
        PlacedElevators.get(level.getServer()).add(GameTestIds.next(), neighbour);
        SpaceElevatorBlockEntity elevator = finished(level, at, GameTestIds.next(), 2);

        helper.startSequence().thenWaitUntil(() -> assertTicks(helper, at)).thenIdle(40).thenExecute(() -> {
            helper.assertFalse(isLoaded(level, neighbour.pos()), "the neighbour is not loaded");
            int early = elevator.level();
            PlacedElevators.get(level.getServer()).remove(neighbour);
            helper.assertTrue(early == 0, "it waits, got level " + early);
        }).thenIdle(40).thenExecute(() -> {
            hold(level, ground, false);
            helper.assertTrue(elevator.level() == 1, "then it grows, got level " + elevator.level());
        }).thenSucceed();
    }

    /** The game stopped between the save of the site's level and the save of its blocks. */
    @GameTest(template = GROWN, batch = BATCH, timeoutTicks = 60)
    public static void aLoadedSiteClearsTheInvisibleBlocksOfAnotherLevel(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(41, 2, 14));
        SpaceElevatorBlockEntity elevator = finished(level, at, GameTestIds.next(), 1);
        elevator.resize(0);
        BlockPos leftover = ElevatorLayout.toWorld(at, Direction.NORTH, ElevatorLayout.upTo(2, ElevatorPhases.LAST).stream().filter(ElevatorLayout.Cell::isPart)
                .map(ElevatorLayout.Cell::local).filter(local -> !ElevatorLayout.isPart(0, ElevatorPhases.LAST, local)).findFirst().orElseThrow());
        level.setBlock(leftover, ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState(), Block.UPDATE_CLIENTS);

        elevator.onLoad();

        helper.succeedWhen(() -> helper.assertFalse(isPart(level, leftover), "the block of the bigger site is gone"));
    }

    /** The tower behind a tutorial plot belongs to nobody and is only drawn. */
    @GameTest(template = GROWN, batch = BATCH, timeoutTicks = 60)
    public static void aTowerThatServesNobodyRaisesNoBlocksWhenItLoads(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(41, 2, 14));
        SpaceElevatorBlockEntity elevator = finished(level, at, ModAttachments.NO_PROGRESSION, 1);

        elevator.onLoad();

        helper.runAfterDelay(30, () -> {
            Stream<BlockPos> parts = ElevatorLayout.all().stream().filter(cell -> cell.isPart() && !cell.local().equals(ElevatorLayout.consoleLocal()))
                    .map(cell -> ElevatorLayout.toWorld(at, Direction.NORTH, cell.local()));
            long raised = parts.filter(pos -> isPart(level, pos)).count();
            helper.assertTrue(raised == 0, "nothing is raised, got " + raised + " blocks");
            helper.succeed();
        });
    }
}
