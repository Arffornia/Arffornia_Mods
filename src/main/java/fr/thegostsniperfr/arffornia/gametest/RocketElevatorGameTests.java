package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.compat.create.QuayLine;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.scene.RocketDemo;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorGoals;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The rocket site in play: what its quay takes and from whom, when the rocket leaves, and how the site grows. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RocketElevatorGameTests {
    private static final String PLATFORM = SpaceElevatorBuildGameTests.PLATFORM, GROWN = "platform_elevator_grown";
    private static final String BATCH = "elevator_rocket";
    private static final BlockPos GROWN_CONTROLLER = new BlockPos(41, 2, 14);

    private RocketElevatorGameTests() {
    }

    private static ArfforniaApiDtos.MilestoneRequirement asks(String item, int count) {
        return new ArfforniaApiDtos.MilestoneRequirement("minecraft:" + item, item, count);
    }

    /** A finished site whose team targets a goal asking for {@code requirements}. */
    static SpaceElevatorBlockEntity withGoal(GameTestHelper helper, FakePlayer player, long team, ArfforniaApiDtos.MilestoneRequirement... requirements) {
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        SpaceElevatorBuildGameTests.stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        elevator.assumeBuilt(ElevatorPhases.LAST);
        target(helper, elevator, team, requirements);
        return elevator;
    }

    private static void target(GameTestHelper helper, SpaceElevatorBlockEntity elevator, long team, ArfforniaApiDtos.MilestoneRequirement... requirements) {
        String key = "gametest/rocket_" + GameTestIds.next();
        ProgressionBackends.fake().putModelMilestone(key, 1);
        ProgressionModels.apply(helper.getLevel().getServer(), ProgressionModel.of(ProgressionBackends.fake().model(), "test-" + key));
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, Set.of(), (int) team, false, Set.of(), 1, key));
        elevator.setCachedMilestoneDetails(new ArfforniaApiDtos.MilestoneDetails((int) team, key, "Goal", "", 1, 1, 0, List.of(), Arrays.asList(requirements)));
    }

    private static BlockPos port(GameTestHelper helper, SpaceElevatorBlockEntity elevator, int index) {
        return SpaceElevatorBuildGameTests.world(helper, elevator, ElevatorLayout.itemPorts(elevator.level()).get(index));
    }

    private static void useOn(GameTestHelper helper, FakePlayer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        Vec3 beside = Vec3.atCenterOf(pos);
        player.moveTo(beside.x, beside.y, beside.z);
        BlockHitResult hit = new BlockHitResult(beside, Direction.UP, pos, false);
        BlockState state = helper.getLevel().getBlockState(pos);
        if (!state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    private static int left(IItemHandler handler, Item item, int count) {
        return ItemHandlerHelper.insertItemStacked(handler, new ItemStack(item, count), false).getCount();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aHandOnAPortDeliversOnlyWhatIsStillAsked(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = withGoal(helper, player, team, asks("iron_ingot", 10));
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 64);

        useOn(helper, player, port(helper, elevator, 0), iron);

        helper.assertTrue(iron.getCount() == 54, "10 of the 64 ingots are taken, left " + iron.getCount());
        helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 10, "10 are on the quay, got " + elevator.countItems(Items.IRON_INGOT));
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** The bollard beside a port hides half of its face, so the whole stand answers. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aHandBesideThePortStillDeliversThere(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = withGoal(helper, player, team, asks("iron_ingot", 10));
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 64);
        BlockPos ahead = port(helper, elevator, 0).relative(elevator.facing());
        BlockPos beside = Direction.Plane.HORIZONTAL.stream().map(ahead::relative)
                .filter(at -> !at.equals(port(helper, elevator, 0)) && !helper.getLevel().getBlockState(at).isAir()).findFirst().orElseThrow();

        useOn(helper, player, beside, iron);
        helper.assertTrue(iron.getCount() == 54, "the bollard beside the port takes the 10 asked, left " + iron.getCount());

        ItemStack sticks = new ItemStack(Items.STICK, 5);
        useOn(helper, player, beside, sticks);
        helper.assertTrue(sticks.getCount() == 5, "what nobody asks for stays in the hand");
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** The game opens the menu of a block for a spectator without what the screen reads. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void thePostOffersNoMenuToASpectator(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 10));

        helper.assertTrue(elevator.getBlockState().getMenuProvider(helper.getLevel(), elevator.getBlockPos()) == null, "no menu but the one the post opens itself");
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPlayerOfAnotherTeamCannotDeliver(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 10));
        FakePlayer stranger = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 10);

        useOn(helper, stranger, port(helper, elevator, 0), iron);

        helper.assertTrue(iron.getCount() == 10, "nothing is taken from another team's player");
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void everyQuayPortTakesEveryWantedItemAndGivesNothingBack(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 70), asks("gold_ingot", 5));
        for (int i = 0; i < ElevatorLayout.itemPorts(0).size(); i++) {
            IItemHandler handler = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, port(helper, elevator, i), elevator.facing());

            helper.assertTrue(handler != null, "port " + i + " takes pipes");
            helper.assertTrue(left(handler, Items.IRON_INGOT, 35) == 0, "port " + i + " takes its half of the iron");
            helper.assertTrue(left(handler, Items.DIRT, 1) == 1, "port " + i + " refuses what is not asked");
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                helper.assertTrue(handler.extractItem(slot, 64, false).isEmpty(), "nothing comes back out of port " + i);
            }
            helper.assertTrue(left(handler, Items.GOLD_INGOT, 5) == (i == 0 ? 0 : 5), "the five gold ingots go in once, port " + i);
        }
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** Pipes, hoppers and belts reach a port through its visible mouth only (owner, 2026-12-24). */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aQuayPortTakesItemsThroughItsMouthOnlyAndThePostThroughNoSide(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 70));
        for (BlockPos port : elevator.itemPorts()) {
            for (Direction side : Direction.values()) {
                boolean isOpen = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, port, side) != null;
                helper.assertTrue(isOpen == (side == elevator.facing()), "port " + port + " is " + (isOpen ? "open" : "closed") + " to the " + side);
            }
            helper.assertTrue(helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, port, null) == null, "nobody gets round the mouth by naming no side");
            helper.assertTrue(helper.getLevel().getBlockState(port.relative(elevator.facing())).isAir(), "there is room for a hopper before the mouth");
        }
        for (Direction side : Direction.values()) {
            helper.assertTrue(helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, elevator.getBlockPos(), side) == null
                    && helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, elevator.getBlockPos().above(), side) == null, "the launch post shows no way in, " + side);
        }
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** A player with an elytra hits the rocket on its pad, and flies through the place it left. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theRocketIsAWallOnlyWhileItStandsOnItsPad(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 4));
        ElevatorLayout.Cell hull = ElevatorLayout.cells(0, ElevatorPhases.LAST).stream().filter(cell -> cell.look() == PartLook.HULL).findFirst().orElseThrow();
        BlockPos at = SpaceElevatorBuildGameTests.world(helper, elevator, hull.local());
        helper.getLevel().setBlockAndUpdate(at, SpaceElevatorPartBlock.of(hull, elevator.facing()));
        ItemEntity faller = new ItemEntity(helper.getLevel(), at.getX(), at.getY(), at.getZ(), new ItemStack(Items.IRON_INGOT));
        long now = helper.getLevel().getGameTime();

        helper.assertFalse(helper.getLevel().getBlockState(at).getCollisionShape(helper.getLevel(), at, CollisionContext.of(faller)).isEmpty(), "the standing rocket stops a player");
        elevator.pad().setShow(RocketShow.at(RocketShow.Size.ORDINARY, 0, now - 400));
        helper.assertTrue(helper.getLevel().getBlockState(at).getCollisionShape(helper.getLevel(), at, CollisionContext.of(faller)).isEmpty(), "nothing is left there while it flies");
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void aVanillaHopperFillsTheQuayAndOnlyTheLaunchButtonSendsTheRocketUp(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = withGoal(helper, player, team, asks("iron_ingot", 4));
        BlockPos port = port(helper, elevator, 0);
        Direction side = elevator.portFront(port).orElseThrow();
        BlockPos hopper = port.relative(side);
        helper.getLevel().setBlockAndUpdate(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, side.getOpposite()));
        ((HopperBlockEntity) helper.getLevel().getBlockEntity(hopper)).setItem(0, new ItemStack(Items.IRON_INGOT, 6));

        helper.runAtTickTime(80, () -> {
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 4, "the hopper brings the four asked, got " + elevator.countItems(Items.IRON_INGOT));
            helper.assertTrue(((HopperBlockEntity) helper.getLevel().getBlockEntity(hopper)).countItem(Items.IRON_INGOT) == 2, "and keeps the rest");
            helper.assertTrue(elevator.isReady() && elevator.pad().isLoading(), "the crane loads the finished goal by itself");
            helper.assertTrue(elevator.pad().show() == null, "but nothing leaves by itself");

            useOn(helper, player, elevator.getBlockPos(), ItemStack.EMPTY);
            useOn(helper, player, elevator.getBlockPos().above(), ItemStack.EMPTY);
        });
        helper.runAtTickTime(90, () -> {
            helper.assertTrue(elevator.pad().show() == null && elevator.countItems(Items.IRON_INGOT) == 4, "a right click on the post hands nothing in and launches nothing");
            elevator.launch(player);
        });
        helper.runAtTickTime(100, () -> {
            helper.assertTrue(elevator.pad().show() != null && elevator.pad().show().size() == RocketShow.Size.ORDINARY, "an ordinary flight leaves, got " + elevator.pad().show());
            helper.assertTrue(elevator.pad().moment(helper.getLevel().getGameTime()).seconds() < 0, "once the crane is done");
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 0, "the goal's items are gone");
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.succeed();
        });
    }

    /** A Create funnel put on a port takes the items dropped on it, as at the end of a player's line. */
    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void aCreateFunnelFeedsAPort(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 4));
        BlockPos port = port(helper, elevator, 0);
        Direction side = elevator.portFront(port).orElseThrow();
        Block funnel = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:andesite_funnel"));
        BlockState state = funnel.defaultBlockState();
        for (var property : state.getProperties()) {
            if (property.getName().equals("facing") && property instanceof DirectionProperty facing) {
                state = state.setValue(facing, side);
            }
            if (property.getName().equals("extracting") && property instanceof BooleanProperty extracting) {
                state = state.setValue(extracting, false);
            }
        }
        BlockPos at = port.relative(side);
        helper.getLevel().setBlockAndUpdate(at, state);
        Vec3 drop = Vec3.atCenterOf(at);
        ItemEntity item = new ItemEntity(helper.getLevel(), drop.x, drop.y - 0.3, drop.z, new ItemStack(Items.IRON_INGOT, 4), 0, 0, 0);
        helper.getLevel().addFreshEntity(item);

        helper.succeedWhen(() -> {
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 4, "the funnel brings the ingots, got " + elevator.countItems(Items.IRON_INGOT));
            SpaceElevatorBuildGameTests.forget(helper, elevator);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 400)
    public static void anAe2ExportBusStopsAtWhatIsAsked(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 4));
        BlockPos port = port(helper, elevator, 0);
        Direction side = elevator.portFront(port).orElseThrow();

        Ae2ExportLine.build(helper.getLevel(), port.relative(side), side.getOpposite(), Items.IRON_INGOT);

        helper.runAtTickTime(300, () -> {
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 4, "an endless store fills the four asked and no more, got " + elevator.countItems(Items.IRON_INGOT));
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aGoalOfThreeItemsFliesTheBiggerFlight(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = withGoal(helper, player, team, asks("iron_ingot", 1), asks("gold_ingot", 1), asks("copper_ingot", 1));
        for (Item item : List.of(Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT)) {
            left(elevator.itemHandler, item, 1);
        }

        elevator.launch(player);

        helper.assertTrue(elevator.pad().show() != null && elevator.pad().show().size() == RocketShow.Size.GOAL, "got " + elevator.pad().show());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    private static Set<String> completed(GameTestHelper helper, long team) {
        return Progressions.find(helper.getLevel().getServer(), team).orElseThrow().completedKeys();
    }

    /** One rocket, one goal: the next one may be chosen and filled while the rocket is out, and is handed in once it is back. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void goalsFilledDuringAFlightAreOnlyPreparedAndWaitForTheRocket(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = withGoal(helper, player, team, asks("iron_ingot", 1));
        left(elevator.intake(), Items.IRON_INGOT, 1);
        elevator.launch(player);
        RocketShow flight = elevator.pad().show();
        int afterFirst = completed(helper, team).size();

        target(helper, elevator, team, asks("gold_ingot", 2));
        left(elevator.intake(), Items.GOLD_INGOT, 2);
        MilestoneResult second = elevator.launch(player);
        int afterSecond = completed(helper, team).size();
        target(helper, elevator, team, asks("copper_ingot", 3));
        left(elevator.intake(), Items.COPPER_INGOT, 3);
        MilestoneResult third = elevator.launch(player);
        int afterThird = completed(helper, team).size();

        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(afterFirst == 1, "the first goal is done, got " + afterFirst);
        helper.assertTrue(second == null && afterSecond == 0 && third == null && afterThird == 0,
                "nothing else counts while the rocket is out, got " + second + " and " + third);
        helper.assertTrue(elevator.countItems(Items.GOLD_INGOT) == 2 && elevator.countItems(Items.COPPER_INGOT) == 3, "what was brought stays on the quay");
        helper.assertTrue(elevator.pad().show().equals(flight) && elevator.pad().waiting() == null, "and no second flight is promised, got " + elevator.pad().waiting());

        elevator.pad().setShow(null);
        elevator.launch(player);
        helper.assertTrue(completed(helper, team).size() == 1 && elevator.pad().show() != null && elevator.countItems(Items.COPPER_INGOT) == 0, "once it is back the prepared goal flies");
        helper.assertTrue(elevator.countItems(Items.GOLD_INGOT) == 2 && elevator.hasSurplus(elevator.wants()), "what the goal given up asked for can be taken back");
        helper.succeed();
    }

    /** What a player who comes near in the middle of a flight receives. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aLateClientGetsTheFlightAndTheWantsButNotTheStorage(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 8));
        left(elevator.intake(), Items.IRON_INGOT, 3);
        long lever = helper.getLevel().getGameTime() - 600;
        elevator.pad().setShow(RocketShow.at(RocketShow.Size.GOAL, 0, lever));

        CompoundTag tag = elevator.getUpdateTag(helper.getLevel().registryAccess());
        SpaceElevatorBlockEntity client = new SpaceElevatorBlockEntity(elevator.getBlockPos(), elevator.getBlockState());
        client.loadWithComponents(tag, helper.getLevel().registryAccess());

        helper.assertTrue(client.pad().moment(lever + 600).seconds() == 30, "the same moment of the flight, got " + client.pad().moment(lever + 600));
        helper.assertTrue(client.wants().size() == 1 && client.wants().getFirst().given() == 3, "what the boards show, got " + client.wants());
        helper.assertFalse(tag.contains("inventory") || tag.contains("noyau"), "the storage stays on the server");
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    // ------------------------------------------------------------------ levels

    static SpaceElevatorBlockEntity grownSite(GameTestHelper helper, FakePlayer player, long team, int stage) {
        BlockPos at = helper.absolutePos(GROWN_CONTROLLER);
        BlockState state = ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, Direction.NORTH);
        helper.getLevel().setBlockAndUpdate(at, state);
        ModBlocks.SPACE_ELEVATOR.get().setPlacedBy(helper.getLevel(), at, state, player, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) helper.getLevel().getBlockEntity(at);
        elevator.assumeBuilt(ElevatorPhases.LAST);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), stage, null));
        return elevator;
    }

    @GameTest(template = GROWN, batch = BATCH)
    public static void theSiteGrowsToTheTeamsStageAndKeepsItsTwoDocks(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 3);

        elevator.grow(player);

        helper.assertTrue(elevator.level() == 2, "stage 3 is level 2, got " + elevator.level());
        for (int i = 0; i < 2; i++) {
            BlockPos port = port(helper, elevator, i);
            helper.assertTrue(helper.getLevel().getBlockState(port).getBlock() instanceof SpaceElevatorPartBlock
                    && helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, port, elevator.facing()) != null, "port " + i + " of two works");
        }
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = GROWN, batch = BATCH)
    public static void aSiteWithABlockInItsWayStaysAsItIsUntilItIsCleared(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 2);
        BlockPos inTheWay = ElevatorLayout.upTo(1, ElevatorPhases.LAST).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local)
                .filter(local -> !ElevatorLayout.isCell(0, ElevatorPhases.LAST, local)).findFirst().orElseThrow();
        BlockPos chest = SpaceElevatorBuildGameTests.world(helper, elevator, inTheWay);
        helper.getLevel().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());

        elevator.grow(player);

        helper.assertTrue(elevator.level() == 0, "it stays small, got " + elevator.level());
        helper.assertTrue(helper.getLevel().getBlockState(chest).is(Blocks.CHEST), "the player's chest is not touched");
        helper.getLevel().setBlockAndUpdate(chest, Blocks.AIR.defaultBlockState());
        elevator.grow(player);
        helper.assertTrue(elevator.level() == 1, "it grows once the way is clear, got " + elevator.level());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** Air that the next level fills: a chest there is the player's, so the site waits. */
    @GameTest(template = GROWN, batch = BATCH)
    public static void aChestWhereTheNextLevelRisesStopsTheGrowth(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 3);
        elevator.resize(1);
        BlockPos above = parts(2).stream().filter(local -> !ElevatorLayout.isCell(1, ElevatorPhases.LAST, local)).findFirst().orElseThrow();
        BlockPos chest = SpaceElevatorBuildGameTests.world(helper, elevator, above);
        helper.getLevel().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());

        elevator.grow(player);

        helper.assertTrue(helper.getLevel().getBlockState(chest).is(Blocks.CHEST), "the chest is still there");
        helper.assertTrue(elevator.level() == 1, "and the site waits, got " + elevator.level());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    private static Set<BlockPos> parts(int level) {
        return ElevatorLayout.upTo(level, ElevatorPhases.LAST).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local).collect(Collectors.toSet());
    }

    @GameTest(template = GROWN, batch = BATCH)
    public static void aGrownSiteLeavesNoInvisibleBlockOfItsOldSize(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 3);
        elevator.resize(0);

        elevator.grow(player);

        Set<BlockPos> standing = parts(2);
        List<BlockPos> left = Stream.of(0, 1).flatMap(old -> parts(old).stream()).filter(local -> !standing.contains(local) && !local.equals(ElevatorLayout.consoleLocal()))
                .filter(local -> helper.getLevel().getBlockState(SpaceElevatorBuildGameTests.world(helper, elevator, local)).getBlock() instanceof SpaceElevatorPartBlock).distinct().toList();
        helper.assertTrue(elevator.level() == 2 && left.isEmpty(), left.size() + " old blocks still collide, the first at " + left.stream().findFirst());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = GROWN, batch = BATCH, timeoutTicks = 60)
    public static void aLoadedSitePutsBackABlockItLost(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 1);
        elevator.resize(0);
        BlockPos lost = SpaceElevatorBuildGameTests.world(helper, elevator, parts(0).stream().filter(local -> local.getY() > 6).findFirst().orElseThrow());
        helper.getLevel().setBlock(lost, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

        elevator.onLoad();

        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getLevel().getBlockState(lost).getBlock() instanceof SpaceElevatorPartBlock, "the missing block is back");
            SpaceElevatorBuildGameTests.forget(helper, elevator);
        });
    }

    /** A blocked site told its team at every load of its chunk, each time somebody walked by. */
    @GameTest(template = GROWN, batch = BATCH, timeoutTicks = 60)
    public static void aBlockedSiteSaysNothingWhenItsChunkLoads(GameTestHelper helper) {
        int team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 2);
        BlockPos added = parts(1).stream().filter(local -> !ElevatorLayout.isCell(0, ElevatorPhases.LAST, local)).findFirst().orElseThrow();
        helper.getLevel().setBlockAndUpdate(SpaceElevatorBuildGameTests.world(helper, elevator, added), Blocks.CHEST.defaultBlockState());
        ServerPlayer mate = TeamGoalGameTests.join(helper, team);

        elevator.onLoad();

        helper.runAfterDelay(30, () -> {
            boolean isTold = ClientPackets.sentTo(mate, ClientboundTeamNewsPacket.class).findAny().isPresent();
            mate.server.getPlayerList().remove(mate);
            helper.assertTrue(elevator.level() == 0 && !isTold, "blocked, and silent about it: told " + isTold);
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.succeed();
        });
    }

    /** The launch before it already had its line of chat. */
    @GameTest(template = GROWN, batch = BATCH, timeoutTicks = 100)
    public static void aSiteBlockedAfterAFlightTellsTheTeamOnACard(GameTestHelper helper) {
        int team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = grownSite(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, 2);
        BlockPos added = parts(1).stream().filter(local -> !ElevatorLayout.isCell(0, ElevatorPhases.LAST, local)).findFirst().orElseThrow();
        helper.getLevel().setBlockAndUpdate(SpaceElevatorBuildGameTests.world(helper, elevator, added), Blocks.CHEST.defaultBlockState());
        ServerPlayer mate = TeamGoalGameTests.join(helper, team);

        helper.runAfterDelay(30, () -> {
            int before = LaunchEffectsGameTests.chat(mate).size();
            elevator.grow(null);
            int lines = LaunchEffectsGameTests.chat(mate).size() - before;
            long cards = ClientPackets.sentTo(mate, ClientboundTeamNewsPacket.class).count();
            mate.server.getPlayerList().remove(mate);
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.assertTrue(lines == 0 && cards == 1, "one card and no chat, got " + cards + " and " + lines);
            helper.succeed();
        });
    }

    @GameTest(template = GROWN, batch = BATCH)
    public static void aSiteStaysOutOfAProtectedZone(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = grownSite(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, 2);
        BlockPos added = parts(1).stream().filter(local -> !ElevatorLayout.isCell(0, ElevatorPhases.LAST, local)).findFirst().orElseThrow();
        ResourceLocation zone = protect(helper, SpaceElevatorBuildGameTests.world(helper, elevator, added));

        elevator.grow(null);

        PlacedZones.get(helper.getLevel().getServer()).forget(zone);
        helper.assertTrue(elevator.level() == 0, "it does not grow into the zone, got level " + elevator.level());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBuildStepStaysOutOfAProtectedZone(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        SpaceElevatorBuildGameTests.stock(elevator, ElevatorPhases.FOUNDATION);
        BlockPos part = ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local).findFirst().orElseThrow();
        ResourceLocation zone = protect(helper, SpaceElevatorBuildGameTests.world(helper, elevator, part));

        SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhase(player);

        PlacedZones.get(helper.getLevel().getServer()).forget(zone);
        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BLOCKED && elevator.phase() == ElevatorPhases.KIT, "refused, got " + status);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aKitIsRefusedWhereItsSiteWouldReachAProtectedZone(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        BlockPos part = ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local).findFirst().orElseThrow();
        ResourceLocation zone = protect(helper, ElevatorLayout.toWorld(helper.absolutePos(SpaceElevatorBuildGameTests.CONTROLLER), Direction.NORTH, part));

        SpaceElevatorBuildGameTests.useKit(helper, player);

        PlacedZones.get(helper.getLevel().getServer()).forget(zone);
        helper.assertTrue(helper.getBlockState(SpaceElevatorBuildGameTests.CONTROLLER).isAir(), "the kit is not placed");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aKitIsRefusedWhereItsEarthWouldFillAProtectedZone(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        BlockPos hollow = SpaceElevatorBuildGameTests.FLOOR.offset(0, 0, 8);
        helper.setBlock(hollow, Blocks.AIR);
        ResourceLocation zone = protect(helper, helper.absolutePos(hollow));

        SpaceElevatorBuildGameTests.useKit(helper, player);

        PlacedZones.get(helper.getLevel().getServer()).forget(zone);
        helper.assertTrue(helper.getBlockState(SpaceElevatorBuildGameTests.CONTROLLER).isAir(), "the kit is not placed");
        helper.assertBlockPresent(Blocks.AIR, hollow);
        helper.succeed();
    }

    private static ResourceLocation protect(GameTestHelper helper, BlockPos at) {
        ResourceLocation zone = ResourceLocation.fromNamespaceAndPath("arffornia_test", "site_" + GameTestIds.next());
        PlacedZones.get(helper.getLevel().getServer()).put(new PlacedZones.Placed(zone, helper.getLevel().dimension(), at, at, 0, new BoundingBox(at)));
        return zone;
    }

    /** All the server's teams share the website's limit. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void openingThePostAgainDoesNotAskTheWebsiteAgain(GameTestHelper helper) {
        int team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = withGoal(helper, player, team, asks("iron_ingot", 1));
        ArfforniaApiDtos.MilestoneDetails first = elevator.getCachedMilestoneDetails();
        ProgressionBackends.fake().putMilestone(first);
        ElevatorGoals.open(player, elevator);
        ProgressionBackends.fake().putMilestone(new ArfforniaApiDtos.MilestoneDetails(first.id(), first.key(), "Asked again", "", 1, 1, 0, List.of(), first.requirements()));

        ServerPlayer mate = TeamGoalGameTests.join(helper, team);
        mate.updateOptions(new ClientInformation("fr_fr", 2, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false));
        ElevatorGoals.open(mate, elevator);
        ElevatorGoals.open(player, elevator);
        boolean isEnglishKept = !String.valueOf(elevator.getCachedMilestoneDetails()).contains("Asked again");
        mate.updateOptions(new ClientInformation("de_de", 2, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false));
        ElevatorGoals.open(mate, elevator);
        mate.server.getPlayerList().remove(mate);

        String shown = String.valueOf(elevator.getCachedMilestoneDetails());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(isEnglishKept && !shown.contains("Asked again"), "the goal read a moment ago is still good");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void thereIsNoRoomAboveTheTopOfTheWorld(GameTestHelper helper) {
        BlockPos above = helper.absolutePos(BlockPos.ZERO).atY(helper.getLevel().getMaxBuildHeight());

        helper.assertFalse(ElevatorSite.isFree(helper.getLevel(), above), "a cell above the build limit can never be built");
        helper.assertTrue(ElevatorSite.isFree(helper.getLevel(), above.below()), "the last one can");
        helper.succeed();
    }

    @GameTest(template = GROWN, batch = BATCH)
    public static void theSiteDoesNotChangeUnderAFlyingRocket(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 2);
        elevator.pad().launch(RocketShow.Size.STAGE, helper.getLevel().getGameTime());

        elevator.grow(player);

        helper.assertTrue(elevator.level() == 0, "it waits for the rocket, got " + elevator.level());
        elevator.pad().setShow(null);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = GROWN, batch = BATCH, timeoutTicks = 60)
    public static void aFlightCutShortIsFollowedByTheGrowthAtOnce(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 2);
        long now = helper.getLevel().getGameTime();
        elevator.pad().setShow(RocketShow.at(RocketShow.Size.GOAL, 0, now));
        elevator.flightChanged();

        elevator.pad().setShow(elevator.pad().show().jump(elevator.pad().show().timing().end - 0.5, now));
        elevator.flightChanged();

        helper.succeedWhen(() -> {
            helper.assertTrue(elevator.level() == 1, "the site grows when the flight ends, not when it would have, got " + elevator.level());
            SpaceElevatorBuildGameTests.forget(helper, elevator);
        });
    }

    /** The line of {@code make rocket-demo}, at both ends of the quay: it brings the goal by itself, and never stops the site from growing. */
    @GameTest(template = GROWN, batch = "elevator_create", timeoutTicks = 600)
    public static void aCreateBeltFeedsAQuayAndLeavesTheSiteRoomToGrow(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 1);
        elevator.resize(0);
        target(helper, elevator, team, asks("iron_ingot", 5), asks("gold_ingot", 7));
        List<QuayLine> lines = List.of(RocketDemo.linesOf(elevator).getFirst(), RocketDemo.linesOf(elevator).getLast());
        helper.assertTrue(!lines.getFirst().port().equals(lines.getLast().port()) && lines.stream().allMatch(line -> line.out() == elevator.facing()), "one line before each port");
        lines.forEach(line -> line.build(helper.getLevel()));
        ((ChestBlockEntity) helper.getLevel().getBlockEntity(lines.getFirst().chest())).setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        ((ChestBlockEntity) helper.getLevel().getBlockEntity(lines.getLast().chest())).setItem(0, new ItemStack(Items.GOLD_INGOT, 7));

        helper.onEachTick(() -> lines.forEach(line -> line.keepTurning(helper.getLevel())));
        helper.succeedWhen(() -> {
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 5, "the first belt brings the 5 iron ingots: " + lines.getFirst().describe(helper.getLevel()));
            helper.assertTrue(elevator.countItems(Items.GOLD_INGOT) == 7, "the other belt brings the 7 gold ingots: " + lines.getLast().describe(helper.getLevel()));
            Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 3, null));
            elevator.pad().setShow(null);
            elevator.grow(player);
            helper.assertTrue(elevator.level() == 2, "the lines are in nobody's way, level " + elevator.level());
            SpaceElevatorBuildGameTests.forget(helper, elevator);
        });
    }

    @GameTest(template = GROWN, batch = "elevator_create", timeoutTicks = 600)
    public static void aLineEmptiedAfterAChangeOfGoalCarriesTheNewItems(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = grownSite(helper, player, team, 1);
        elevator.resize(0);
        target(helper, elevator, team, asks("gold_ingot", 7));
        QuayLine line = RocketDemo.linesOf(elevator).getFirst();
        line.build(helper.getLevel());
        ChestBlockEntity chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(line.chest());
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 64));

        helper.runAfterDelay(100, () -> {
            line.empty(helper.getLevel());
            chest.setItem(0, new ItemStack(Items.GOLD_INGOT, 7));
        });

        helper.onEachTick(() -> line.keepTurning(helper.getLevel()));
        helper.succeedWhen(() -> {
            helper.assertTrue(elevator.countItems(Items.GOLD_INGOT) == 7, "the belt brings the 7 gold ingots: " + line.describe(helper.getLevel()));
            SpaceElevatorBuildGameTests.forget(helper, elevator);
        });
    }

    // ------------------------------------------------------------------ towers of before

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 100)
    public static void aTowerOfTheOldShapeIsTakenDownAndRefundedOnceItsTeamIsThere(GameTestHelper helper) {
        int team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        SpaceElevatorBuildGameTests.stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos at = elevator.getBlockPos();
        BlockPos oldMast = SpaceElevatorBuildGameTests.world(helper, elevator, new BlockPos(9, 50, 9));
        helper.getLevel().setBlockAndUpdate(oldMast, ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState());
        CompoundTag saved = elevator.saveWithFullMetadata(helper.getLevel().registryAccess());
        saved.remove("layout");
        saved.remove("rocket");
        elevator.loadWithComponents(saved, helper.getLevel().registryAccess());
        elevator.onLoad();

        ServerPlayer[] mate = new ServerPlayer[1];
        helper.runAfterDelay(30, () -> {
            helper.assertFalse(helper.getLevel().getBlockState(at).isAir(), "it waits for somebody to give the refund to");
            mate[0] = TeamGoalGameTests.join(helper, team);
            mate[0].teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY() + 40, at.getZ() - 6.5, 0, 0);
        });
        helper.runAfterDelay(45, () -> {
            helper.assertFalse(helper.getLevel().getBlockState(at).isAir(), "too far away to pick anything up");
            mate[0].teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY() + 8, at.getZ() - 6.5, 0, 0);
        });
        helper.runAfterDelay(60, () -> {
            mate[0].server.getPlayerList().remove(mate[0]);
            helper.assertTrue(helper.getLevel().getBlockState(at).isAir(), "the controller is gone");
            helper.assertTrue(helper.getLevel().getBlockState(oldMast).isAir(), "and the old mast");
            int bricks = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(5)).stream()
                    .filter(entity -> entity.getItem().is(Items.STONE_BRICKS)).mapToInt(entity -> entity.getItem().getCount()).sum();
            helper.assertTrue(bricks == 192, "the bricks come back, got " + bricks);
            helper.succeed();
        });
    }

    /** Nobody of the team came yet: whoever breaks the post must not leave the invisible rest of the tower behind. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void breakingThePostOfAnOldTowerTakesAllOfItDown(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        BlockPos oldMast = SpaceElevatorBuildGameTests.world(helper, elevator, new BlockPos(9, 50, 9));
        helper.getLevel().setBlockAndUpdate(oldMast, ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState());
        CompoundTag saved = elevator.saveWithFullMetadata(helper.getLevel().registryAccess());
        saved.remove("layout");
        saved.putInt("phase", ElevatorPhases.LAST);
        elevator.loadWithComponents(saved, helper.getLevel().registryAccess());

        helper.getLevel().destroyBlock(elevator.getBlockPos(), true);

        helper.assertTrue(helper.getLevel().getBlockState(oldMast).isAir(), "the old mast is gone too");
        helper.succeed();
    }

    /** It may be saved again before the ground it is taken down on is loaded. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aTowerOfTheOldShapeSavedBeforeItIsTakenDownStaysOne(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 1));
        CompoundTag old = elevator.saveWithoutMetadata(helper.getLevel().registryAccess());
        int layout = old.getInt("layout");
        old.remove("layout");
        SpaceElevatorBlockEntity waiting = new SpaceElevatorBlockEntity(elevator.getBlockPos(), elevator.getBlockState());
        waiting.loadWithComponents(old, helper.getLevel().registryAccess());

        int savedAgain = waiting.saveWithoutMetadata(helper.getLevel().registryAccess()).getInt("layout");

        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(layout != 0 && savedAgain != layout, "still saved as an old tower, got layout " + savedAgain);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aFlightGoesOnAfterARestart(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = withGoal(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, asks("iron_ingot", 1));
        long now = helper.getLevel().getGameTime();
        elevator.pad().launch(RocketShow.Size.GOAL, now - 400);

        CompoundTag saved = elevator.saveWithoutMetadata(helper.getLevel().registryAccess());
        SpaceElevatorBlockEntity again = new SpaceElevatorBlockEntity(elevator.getBlockPos(), elevator.getBlockState());
        again.loadWithComponents(saved, helper.getLevel().registryAccess());

        RocketPad.Moment moment = again.pad().moment(now);
        helper.assertTrue(moment.seconds() == 20 && moment.timing().grade == RocketShow.Size.GOAL.grade(), "20 seconds into the same flight, got " + moment);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }
}
