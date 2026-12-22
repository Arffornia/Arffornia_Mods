package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.create.CreateTestSupport;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PlanGrid;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The front of a port is only its look: worlds saved before it existed load whole, and a structure takes any front. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class PortFrontGameTests {
    private static final String PLATFORM = "platform";
    private static final String BATCH = "port_front";

    private PortFrontGameTests() {
    }

    /** Reads a block state the way a saved chunk does: a property it does not name takes the block's default. */
    private static BlockState load(Block block, String... property) {
        CompoundTag saved = new CompoundTag();
        saved.putString("Name", BuiltInRegistries.BLOCK.getKey(block).toString());
        if (property.length > 0) {
            CompoundTag properties = new CompoundTag();
            properties.putString(property[0], property[1]);
            saved.put("Properties", properties);
        }
        return BlockState.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void portSavedWithoutAFrontLoadsAsTheSamePort(GameTestHelper helper) {
        for (PortKind kind : PortKind.values()) {
            BlockState loaded = load(PortBlock.of(kind));

            helper.assertTrue(loaded.is(PortBlock.of(kind)) && loaded.getValue(PortBlock.FACING) == Direction.NORTH, kind + " loaded as " + loaded);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kineticPortSavedWithoutAFrontKeepsItsShaftAxis(GameTestHelper helper) {
        Block port = CreateTestSupport.kineticPort();
        for (Direction.Axis axis : Direction.Axis.values()) {
            BlockState loaded = load(port, "axis", axis.getSerializedName());

            helper.assertTrue(loaded.is(port) && CreateTestSupport.shaftAxis(loaded) == axis, "axis " + axis + " loaded as " + loaded);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void structuresFormWithPortsTurnedAnyWay(GameTestHelper helper) {
        for (MultiblockDefinition definition : MultiblockDefinitions.server()) {
            MultiblockPlan plan = MultiblockPlan.of(definition);
            for (Direction front : Direction.values()) {
                List<BlockPlacement> turned = plan.blocks().stream().map(block -> block.state().getBlock() instanceof PortBlock
                        ? new BlockPlacement(block.pos(), block.state().setValue(PortBlock.FACING, front)) : block).toList();

                helper.assertTrue(definition.shape().match(new PlanGrid(turned), plan.trigger()).isPresent(),
                        definition.id() + " should form with its ports turned " + front);
            }
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void plansTurnTheirPortsOutwards(GameTestHelper helper) {
        for (MultiblockDefinition definition : MultiblockDefinitions.server()) {
            MultiblockPlan plan = MultiblockPlan.of(definition);
            Set<BlockPos> taken = plan.blocks().stream().map(BlockPlacement::pos).collect(Collectors.toSet());

            List<BlockPlacement> hidden = plan.blocks().stream().filter(block -> block.state().getBlock() instanceof PortBlock
                    && IntStream.rangeClosed(1, 32).anyMatch(step -> taken.contains(block.pos().relative(block.state().getValue(PortBlock.FACING), step)))).toList();

            helper.assertTrue(hidden.isEmpty(), definition.id() + " hides the front of " + hidden);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void portFacesThePlayerWhoPlacesIt(GameTestHelper helper) {
        assertFront(helper, ModBlocks.ITEM_INPUT_PORT.get(), 0, 0, Direction.NORTH);
        assertFront(helper, ModBlocks.ITEM_INPUT_PORT.get(), 90, 0, Direction.EAST);
        assertFront(helper, ModBlocks.ITEM_INPUT_PORT.get(), 0, 80, Direction.UP);
        assertFront(helper, CreateTestSupport.kineticPort(), 0, 0, Direction.NORTH);
        assertFront(helper, CreateTestSupport.kineticPort(), 90, 0, Direction.EAST);
        assertFront(helper, CreateTestSupport.kineticPort(), 180, 0, Direction.SOUTH);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void portPlacedInAWallFromAnAngleOpensOutOfTheWall(GameTestHelper helper) {
        Block casing = ModBlocks.MACHINE_CASING.get();
        helper.setBlock(new BlockPos(1, 3, 2), casing);
        helper.setBlock(new BlockPos(3, 3, 2), casing);
        helper.setBlock(new BlockPos(2, 4, 2), casing);

        assertFront(helper, ModBlocks.ITEM_OUTPUT_PORT.get(), 60, 30, Direction.NORTH);
        assertFront(helper, ModBlocks.ITEM_OUTPUT_PORT.get(), -60, 30, Direction.NORTH);
        helper.succeed();
    }

    private static void assertFront(GameTestHelper helper, Block block, float yaw, float pitch, Direction expected) {
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        BlockPos pos = helper.absolutePos(new BlockPos(2, 3, 2));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, pitch);
        player.setYHeadRot(yaw);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);

        BlockState placed = block.getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(block), hit));

        helper.assertTrue(frontOf(placed) == expected, "yaw " + yaw + " pitch " + pitch + " should give " + expected + ", got " + placed);
    }

    private static Direction frontOf(BlockState state) {
        return state.hasProperty(PortBlock.FACING) ? state.getValue(PortBlock.FACING) : CreateTestSupport.kineticFront(state);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kineticPortFrontFollowsRotationMirrorAndWrench(GameTestHelper helper) {
        BlockState north = CreateTestSupport.kineticPort(Direction.NORTH);

        assertFront(helper, north.rotate(Rotation.CLOCKWISE_90), Direction.EAST);
        assertFront(helper, north.mirror(Mirror.LEFT_RIGHT), Direction.SOUTH);
        assertFront(helper, CreateTestSupport.wrenched(north, Direction.UP), Direction.EAST);
        assertFront(helper, CreateTestSupport.wrenched(north, Direction.NORTH), Direction.SOUTH);
        helper.succeed();
    }

    private static void assertFront(GameTestHelper helper, BlockState state, Direction expected) {
        helper.assertTrue(frontOf(state) == expected, "Expected front " + expected + ", got " + state);
    }

    /** Their shape is short in front for the light alone; a lever, a repeater or a villager still meets a full block. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void blocksWithAMechanismInFrontBehaveAsFullBlocks(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        for (Block block : List.of(ModBlocks.ITEM_INPUT_PORT.get(), ModBlocks.FIREBOX.get(), ModBlocks.SMELTER_CONTROLLER.get(),
                ModBlocks.ASSEMBLER_CONTROLLER.get(), CreateTestSupport.kineticPort())) {
            helper.setBlock(pos, block);
            BlockState state = helper.getBlockState(pos);

            for (Direction side : Direction.values()) {
                helper.assertTrue(state.isFaceSturdy(helper.getLevel(), helper.absolutePos(pos), side), state + " should carry a torch on its " + side + " side");
            }
            helper.assertTrue(state.isRedstoneConductor(helper.getLevel(), helper.absolutePos(pos)), state + " should conduct redstone");
            helper.assertTrue(state.isSuffocating(helper.getLevel(), helper.absolutePos(pos)) && state.isViewBlocking(helper.getLevel(), helper.absolutePos(pos)),
                    state + " should not let a player see through it from inside");
            helper.assertFalse(state.isPathfindable(PathComputationType.LAND), state + " should not look like a way through");
        }
        helper.succeed();
    }
}
