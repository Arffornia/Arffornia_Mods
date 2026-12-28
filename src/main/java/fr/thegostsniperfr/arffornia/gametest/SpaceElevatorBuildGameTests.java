package fr.thegostsniperfr.arffornia.gametest;

import java.util.Comparator;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorItem;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.network.ServerboundBuildElevatorPacket;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialBot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Collections;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The big Space Elevator (spec 025 amendment of 2026-12-08): placing the kit needs room and ground and a team without
 * one; three phases rise from materials in the storage; deliveries open at {@link ElevatorPhases#DELIVERY_PHASE} (G2);
 * taking the controller down refunds what was paid. The platform holds a whole site of the first level: the
 * player looks south, so the rocket stands south of the controller and the quay north of it (local x is east, z south).
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SpaceElevatorBuildGameTests {
    static final String PLATFORM = "platform_elevator";
    private static final long TUTORIAL_PLOT_PROGRESSION = -900_000L;
    /**
     * Its own batch: another class's Elevator placed in a neighbouring test can reach into this platform, and the kit
     * then refuses the site for the other team's footprint.
     */
    private static final String BATCH = "elevator_build";
    /** The floor block the kit is used on; the controller goes above it. The template's floor is at relative y 1. */
    static final BlockPos FLOOR = new BlockPos(18, 1, 14);
    static final BlockPos CONTROLLER = FLOOR.above();
    /** A slab in the far corner of the foundation, and a block of the quay floor. */
    private static final BlockPos CORNER = corner();

    private SpaceElevatorBuildGameTests() {
    }

    private static InMemoryProgressionBackend fake() {
        return ProgressionBackends.fake();
    }

    /** A player of team {@code team} north of the controller, looking south, the kit in hand. */
    static FakePlayer builder(GameTestHelper helper, long team) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "builder" + team));
        Vec3 at = helper.absoluteVec(new Vec3(18.5, 2, 11.5));
        player.moveTo(at.x, at.y, at.z, 0, 30);
        fake().createProgression(team);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, Set.of(), null, false));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        return player;
    }

    private static BlockPos corner() {
        return ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local)
                .max(Comparator.comparingInt(local -> local.getX() + local.getZ())).orElseThrow();
    }

    private static BlockHitResult kitHit(GameTestHelper helper) {
        BlockPos floor = helper.absolutePos(FLOOR);
        return new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
    }

    static InteractionResult useKit(GameTestHelper helper, FakePlayer player) {
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, kitHit(helper)));
    }

    private static String refusal(GameTestHelper helper, FakePlayer player) {
        return SpaceElevatorItem.refusal(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), kitHit(helper)))
                .map(Component::getString).orElse("no refusal");
    }

    static SpaceElevatorBlockEntity placed(GameTestHelper helper, FakePlayer player) {
        InteractionResult result = useKit(helper, player);
        helper.assertTrue(result.consumesAction(), "the kit should be placed, got " + result + ": " + refusal(helper, player));
        return (SpaceElevatorBlockEntity) helper.getBlockEntity(CONTROLLER);
    }

    static void stock(SpaceElevatorBlockEntity elevator, int phase) {
        for (ElevatorPhases.Cost cost : ElevatorPhases.cost(phase)) {
            ItemHandlerHelper.insertItemStacked(elevator.itemHandler, new ItemStack(cost.item(), cost.count()), false);
        }
    }

    static BlockPos world(GameTestHelper helper, SpaceElevatorBlockEntity elevator, BlockPos local) {
        return ElevatorLayout.toWorld(elevator.getBlockPos(), elevator.facing(), local);
    }

    /** A cell of {@code phase} at height {@code y}, relative to the template like {@link #CONTROLLER}. */
    private static ElevatorLayout.Cell cellAt(int phase, int y) {
        return ElevatorLayout.cells(phase).stream().filter(cell -> cell.isPart() && cell.local().getY() == y).findFirst().orElseThrow();
    }

    private static ElevatorLayout.Cell top() {
        return ElevatorLayout.all().stream().filter(ElevatorLayout.Cell::isPart).max(Comparator.comparingInt(cell -> cell.local().getY())).orElseThrow();
    }

    static void forget(GameTestHelper helper, SpaceElevatorBlockEntity elevator) {
        PlacedElevators.get(helper.getLevel().getServer()).remove(GlobalPos.of(helper.getLevel().dimension(), elevator.getBlockPos()));
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void placingTheKitRecordsAnUnbuiltElevatorForTheTeam(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);

        SpaceElevatorBlockEntity elevator = placed(helper, player);

        helper.assertTrue(elevator.getLinkedProgressionId() == team, "linked to the placer's team");
        helper.assertTrue(elevator.facing() == Direction.NORTH, "the controller faces the player, got " + elevator.facing());
        helper.assertTrue(elevator.phase() == ElevatorPhases.KIT, "nothing is built yet");
        helper.assertTrue(PlacedElevators.get(helper.getLevel().getServer()).phaseOf(team) == ElevatorPhases.KIT, "recorded at phase 0");
        helper.assertBlockPresent(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get(), CONTROLLER.above());
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theKitIsRefusedWhenABlockStandsWhereTheTowerGoes(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        BlockPos mast = CONTROLLER.offset(cellAt(ElevatorPhases.TOWER, 30).local());
        helper.setBlock(mast, Blocks.STONE);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "the kit stays in hand");
        helper.assertTrue(!PlacedElevators.get(helper.getLevel().getServer()).has(team), "nothing recorded");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theKitIsRefusedWhenABlockStandsWhereTheSpireGoes(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        BlockPos spire = CONTROLLER.offset(top().local());
        helper.setBlock(spire, Blocks.STONE);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "the site check reaches the top of the tower, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theKitIsRefusedWhenTooMuchOfTheBaseHangsOverNothing(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        List<BlockPos> hole = BlockPos.betweenClosedStream(new BlockPos(0, FLOOR.getY() - ElevatorSite.MAX_FILL, 0), new BlockPos(17, FLOOR.getY(), 41)).map(BlockPos::immutable).toList();
        Map<BlockPos, BlockState> ground = hole.stream().collect(Collectors.toMap(pos -> pos, helper::getBlockState));
        hole.forEach(pos -> helper.setBlock(pos, Blocks.AIR));

        InteractionResult result = useKit(helper, player);
        ground.forEach(helper::setBlock);

        helper.assertTrue(result == InteractionResult.FAIL, "half the site over nothing must be refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theKitGoesUpASlopeOnEarthThatFillsTheHollowsUnderIt(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        List<BlockPos> slope = ElevatorLayout.all().stream().filter(cell -> cell.isPart() && cell.local().getY() == 0 && cell.local().getX() < 0)
                .map(cell -> CONTROLLER.offset(cell.local())).toList();
        slope.forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        ArmorStand standing = helper.spawn(EntityType.ARMOR_STAND, CONTROLLER.offset(0, 0, 8));

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result.consumesAction(), "one step of slope is no reason to refuse, got " + result + ": " + refusal(helper, player));
        helper.assertBlockPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER.above());
        helper.assertBlockPresent(Blocks.DIRT, CONTROLLER);
        helper.assertBlockPresent(Blocks.DIRT, CONTROLLER.offset(0, 0, 8));
        helper.assertBlockPresent(Blocks.STONE, slope.getFirst());
        helper.assertTrue(standing.getY() >= helper.absolutePos(CONTROLLER.above()).getY(), "who stood in the hollow stands on the earth, at " + standing.getY());
        forget(helper, (SpaceElevatorBlockEntity) helper.getBlockEntity(CONTROLLER.above()));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void oneBlockToClearDoesNotRaiseTheSite(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        helper.setBlock(CONTROLLER.offset(CORNER.getX(), 0, CORNER.getZ()), Blocks.STONE);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "refused until the block is cleared, got " + result);
        helper.assertBlockPresent(Blocks.AIR, CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aRefusedKitFillsNothing(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        BlockPos hollow = FLOOR.offset(0, 0, 8);
        helper.setBlock(hollow, Blocks.AIR);
        helper.setBlock(CONTROLLER.offset(top().local()), Blocks.STONE);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "refused, got " + result);
        helper.assertBlockPresent(Blocks.AIR, hollow);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aTeamThatHasAnElevatorCannotPlaceASecondOne(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        GlobalPos first = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(0, 33, 0)));
        PlacedElevators.get(helper.getLevel().getServer()).add(team, first);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "a second Elevator is refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        PlacedElevators.get(helper.getLevel().getServer()).remove(first);
        helper.assertTrue(useKit(helper, player).consumesAction(), "once the first is gone, the team may place one: " + refusal(helper, player));
        forget(helper, (SpaceElevatorBlockEntity) helper.getBlockEntity(CONTROLLER));
        helper.succeed();
    }

    /**
     * The two kits stand side by side so that only the last column of one site and the first of the other meet: every
     * cell is free while the first is still a bare kit, so only the overlap of the two footprints can refuse it.
     */
    @GameTest(template = "platform_elevator_grown", batch = BATCH)
    public static void aKitIsRefusedWhereAnotherTeamsElevatorWillStand(GameTestHelper helper) {
        FakePlayer first = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, first);
        FakePlayer second = builder(helper, GameTestIds.next());
        BoundingBox site = ElevatorLayout.footprint(elevator.getBlockPos(), elevator.facing(), 0);
        BlockPos besideFloor = FLOOR.east(site.getXSpan() - 1);
        BlockPos floor = helper.absolutePos(besideFloor);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        BlockPlaceContext context = new BlockPlaceContext(second, InteractionHand.MAIN_HAND, second.getMainHandItem(), hit);
        BlockPos secondController = context.getClickedPos();
        Direction secondFacing = SpaceElevatorItem.facingFor(context);
        List<BlockPos> taken = ElevatorLayout.all().stream().map(cell -> ElevatorLayout.toWorld(secondController, secondFacing, cell.local()))
                .filter(pos -> !ElevatorSite.isFree(helper.getLevel(), pos)).toList();
        boolean supported = ElevatorSite.check(helper.getLevel(), secondController, secondFacing).supported();
        boolean controllerAndConsoleFree = ElevatorSite.isFree(helper.getLevel(), secondController)
                && ElevatorSite.isFree(helper.getLevel(), ElevatorLayout.toWorld(secondController, secondFacing, ElevatorLayout.consoleLocal()));
        BlockPos firstController = elevator.getBlockPos();

        InteractionResult result = second.getMainHandItem().useOn(new UseOnContext(second, InteractionHand.MAIN_HAND, hit));

        helper.assertTrue(taken.isEmpty() && supported && controllerAndConsoleFree,
                "the second site must be free and on ground, so only the overlap can refuse it: taken " + taken + ", supported " + supported);
        Component expected = Component.translatable("chat.arffornia.space_elevator.site_blocked_one",
                firstController.getX(), firstController.getY(), firstController.getZ());
        Optional<Component> refusal = SpaceElevatorItem.refusal(context);
        helper.assertTrue(refusal.equals(Optional.of(expected)), "the refusal names the first Elevator, got " + refusal);
        helper.assertTrue(result == InteractionResult.FAIL, "an overlapping footprint is refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), besideFloor.above());
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theKitIsRefusedToAPlayerWithoutAProgression(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        player.setData(ModAttachments.ACTIVE_PROGRESSION, ModAttachments.NO_PROGRESSION);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "no progression, no Elevator, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200, batch = BATCH)
    public static void thePhasesRiseInOrderFromTheirMaterials(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);

        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.MISSING, "nothing to build with");
        stock(elevator, ElevatorPhases.FOUNDATION);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises");
        helper.assertTrue(elevator.phase() == ElevatorPhases.FOUNDATION, "phase 1");
        helper.assertTrue(elevator.countItems(Items.STONE_BRICKS) == 0 && elevator.countItems(Items.IRON_BLOCK) == 0, "its materials are consumed");
        BlockPos pad = world(helper, elevator, CORNER);
        helper.assertTrue(helper.getLevel().getBlockState(pad).is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()), "the slab reaches the far corner");
        ElevatorLayout.Cell mastTop = cellAt(ElevatorPhases.TOWER, 45);
        BlockPos mast = world(helper, elevator, mastTop.local());
        helper.assertTrue(helper.getLevel().getBlockState(mast).isAir(), "the tower is not there yet");
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.MISSING, "the tower needs its own materials");

        stock(elevator, ElevatorPhases.TOWER);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the tower rises");
        helper.assertTrue(helper.getLevel().getBlockState(mast).equals(SpaceElevatorPartBlock.of(mastTop, elevator.facing())), "the tower reaches 46 blocks");
        stock(elevator, ElevatorPhases.CROWN);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the launch ring rises");
        helper.assertTrue(elevator.phase() == ElevatorPhases.LAST && elevator.acceptsModules(), "finished: the Noyau port opens");
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.COMPLETE, "nothing left to build");
        helper.assertTrue(PlacedElevators.get(helper.getLevel().getServer()).phaseOf(team) == ElevatorPhases.LAST, "the record follows");
        forget(helper, elevator);
        helper.succeed();
    }

    /**
     * The model draws what is built and lights up with the crown; the part blocks keep their collision but draw nothing,
     * the model draws them.
     */
    @GameTest(template = PLATFORM, timeoutTicks = 200, batch = BATCH)
    public static void theModelIsPoweredOnceTheCrownStandsAndThePartsOnlyCollide(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);

        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            helper.assertFalse(elevator.isPowered(), "unpowered before phase " + phase);
            stock(elevator, phase);
            helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "phase " + phase + " rises");
            helper.assertTrue(elevator.builtPhase() == phase, "the model draws phase " + phase);
        }

        helper.assertTrue(elevator.isPowered(), "powered once the crown stands");
        BlockPos pad = world(helper, elevator, CORNER);
        var part = helper.getLevel().getBlockState(pad);
        helper.assertTrue(part.getRenderShape() == RenderShape.INVISIBLE, "a part block draws nothing");
        helper.assertFalse(part.getCollisionShape(helper.getLevel(), pad).isEmpty(), "a part block still collides");
        forget(helper, elevator);
        helper.succeed();
    }

    /** A tutorial plot's compact Elevator counts as finished for deliveries but has no room for the tower. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aTutorialPlotElevatorDrawsNoTower(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);

        elevator.linkToProgression(TUTORIAL_PLOT_PROGRESSION);

        helper.assertTrue(TutorialSandbox.isSandboxId(TUTORIAL_PLOT_PROGRESSION), "a tutorial plot's progression id");
        helper.assertTrue(elevator.phase() == ElevatorPhases.LAST, "deliveries see a finished Elevator");
        helper.assertTrue(elevator.builtPhase() == ElevatorPhases.KIT, "the model draws nothing");
        helper.assertFalse(elevator.isPowered(), "and no lights");
        forget(helper, elevator);
        helper.succeed();
    }

    /** A port beside a stand takes what the next build step asks for. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aQuayPortFeedsTheStorageOnceTheFoundationStands(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos capsule = world(helper, elevator, ElevatorLayout.itemPorts(0).getLast());

        IItemHandler port = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, capsule, elevator.facing());
        ItemStack left = port == null ? ItemStack.EMPTY : ItemHandlerHelper.insertItemStacked(port, new ItemStack(Items.COPPER_BLOCK, 3), false);

        helper.assertTrue(helper.getLevel().getBlockState(capsule).getValue(SpaceElevatorPartBlock.LOOK) == PartLook.PORT, "the quay port stands");
        helper.assertTrue(port != null && left.isEmpty() && elevator.countItems(Items.COPPER_BLOCK) == 3, "the blocks the tower needs reach the storage");
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPhaseWaitsWhileABlockStandsInItsWay(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        BlockPos pad = world(helper, elevator, CORNER);
        helper.getLevel().setBlockAndUpdate(pad, Blocks.COBBLESTONE.defaultBlockState());
        stock(elevator, ElevatorPhases.FOUNDATION);

        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BLOCKED, "the cobblestone is in the way");
        helper.assertTrue(elevator.phase() == ElevatorPhases.KIT, "nothing built");
        helper.assertTrue(elevator.countItems(Items.STONE_BRICKS) == 192, "nothing consumed");
        helper.getLevel().setBlockAndUpdate(pad, Blocks.AIR.defaultBlockState());
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "builds once cleared");
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void partsCannotBeMinedWhileTheControllerStands(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos floor = world(helper, elevator, CORNER);

        float progress = helper.getLevel().getBlockState(floor).getDestroyProgress(player, helper.getLevel(), floor);

        helper.assertTrue(progress == 0.0F, "a part is unbreakable while its controller stands, got " + progress);
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void takingTheControllerDownRefundsThePaidPhases(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos floor = world(helper, elevator, CORNER);

        helper.getLevel().destroyBlock(helper.absolutePos(CONTROLLER), true);

        helper.assertTrue(helper.getLevel().getBlockState(floor).isAir(), "the foundation comes down");
        helper.assertTrue(!PlacedElevators.get(helper.getLevel().getServer()).has(team), "the team has no Elevator any more");
        AABB around = new AABB(helper.absolutePos(CONTROLLER)).inflate(4);
        helper.assertTrue(dropped(helper, around, Items.STONE_BRICKS) == 192, "the bricks come back, got " + dropped(helper, around, Items.STONE_BRICKS));
        helper.assertTrue(dropped(helper, around, Items.IRON_BLOCK) == 8, "the iron blocks come back");
        helper.assertTrue(dropped(helper, around, ModBlocks.SPACE_ELEVATOR.get().asItem()) == 1, "and the kit");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPhaseTheTutorialBotBuiltIsNotRefunded(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        placed(helper, player);
        TutorialBot.buildElevator(player, ElevatorPhases.FOUNDATION);

        helper.getLevel().destroyBlock(helper.absolutePos(CONTROLLER), true);

        AABB around = new AABB(helper.absolutePos(CONTROLLER)).inflate(4);
        helper.assertTrue(dropped(helper, around, Items.STONE_BRICKS) == 0, "no bricks the player never paid, got " + dropped(helper, around, Items.STONE_BRICKS));
        helper.assertTrue(dropped(helper, around, Items.IRON_BLOCK) == 0, "no iron blocks the player never paid, got " + dropped(helper, around, Items.IRON_BLOCK));
        helper.assertTrue(dropped(helper, around, ModBlocks.SPACE_ELEVATOR.get().asItem()) == 1, "the kit still comes back");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void onlyThePhasesThePlayerPaidAreRefundedAfterTheBotBuiltTheFoundation(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        TutorialBot.buildElevator(player, ElevatorPhases.FOUNDATION);
        stock(elevator, ElevatorPhases.TOWER);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the player builds the tower");

        helper.getLevel().destroyBlock(helper.absolutePos(CONTROLLER), true);

        AABB around = new AABB(helper.absolutePos(CONTROLLER)).inflate(4);
        helper.assertTrue(dropped(helper, around, Items.STONE_BRICKS) == 128, "only the tower's bricks come back, got " + dropped(helper, around, Items.STONE_BRICKS));
        helper.assertTrue(dropped(helper, around, Items.IRON_BLOCK) == 16, "only the tower's iron blocks come back, got " + dropped(helper, around, Items.IRON_BLOCK));
        helper.assertTrue(dropped(helper, around, Items.COPPER_BLOCK) == 16, "the tower's copper blocks come back");
        helper.succeed();
    }

    private static int dropped(GameTestHelper helper, AABB box, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, box).stream()
                .filter(entity -> entity.getItem().is(item)).mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200, batch = BATCH)
    public static void deliveriesOpenOnceTheFoundationStands(GameTestHelper helper) {
        int id = GameTestIds.next();
        String key = "gametest/elevator_build_" + id;
        FakePlayer player = builder(helper, id);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        fake().putModelMilestone(key, 1);
        ProgressionModels.apply(helper.getLevel().getServer(), ProgressionModel.of(fake().model(), "test-" + key));
        elevator.setCachedMilestoneDetails(new ArfforniaApiDtos.MilestoneDetails(id, key, "Test milestone " + id, "", 1, 1, 0,
                Collections.emptyList(), List.of(new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron Ingot", 2))));
        elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));

        helper.assertTrue(!elevator.deliveriesOpen(), "closed before the foundation");
        helper.assertTrue(elevator.launch(player) == null, "a launch on the bare kit does nothing");
        helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 2, "the goal's items stay");

        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        MilestoneResult result = elevator.launch(player);

        helper.assertTrue(result != null && result.isCompleted(), "the foundation opens deliveries, got " + result);
        helper.succeedWhen(() -> {
            helper.assertTrue(fake().isCompleted(id, key), "the milestone is completed for the team");
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 0, "the goal's items are consumed");
            forget(helper, elevator);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void onlyAnAcceptedLaunchSendsTheRocketUp(GameTestHelper helper) {
        int id = GameTestIds.next();
        String key = "gametest/elevator_lever_" + id;
        FakePlayer player = builder(helper, id);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        fake().putModelMilestone(key, 1);
        ProgressionModels.apply(helper.getLevel().getServer(), ProgressionModel.of(fake().model(), "test-" + key));
        elevator.setCachedMilestoneDetails(new ArfforniaApiDtos.MilestoneDetails(id, key, "Test milestone " + id, "", 1, 1, 0,
                Collections.emptyList(), List.of(new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron Ingot", 2))));
        elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        elevator.launch(player);
        elevator.assumeBuilt(ElevatorPhases.LAST);

        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(elevator.pad().show() == null, "a refused launch sends nothing");
                    MilestoneResult result = elevator.launch(player);
                    helper.assertTrue(result != null && result.isCompleted(), "the launch goes through, got " + result);
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(elevator.pad().show() != null, "an accepted launch flies");
                    forget(helper, elevator);
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theControllerKeepsItsFacingAndPhaseInItsSave(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);

        var saved = elevator.saveWithoutMetadata(helper.getLevel().registryAccess());
        SpaceElevatorBlockEntity copy = new SpaceElevatorBlockEntity(elevator.getBlockPos(),
                ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, Direction.NORTH));
        copy.loadWithComponents(saved, helper.getLevel().registryAccess());

        helper.assertTrue(copy.phase() == ElevatorPhases.FOUNDATION, "the phase survives a reload");
        forget(helper, elevator);
        helper.succeed();
    }


    private static SpaceElevatorMenu openMenu(FakePlayer player, SpaceElevatorBlockEntity elevator) {
        SpaceElevatorMenu menu = new SpaceElevatorMenu(1, player.getInventory(), elevator);
        player.containerMenu = menu; // FakePlayer.openMenu is a no-op
        return menu;
    }

    /** As a player who waits between two clicks: the pause between requests has its own test. */
    private static boolean requestBuild(FakePlayer player, BlockPos controller) {
        ServerPayloadChecks.forget(player.getUUID());
        return ServerboundBuildElevatorPacket.processOnServer(player, new ServerboundBuildElevatorPacket(controller));
    }

    private static void assertUntouched(GameTestHelper helper, SpaceElevatorBlockEntity elevator) {
        helper.assertTrue(elevator.phase() == ElevatorPhases.KIT, "nothing is built, got phase " + elevator.phase());
        helper.assertTrue(elevator.countItems(Items.STONE_BRICKS) == 192 && elevator.countItems(Items.IRON_BLOCK) == 8,
                "nothing is consumed, got " + elevator.countItems(Items.STONE_BRICKS) + " bricks and " + elevator.countItems(Items.IRON_BLOCK) + " iron blocks");
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBuildRequestWithoutTheMenuOpenIsRefused(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);

        boolean accepted = requestBuild(player, elevator.getBlockPos());

        helper.assertFalse(accepted, "a build request with no menu open must be refused");
        assertUntouched(helper, elevator);
        openMenu(player, elevator);
        helper.assertTrue(requestBuild(player, elevator.getBlockPos()) && elevator.phase() == ElevatorPhases.FOUNDATION,
                "the same request from the open menu builds, got phase " + elevator.phase());
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBuildRequestFromTooFarIsRefused(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        openMenu(player, elevator);
        Vec3 near = player.position();
        // 8.3 blocks from the controller's centre: past the payload's 8, yet within the menu's own reach (interaction
        // range + 4 from the eyes), so only the payload check can refuse it.
        Vec3 far = helper.absoluteVec(new Vec3(18.5, 2, 6.2));
        player.moveTo(far.x, far.y, far.z);

        boolean accepted = requestBuild(player, elevator.getBlockPos());

        helper.assertTrue(player.containerMenu.stillValid(player), "the menu itself still accepts the player at this distance");
        helper.assertFalse(accepted, "a build request from " + String.format("%.1f", Math.sqrt(player.distanceToSqr(Vec3.atCenterOf(elevator.getBlockPos()))))
                + " blocks away must be refused");
        assertUntouched(helper, elevator);
        player.moveTo(near.x, near.y, near.z);
        helper.assertTrue(requestBuild(player, elevator.getBlockPos()) && elevator.phase() == ElevatorPhases.FOUNDATION,
                "the same request from beside the Elevator builds, got phase " + elevator.phase());
        forget(helper, elevator);
        helper.succeed();
    }

    /**
     * A player with their own Elevator's menu open names another team's Elevator, standing within reach of both. The
     * request is refused because it does not name the open menu's Elevator.
     */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBuildRequestNamingAnotherTeamsElevatorFromYourOwnMenuIsRefused(GameTestHelper helper) {
        FakePlayer owner = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity theirs = placed(helper, owner);
        stock(theirs, ElevatorPhases.FOUNDATION);
        long otherTeam = GameTestIds.next();
        FakePlayer other = builder(helper, otherTeam);
        BlockPos ownPos = new BlockPos(5, CONTROLLER.getY(), 0);
        helper.setBlock(ownPos, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, Direction.NORTH));
        SpaceElevatorBlockEntity own = (SpaceElevatorBlockEntity) helper.getBlockEntity(ownPos);
        own.linkToProgression(otherTeam);
        Vec3 between = helper.absoluteVec(new Vec3(8.5, 2, 0.5));
        other.moveTo(between.x, between.y, between.z);
        openMenu(other, own);

        boolean accepted = requestBuild(other, theirs.getBlockPos());

        helper.assertFalse(accepted, "a build request for an Elevator other than the open menu's must be refused");
        assertUntouched(helper, theirs);
        helper.assertTrue(own.phase() == ElevatorPhases.KIT, "the requester's own Elevator is not built either, got phase " + own.phase());
        openMenu(owner, theirs);
        helper.assertTrue(requestBuild(owner, theirs.getBlockPos()) && theirs.phase() == ElevatorPhases.FOUNDATION,
                "the owner's request from its menu builds, got phase " + theirs.phase());
        forget(helper, theirs);
        helper.succeed();
    }

    /** D9: another team's player, even with the Elevator's menu open beside it, cannot build it with the owners' materials. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void anotherTeamCannotBuildTheElevatorWithItsMaterials(GameTestHelper helper) {
        FakePlayer owner = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, owner);
        stock(elevator, ElevatorPhases.FOUNDATION);
        FakePlayer stranger = builder(helper, GameTestIds.next());
        openMenu(stranger, elevator);

        boolean accepted = requestBuild(stranger, elevator.getBlockPos());

        helper.assertFalse(accepted, "another team's build request must be refused");
        assertUntouched(helper, elevator);
        forget(helper, elevator);
        helper.succeed();
    }
}
