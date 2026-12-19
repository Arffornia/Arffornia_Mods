package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ConsoleLever;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorItem;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The big Space Elevator (spec 025 amendment of 2026-12-08): placing the kit needs room and ground and a team without
 * one; three phases rise from materials in the storage; deliveries open at {@link ElevatorPhases#DELIVERY_PHASE} (G2);
 * taking the controller down refunds what was paid. A 23x57x23 platform holds a whole 19x55x19 Elevator: the player
 * stands at its north edge looking south, so the Elevator rises south of its controller (local x is east, z south).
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
    private static final BlockPos FLOOR = new BlockPos(11, 1, 2);
    private static final BlockPos CONTROLLER = FLOOR.above();

    private SpaceElevatorBuildGameTests() {
    }

    private static InMemoryProgressionBackend fake() {
        return ProgressionBackends.fake();
    }

    /** A player of team {@code team} north of the controller, looking south, the kit in hand. */
    static FakePlayer builder(GameTestHelper helper, long team) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "builder" + team));
        Vec3 at = helper.absoluteVec(new Vec3(11.5, 2, 0.5));
        player.moveTo(at.x, at.y, at.z, 0, 30);
        fake().createProgression(team);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(team, Set.of(), null, false));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        return player;
    }

    private static BlockHitResult kitHit(GameTestHelper helper) {
        BlockPos floor = helper.absolutePos(FLOOR);
        return new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
    }

    private static InteractionResult useKit(GameTestHelper helper, FakePlayer player) {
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
        return ElevatorLayout.cells(phase).stream().filter(cell -> cell.local().getY() == y).findFirst().orElseThrow();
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
        BlockPos spire = CONTROLLER.offset(0, ElevatorLayout.HEIGHT - 1, ElevatorLayout.CENTRE_Z);
        helper.setBlock(spire, Blocks.STONE);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "the site check reaches the top of the 55-block tower, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theKitIsRefusedWhenTooMuchOfTheBaseHangsOverNothing(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        for (int x = 2; x <= 8; x++) {
            for (int z = 2; z <= 20; z++) {
                helper.setBlock(new BlockPos(x, FLOOR.getY(), z), Blocks.AIR);
            }
        }

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "133 of 361 cells over nothing must be refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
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
     * The second kit goes one block behind the first: every cell of its own finished Elevator is free and on the
     * platform floor while the first is still a bare kit, so only the overlap of the two footprints can refuse it.
     */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aKitIsRefusedWhereAnotherTeamsElevatorWillStand(GameTestHelper helper) {
        FakePlayer first = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, first);
        FakePlayer second = builder(helper, GameTestIds.next());
        BlockPos behindFloor = FLOOR.south();
        BlockPos floor = helper.absolutePos(behindFloor);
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
        Component expected = Component.translatable("chat.arffornia.space_elevator.site_blocked", 1,
                firstController.getX(), firstController.getY(), firstController.getZ());
        Optional<Component> refusal = SpaceElevatorItem.refusal(context);
        helper.assertTrue(refusal.equals(Optional.of(expected)), "the refusal names the first Elevator, got " + refusal);
        helper.assertTrue(result == InteractionResult.FAIL, "an overlapping footprint is refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), behindFloor.above());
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
        BlockPos pad = world(helper, elevator, new BlockPos(ElevatorLayout.HALF_WIDTH, 0, ElevatorLayout.DEPTH - 1));
        helper.assertTrue(helper.getLevel().getBlockState(pad).equals(SpaceElevatorPartBlock.of(PartLook.IRON)), "an iron foot pad in the far corner");
        ElevatorLayout.Cell mastTop = cellAt(ElevatorPhases.TOWER, 51);
        BlockPos mast = world(helper, elevator, mastTop.local());
        helper.assertTrue(helper.getLevel().getBlockState(mast).isAir(), "the tower is not there yet");
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.MISSING, "the tower needs its own materials");

        stock(elevator, ElevatorPhases.TOWER);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the tower rises");
        helper.assertTrue(helper.getLevel().getBlockState(mast).equals(SpaceElevatorPartBlock.of(mastTop.look())), "the mast reaches 52 blocks");
        stock(elevator, ElevatorPhases.CROWN);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the launch ring rises");
        BlockPos rod = world(helper, elevator, new BlockPos(0, ElevatorLayout.HEIGHT - 1, ElevatorLayout.CENTRE_Z));
        helper.assertTrue(helper.getLevel().getBlockState(rod).equals(SpaceElevatorPartBlock.of(PartLook.ROD)), "the spire tops it, 55 high");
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
        BlockPos pad = world(helper, elevator, new BlockPos(ElevatorLayout.HALF_WIDTH, 0, ElevatorLayout.DEPTH - 1));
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

    /** The model's ports: the capsule port on the east face here (the front faces north) feeds the storage. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theCapsulePortFeedsTheStorageOnceTheFoundationStands(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos capsule = world(helper, elevator, ElevatorLayout.CAPSULE_PORT);
        BlockPos noyau = world(helper, elevator, ElevatorLayout.NOYAU_PORT);

        IItemHandler port = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, capsule, Direction.EAST);
        ItemStack left = port == null ? ItemStack.EMPTY : ItemHandlerHelper.insertItemStacked(port, new ItemStack(Items.COPPER_BLOCK, 3), false);

        helper.assertTrue(helper.getLevel().getBlockState(capsule).equals(SpaceElevatorPartBlock.of(PartLook.PORT)), "the capsule port stands");
        helper.assertTrue(capsule.getX() > elevator.getBlockPos().getX(), "on the east face, got " + capsule);
        helper.assertTrue(port != null && left.isEmpty() && elevator.countItems(Items.COPPER_BLOCK) == 3, "the blocks the tower needs reach the storage");
        IItemHandler noyauPort = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, noyau, Direction.WEST);
        helper.assertTrue(noyauPort != null && !noyauPort.insertItem(0, new ItemStack(Items.COPPER_BLOCK), false).isEmpty(),
                "the Noyau port is a port of its own and takes nothing before the launch ring stands");
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPhaseWaitsWhileABlockStandsInItsWay(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        BlockPos pad = world(helper, elevator, new BlockPos(-ElevatorLayout.HALF_WIDTH, 0, 0));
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
        BlockPos floor = world(helper, elevator, new BlockPos(0, 0, ElevatorLayout.CENTRE_Z));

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
        BlockPos floor = world(helper, elevator, new BlockPos(0, 0, ElevatorLayout.CENTRE_Z));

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
        long launchedAt = helper.getLevel().getGameTime();
        helper.succeedWhen(() -> {
            helper.assertTrue(fake().isCompleted(id, key), "the milestone is completed for the team");
            helper.assertTrue(elevator.countItems(Items.IRON_INGOT) == 0, "the goal's items are consumed");
            helper.assertTrue(elevator.lastLaunchGameTime() >= launchedAt, "the launch event fired for the renderer");
            forget(helper, elevator);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH, timeoutTicks = 200)
    public static void aLaunchThrowsTheConsoleLeverThenLetsItFallBack(GameTestHelper helper) {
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
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);

        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(elevator.leverLean(0) == ConsoleLever.REST_DEGREES, "a refused launch leaves the lever at rest");
                    MilestoneResult result = elevator.launch(player);
                    helper.assertTrue(result != null && result.isCompleted(), "the launch goes through, got " + result);
                })
                .thenExecuteAfter(ConsoleLever.THROW_TICKS + 1, () -> helper.assertTrue(
                        elevator.leverLean(0) == ConsoleLever.LAUNCH_DEGREES, "the lever is thrown, lean " + elevator.leverLean(0)))
                .thenExecuteAfter(ConsoleLever.DURATION_TICKS, () -> {
                    helper.assertTrue(elevator.leverLean(0) == ConsoleLever.REST_DEGREES, "the lever is back at rest, lean " + elevator.leverLean(0));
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

    private static boolean requestBuild(FakePlayer player, BlockPos controller) {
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
        Vec3 far = helper.absoluteVec(new Vec3(11.5, 2, -5.8));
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
