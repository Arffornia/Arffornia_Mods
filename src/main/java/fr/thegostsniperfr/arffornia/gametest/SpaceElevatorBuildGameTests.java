package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorItem;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import java.util.Set;
import java.util.UUID;

/**
 * The big Space Elevator (spec 025 amendment of 2026-12-08): placing the kit needs room and ground and a team without
 * one; three phases rise from materials in the storage; deliveries open at {@link ElevatorPhases#DELIVERY_PHASE} (G2);
 * taking the controller down refunds what was paid. A 15x34x15 platform holds a whole Elevator: the player stands at
 * its north edge looking south, so the Elevator rises south of its controller.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SpaceElevatorBuildGameTests {
    private static final String PLATFORM = "platform_elevator";
    /** The floor block the kit is used on; the controller goes above it. The template's floor is at relative y 1. */
    private static final BlockPos FLOOR = new BlockPos(7, 1, 2);
    private static final BlockPos CONTROLLER = FLOOR.above();

    private SpaceElevatorBuildGameTests() {
    }

    private static InMemoryProgressionBackend fake() {
        return ProgressionBackends.fake();
    }

    /** A player of team {@code team} north of the controller, looking south, the kit in hand. */
    private static FakePlayer builder(GameTestHelper helper, long team) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "builder" + team));
        Vec3 at = helper.absoluteVec(new Vec3(7.5, 2, 0.5));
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

    private static SpaceElevatorBlockEntity placed(GameTestHelper helper, FakePlayer player) {
        InteractionResult result = useKit(helper, player);
        helper.assertTrue(result.consumesAction(), "the kit should be placed, got " + result + ": " + refusal(helper, player));
        return (SpaceElevatorBlockEntity) helper.getBlockEntity(CONTROLLER);
    }

    private static void stock(SpaceElevatorBlockEntity elevator, int phase) {
        for (ElevatorPhases.Cost cost : ElevatorPhases.cost(phase)) {
            ItemHandlerHelper.insertItemStacked(elevator.itemHandler, new ItemStack(cost.item(), cost.count()), false);
        }
    }

    private static BlockPos world(GameTestHelper helper, SpaceElevatorBlockEntity elevator, BlockPos local) {
        return ElevatorLayout.toWorld(elevator.getBlockPos(), elevator.facing(), local);
    }

    private static void forget(GameTestHelper helper, SpaceElevatorBlockEntity elevator) {
        PlacedElevators.get(helper.getLevel().getServer()).remove(GlobalPos.of(helper.getLevel().dimension(), elevator.getBlockPos()));
    }

    // ---- placement -------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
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

    @GameTest(template = PLATFORM)
    public static void theKitIsRefusedWhenABlockStandsWhereTheTowerGoes(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        BlockPos tether = CONTROLLER.offset(0, 12, ElevatorLayout.CENTRE_Z);
        helper.setBlock(tether, Blocks.STONE);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "the kit stays in hand");
        helper.assertTrue(!PlacedElevators.get(helper.getLevel().getServer()).has(team), "nothing recorded");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theKitIsRefusedWhenTooMuchOfTheBaseHangsOverNothing(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        for (int x = 2; x <= 6; x++) {
            for (int z = 2; z <= 12; z++) {
                helper.setBlock(new BlockPos(x, FLOOR.getY(), z), Blocks.AIR);
            }
        }

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "55 of 121 cells over nothing must be refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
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

    @GameTest(template = PLATFORM)
    public static void aKitIsRefusedWhereAnotherTeamsElevatorWillStand(GameTestHelper helper) {
        FakePlayer first = builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = placed(helper, first);
        FakePlayer second = builder(helper, GameTestIds.next());
        BlockPos besideFloor = FLOOR.east(3);
        BlockPos floor = helper.absolutePos(besideFloor);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);

        InteractionResult result = second.getMainHandItem().useOn(new UseOnContext(second, InteractionHand.MAIN_HAND, hit));

        helper.assertTrue(result == InteractionResult.FAIL, "an overlapping footprint is refused, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), besideFloor.above());
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theKitIsRefusedToAPlayerWithoutAProgression(GameTestHelper helper) {
        FakePlayer player = builder(helper, GameTestIds.next());
        player.setData(ModAttachments.ACTIVE_PROGRESSION, ModAttachments.NO_PROGRESSION);

        InteractionResult result = useKit(helper, player);

        helper.assertTrue(result == InteractionResult.FAIL, "no progression, no Elevator, got " + result);
        helper.assertBlockNotPresent(ModBlocks.SPACE_ELEVATOR.get(), CONTROLLER);
        helper.succeed();
    }

    // ---- phases ----------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void thePhasesRiseInOrderFromTheirMaterials(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);

        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.MISSING, "nothing to build with");
        stock(elevator, ElevatorPhases.FOUNDATION);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the foundation rises");
        helper.assertTrue(elevator.phase() == ElevatorPhases.FOUNDATION, "phase 1");
        helper.assertTrue(elevator.countItems(Items.STONE_BRICKS) == 0 && elevator.countItems(Items.IRON_BLOCK) == 0, "its materials are consumed");
        BlockPos corner = world(helper, elevator, new BlockPos(ElevatorLayout.HALF_WIDTH, 1, ElevatorLayout.DEPTH - 1));
        helper.assertTrue(helper.getLevel().getBlockState(corner).equals(SpaceElevatorPartBlock.of(PartLook.IRON)), "an iron corner of the wall");
        BlockPos tetherTop = world(helper, elevator, new BlockPos(0, 29, ElevatorLayout.CENTRE_Z));
        helper.assertTrue(helper.getLevel().getBlockState(tetherTop).isAir(), "the tower is not there yet");
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.MISSING, "the tower needs its own materials");

        stock(elevator, ElevatorPhases.TOWER);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the tower rises");
        helper.assertTrue(helper.getLevel().getBlockState(tetherTop).equals(SpaceElevatorPartBlock.of(PartLook.CHAIN)), "the tether reaches the top");
        stock(elevator, ElevatorPhases.CROWN);
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "the launch ring rises");
        BlockPos rod = world(helper, elevator, new BlockPos(0, ElevatorLayout.HEIGHT - 1, ElevatorLayout.CENTRE_Z));
        helper.assertTrue(helper.getLevel().getBlockState(rod).equals(SpaceElevatorPartBlock.of(PartLook.ROD)), "the mast tops it, 32 high");
        helper.assertTrue(elevator.phase() == ElevatorPhases.LAST && elevator.acceptsModules(), "finished: the Noyau port would open");
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.COMPLETE, "nothing left to build");
        helper.assertTrue(PlacedElevators.get(helper.getLevel().getServer()).phaseOf(team) == ElevatorPhases.LAST, "the record follows");
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aPhaseWaitsWhileABlockStandsInItsWay(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        BlockPos wall = world(helper, elevator, new BlockPos(-ElevatorLayout.HALF_WIDTH, 1, 4));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.COBBLESTONE.defaultBlockState());
        stock(elevator, ElevatorPhases.FOUNDATION);

        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BLOCKED, "the cobblestone is in the way");
        helper.assertTrue(elevator.phase() == ElevatorPhases.KIT, "nothing built");
        helper.assertTrue(elevator.countItems(Items.STONE_BRICKS) == 192, "nothing consumed");
        helper.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        helper.assertTrue(elevator.buildNextPhase(player) == SpaceElevatorBlockEntity.BuildStatus.BUILT, "builds once cleared");
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void partsCannotBeMinedWhileTheControllerStands(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos floor = world(helper, elevator, new BlockPos(2, 0, 3));

        float progress = helper.getLevel().getBlockState(floor).getDestroyProgress(player, helper.getLevel(), floor);

        helper.assertTrue(progress == 0.0F, "a part is unbreakable while its controller stands, got " + progress);
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void takingTheControllerDownRefundsThePaidPhases(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        BlockPos floor = world(helper, elevator, new BlockPos(2, 0, 3));

        helper.getLevel().destroyBlock(helper.absolutePos(CONTROLLER), true);

        helper.assertTrue(helper.getLevel().getBlockState(floor).isAir(), "the foundation comes down");
        helper.assertTrue(!PlacedElevators.get(helper.getLevel().getServer()).has(team), "the team has no Elevator any more");
        AABB around = new AABB(helper.absolutePos(CONTROLLER)).inflate(4);
        helper.assertTrue(dropped(helper, around, Items.STONE_BRICKS) == 192, "the bricks come back, got " + dropped(helper, around, Items.STONE_BRICKS));
        helper.assertTrue(dropped(helper, around, Items.IRON_BLOCK) == 8, "the iron blocks come back");
        helper.assertTrue(dropped(helper, around, ModBlocks.SPACE_ELEVATOR.get().asItem()) == 1, "and the kit");
        helper.succeed();
    }

    private static int dropped(GameTestHelper helper, AABB box, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, box).stream()
                .filter(entity -> entity.getItem().is(item)).mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    // ---- deliveries (G2) -------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 200)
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

    @GameTest(template = PLATFORM)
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
}
