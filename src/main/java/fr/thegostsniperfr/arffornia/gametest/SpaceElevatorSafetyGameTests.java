package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import java.util.Comparator;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A standing Space Elevator keeps its tower parts against creative players and block breakers (#183), and raising a
 * phase never traps whoever stands in the footprint (#185). Same platform as {@link SpaceElevatorBuildGameTests}:
 * the quay is north of the controller and the rocket south of it.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SpaceElevatorSafetyGameTests {
    private static final String PLATFORM = "platform_elevator";
    /** Its own batch: a site is wider than the platforms of other classes' Elevators, whose neighbours it would meet. */
    private static final String BATCH = "elevator_safety";
    private static final BlockPos FLOOR = new BlockPos(18, 1, 14);
    private static final BlockPos CONTROLLER = FLOOR.above();
    /** The easternmost foundation part one block above the ground, with nothing east of it. */
    private static final ElevatorLayout.Cell EAST = ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(cell -> cell.isPart() && cell.local().getY() == 1)
            .max(Comparator.comparingInt(cell -> cell.local().getX())).orElseThrow();
    private static final BlockPos EAST_LEG = CONTROLLER.offset(EAST.local());
    /** Where the pad's foot rises, in the middle of the foundation: local (0, 0, 11). */
    private static final Vec3 ON_THE_BAY_FLOOR = new Vec3(18.5, 2, 25.5);
    /** On the kerb, the middle of the east edge: local (16, 0, 9). */
    private static final Vec3 ON_THE_EAST_PORT = new Vec3(34.5, 2, 23.5);

    private SpaceElevatorSafetyGameTests() {
    }

    private static SpaceElevatorBlockEntity elevatorWithFoundation(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        stock(elevator, ElevatorPhases.FOUNDATION);
        helper.assertTrue(elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId())) == SpaceElevatorBlockEntity.BuildStatus.BUILT,
                "the foundation rises");
        return elevator;
    }

    private static SpaceElevatorBlockEntity placedElevator(GameTestHelper helper) {
        long team = GameTestIds.next();
        ProgressionBackends.fake().createProgression(team);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, Set.of(), null, false));
        FakePlayer player = builder(helper, team);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        BlockPos floor = helper.absolutePos(FLOOR);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        helper.assertTrue(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "the kit should be placed: " + ElevatorSite.check(helper.getLevel(), floor.above(), Direction.NORTH).problem());
        return (SpaceElevatorBlockEntity) helper.getBlockEntity(CONTROLLER);
    }

    /** A player of {@code team} north of the controller, looking south. */
    private static FakePlayer builder(GameTestHelper helper, long team) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("safety" + team).getBytes()), "safety" + team));
        Vec3 at = helper.absoluteVec(new Vec3(18.5, 2, 11.5));
        player.moveTo(at.x, at.y, at.z, 0, 30);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        return player;
    }

    private static void stock(SpaceElevatorBlockEntity elevator, int phase) {
        for (ElevatorPhases.Cost cost : ElevatorPhases.cost(phase)) {
            ItemHandlerHelper.insertItemStacked(elevator.itemHandler, new ItemStack(cost.item(), cost.count()), false);
        }
    }

    private static BlockPos world(SpaceElevatorBlockEntity elevator, BlockPos local) {
        return ElevatorLayout.toWorld(elevator.getBlockPos(), elevator.facing(), local);
    }

    private static void forget(GameTestHelper helper, SpaceElevatorBlockEntity elevator) {
        PlacedElevators.get(helper.getLevel().getServer()).remove(GlobalPos.of(helper.getLevel().dimension(), elevator.getBlockPos()));
    }

    /** A real connected player, so teleports and game mode changes go through the server's own code. */
    private static ServerPlayer joined(GameTestHelper helper, Vec3 relative) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "stand" + GameTestIds.next()), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        Vec3 at = helper.absoluteVec(relative);
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
        return player;
    }

    private static void assertClearOfTheTower(GameTestHelper helper, SpaceElevatorBlockEntity elevator, Entity entity, String who) {
        BoundingBox footprint = ElevatorLayout.footprint(elevator.getBlockPos(), elevator.facing(), elevator.level());
        helper.assertTrue(helper.getLevel().noCollision(entity, entity.getBoundingBox()), who + " is not inside a block, at " + entity.position());
        helper.assertFalse(footprint.isInside(entity.blockPosition()), who + " stands outside the footprint, at " + entity.blockPosition());
        helper.assertTrue(entity.isAlive(), who + " is alive");
    }

    // ------------------------------------------------------------------ #183: parts stay while the controller stands

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aCreativePlayerCannotBreakAPartOfAStandingElevator(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = elevatorWithFoundation(helper);
        BlockPos wall = world(elevator, EAST.local());
        ServerPlayer player = joined(helper, Vec3.atBottomCenterOf(EAST_LEG.east(2).below()));
        BlockState after;
        try {
            player.setGameMode(GameType.CREATIVE);

            player.gameMode.handleBlockBreakAction(wall, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.NORTH,
                    helper.getLevel().getMaxBuildHeight(), 0);

            after = helper.getLevel().getBlockState(wall);
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
            forget(helper, elevator);
        }
        helper.assertTrue(after.equals(SpaceElevatorPartBlock.of(EAST, Direction.NORTH)), "the leg part stays, got " + after);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aCreativePlayerStillTakesTheElevatorDownFromItsController(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = elevatorWithFoundation(helper);
        BlockPos floor = world(elevator, new BlockPos(0, 0, 11));
        ServerPlayer player = joined(helper, new Vec3(18.5, 2, 11.5));
        boolean floorGone;
        try {
            player.setGameMode(GameType.CREATIVE);

            player.gameMode.handleBlockBreakAction(helper.absolutePos(CONTROLLER), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    Direction.NORTH, helper.getLevel().getMaxBuildHeight(), 0);

            floorGone = helper.getLevel().getBlockState(floor).isAir();
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
            forget(helper, elevator);
        }
        helper.assertTrue(floorGone, "breaking the controller takes the parts down");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPartLeftWithoutAControllerCanStillBeMined(GameTestHelper helper) {
        BlockPos orphan = new BlockPos(1, 2, 7);
        helper.setBlock(orphan, SpaceElevatorPartBlock.of(PartLook.IRON));
        FakePlayer player = builder(helper, GameTestIds.next());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        BlockPos pos = helper.absolutePos(orphan);

        float progress = helper.getLevel().getBlockState(pos).getDestroyProgress(player, helper.getLevel(), pos);

        helper.assertTrue(progress > 0.0F, "an orphan part mines like stone, got " + progress);
        helper.succeed();
    }

    /**
     * A Create drill driven by a creative motor against a wall part, and a second one against cobblestone as the
     * control: the control proves the drills turn, the part must still stand well after a 3.5-hardness block would
     * have gone.
     */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 400)
    public static void aCreateDrillCannotBreakAPartOfAStandingElevator(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = elevatorWithFoundation(helper);
        BlockPos control = new BlockPos(18, 3, 1);
        helper.setBlock(control, Blocks.COBBLESTONE);
        drillAgainst(helper, EAST_LEG);
        drillAgainst(helper, control);

        helper.runAtTickTime(320, () -> {
            BlockState leg = helper.getBlockState(EAST_LEG);
            boolean controlGone = helper.getBlockState(control).isAir();
            forget(helper, elevator);
            helper.assertTrue(controlGone, "the control drill breaks its cobblestone, so the drills turn");
            helper.assertTrue(leg.equals(SpaceElevatorPartBlock.of(EAST, Direction.NORTH)), "the leg part stays, got " + leg);
            helper.succeed();
        });
    }

    /** A drill east of {@code target} facing west, turned by a creative motor east of it. */
    private static void drillAgainst(GameTestHelper helper, BlockPos target) {
        helper.setBlock(target.east(), facingWest("create:mechanical_drill"));
        helper.setBlock(target.east(2), facingWest("create:creative_motor"));
    }

    private static BlockState facingWest(String id) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        if (block == Blocks.AIR) {
            throw new IllegalStateException(id + " is not loaded: the GameTest server needs Create");
        }
        DirectionProperty facing = (DirectionProperty) block.getStateDefinition().getProperty("facing");
        return block.defaultBlockState().setValue(facing, Direction.WEST);
    }

    // ------------------------------------------------------------------ #185: nobody is trapped by a rising phase

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aMobStandingWhereTheFoundationGoesIsMovedOut(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        Mob pig = helper.spawnWithNoFreeWill(EntityType.PIG, ON_THE_BAY_FLOOR);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        helper.runAfterDelay(10, () -> {
            forget(helper, elevator);
            assertClearOfTheTower(helper, elevator, pig, "the pig");
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "the pig took no suffocation damage");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aPlayerStandingWhereTheFoundationGoesIsMovedOut(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        ServerPlayer player = joined(helper, new Vec3(10.5, 2, 25.5));
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        if (status != SpaceElevatorBlockEntity.BuildStatus.BUILT) {
            helper.getLevel().getServer().getPlayerList().remove(player);
            forget(helper, elevator);
            helper.fail("the foundation rises, got " + status);
        }
        helper.runAfterDelay(10, () -> {
            forget(helper, elevator);
            try {
                assertClearOfTheTower(helper, elevator, player, "the player");
            } finally {
                helper.getLevel().getServer().getPlayerList().remove(player);
            }
            helper.succeed();
        });
    }

    /**
     * An iron golem is 1.4 wide: on the column next to the footprint it would stick into the wall that rises there, so
     * it must go one column further. The platform leaves 2 columns east of the footprint, then the GameTest barrier
     * wall, opened here at the golem's height so that column has room for it.
     */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aWideMobAtTheEdgeIsMovedClearOfTheRisingWall(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        List<BlockPos> barrier = new ArrayList<>();
        for (int z = 0; z < 42; z++) {
            for (int y = 2; y <= 4; y++) {
                barrier.add(helper.absolutePos(new BlockPos(38, y, z)));
            }
        }
        barrier.forEach(pos -> helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        Mob golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, ON_THE_EAST_PORT);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        helper.runAfterDelay(10, () -> {
            forget(helper, elevator);
            try {
                assertClearOfTheTower(helper, elevator, golem, "the golem");
                helper.assertTrue(golem.getHealth() == golem.getMaxHealth(), "the golem took no suffocation damage");
            } finally {
                golem.discard();
                barrier.forEach(pos -> helper.getLevel().setBlock(pos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS));
            }
            helper.succeed();
        });
    }

    /**
     * Stone fills every spot the clearance may use, from the GameTest barrier ring inwards (the ground below is
     * stone), so the pig in the footprint has nowhere to go. Every block is put back afterwards.
     */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aPhaseWaitsWhenSomeoneInTheWayHasNowhereToGo(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        BlockPos controller = elevator.getBlockPos();
        BoundingBox footprint = ElevatorLayout.footprint(controller, elevator.facing(), 0);
        Map<BlockPos, BlockState> walled = new HashMap<>();
        for (int x = -1; x <= 38; x++) {
            for (int z = -1; z <= 42; z++) {
                for (int y = -1; y <= 5; y++) {
                    BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
                    if (footprint.isInside(pos)
                            || helper.getLevel().getBlockEntity(pos) != null) {
                        continue;
                    }
                    walled.put(pos, helper.getLevel().getBlockState(pos));
                    helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        Vec3 standing = ON_THE_BAY_FLOOR;
        Mob pig = helper.spawnWithNoFreeWill(EntityType.PIG, standing);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        BlockState under = helper.getBlockState(BlockPos.containing(standing));
        int bricks = elevator.countItems(Items.STONE_BRICKS);
        Vec3 pigAt = pig.position();
        walled.forEach((pos, state) -> helper.getLevel().setBlock(pos, state, Block.UPDATE_CLIENTS));
        forget(helper, elevator);
        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.OCCUPIED, "the build waits, got " + status);
        helper.assertTrue(elevator.phase() == ElevatorPhases.KIT, "nothing is built");
        helper.assertTrue(bricks == 192, "nothing is consumed, " + bricks + " bricks left");
        helper.assertTrue(under.isAir(), "no part where the pig stands, got " + under);
        helper.assertTrue(pigAt.distanceToSqr(helper.absoluteVec(standing)) < 0.01, "the pig stays put, at " + pigAt);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aRiderIsMovedWithItsMountAndBothEndClear(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        Mob pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 25.5));
        Mob rider = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(10.5, 3, 25.5));
        rider.startRiding(pig, true);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        helper.runAfterDelay(10, () -> {
            forget(helper, elevator);
            assertClearOfTheTower(helper, elevator, pig, "the pig");
            assertClearOfTheTower(helper, elevator, rider, "its rider");
            helper.assertTrue(rider.getVehicle() == pig, "the rider is still on the pig");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void anEmptyMinecartIsMovedOutOfTheFootprint(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        Entity cart = helper.spawn(EntityType.MINECART, new Vec3(22.5, 2, 25.5));
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        forget(helper, elevator);
        assertClearOfTheTower(helper, elevator, cart, "the minecart");
        helper.succeed();
    }

    /** The nearest spot east of the pig stands on magma: it must be passed over for a safe one. */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aMobIsNotMovedOntoAHazard(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        BlockPos magma = new BlockPos(36, 1, 23);
        helper.setBlock(magma, Blocks.MAGMA_BLOCK);
        Mob pig = helper.spawnWithNoFreeWill(EntityType.PIG, ON_THE_EAST_PORT);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        BlockPos landedOn = pig.blockPosition().below();
        forget(helper, elevator);
        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        helper.assertFalse(landedOn.equals(helper.absolutePos(magma)), "the pig is not put on the magma");
        assertClearOfTheTower(helper, elevator, pig, "the pig");
        helper.succeed();
    }

    /** Not through {@code helper.spawn}, which makes every mob persistent. */
    private static Squid wildSquid(GameTestHelper helper, Vec3 relative) {
        Squid squid = EntityType.SQUID.create(helper.getLevel());
        Vec3 at = helper.absoluteVec(relative);
        squid.moveTo(at.x, at.y, at.z);
        squid.setNoAi(true);
        helper.getLevel().addFreshEntity(squid);
        return squid;
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aSquidIsMovedIntoTheNearestWater(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        BlockPos pool = new BlockPos(36, 2, 23);
        helper.setBlock(pool, Blocks.WATER);
        Squid squid = wildSquid(helper, ON_THE_EAST_PORT);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        BlockPos at = squid.blockPosition();
        forget(helper, elevator);
        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        helper.assertFalse(squid.isRemoved(), "the squid is kept");
        helper.assertTrue(at.equals(helper.absolutePos(pool)), "the squid is in the pool, at " + at);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aWildSquidWithNoWaterNearIsRemovedRatherThanBlockingTheBuild(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        Squid squid = wildSquid(helper, ON_THE_BAY_FLOOR);
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        forget(helper, elevator);
        helper.assertFalse(squid.isPersistenceRequired(), "a wild squid");
        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises, got " + status);
        helper.assertTrue(squid.isRemoved(), "the squid is removed");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aNamedSquidWithNoWaterNearMakesTheBuildWait(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = placedElevator(helper);
        Squid squid = wildSquid(helper, ON_THE_BAY_FLOOR);
        squid.setCustomName(Component.translatable("block.arffornia.space_elevator"));
        stock(elevator, ElevatorPhases.FOUNDATION);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        forget(helper, elevator);
        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.OCCUPIED, "a kept squid is not removed, got " + status);
        helper.assertFalse(squid.isRemoved(), "the squid is still there");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aMobWhereTheMastRisesIsMovedOut(GameTestHelper helper) {
        SpaceElevatorBlockEntity elevator = elevatorWithFoundation(helper);
        BlockPos mastFoot = ElevatorLayout.cells(ElevatorPhases.TOWER).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local)
                .filter(local -> local.getY() == 24).findFirst().orElseThrow();
        Mob pig = helper.spawnWithNoFreeWill(EntityType.PIG, Vec3.atBottomCenterOf(CONTROLLER.offset(mastFoot)));
        stock(elevator, ElevatorPhases.TOWER);

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(builder(helper, elevator.getLinkedProgressionId()));

        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the tower rises, got " + status);
        helper.runAfterDelay(10, () -> {
            forget(helper, elevator);
            assertClearOfTheTower(helper, elevator, pig, "the pig");
            helper.succeed();
        });
    }
}
