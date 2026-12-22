package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.create.CreateCompat;
import fr.thegostsniperfr.arffornia.compat.create.KineticInputPortBlock;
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

    /** Reads a block state the way a saved chunk does; fails on anything the game would log or replace. */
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

            helper.assertTrue(loaded == PortBlock.of(kind).defaultBlockState(), kind + " loaded as " + loaded);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kineticPortSavedWithoutAFrontKeepsItsShaftAxis(GameTestHelper helper) {
        KineticInputPortBlock port = CreateCompat.KINETIC_INPUT_PORT.get();
        for (Direction.Axis axis : Direction.Axis.values()) {
            BlockState loaded = load(port, "axis", axis.getSerializedName());

            helper.assertTrue(loaded.is(port) && port.getRotationAxis(loaded) == axis, "axis " + axis + " loaded as " + loaded);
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
        assertFront(helper, CreateCompat.KINETIC_INPUT_PORT.get(), 0, 0, Direction.NORTH);
        assertFront(helper, CreateCompat.KINETIC_INPUT_PORT.get(), 90, 0, Direction.EAST);
        assertFront(helper, CreateCompat.KINETIC_INPUT_PORT.get(), 180, 0, Direction.SOUTH);
        helper.succeed();
    }

    private static void assertFront(GameTestHelper helper, Block block, float yaw, float pitch, Direction expected) {
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        BlockPos pos = helper.absolutePos(new BlockPos(2, 3, 2));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, pitch);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);

        BlockState placed = block.getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(block), hit));

        helper.assertTrue(frontOf(placed) == expected, "yaw " + yaw + " pitch " + pitch + " should give " + expected + ", got " + placed);
    }

    private static Direction frontOf(BlockState state) {
        return state.getBlock() instanceof KineticInputPortBlock ? KineticInputPortBlock.front(state) : state.getValue(PortBlock.FACING);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void kineticPortFrontFollowsRotationMirrorAndWrench(GameTestHelper helper) {
        KineticInputPortBlock port = CreateCompat.KINETIC_INPUT_PORT.get();
        BlockState north = KineticInputPortBlock.withFront(port.defaultBlockState(), Direction.NORTH);

        assertFront(helper, port.rotate(north, Rotation.CLOCKWISE_90), Direction.EAST);
        assertFront(helper, port.mirror(north, Mirror.LEFT_RIGHT), Direction.SOUTH);
        assertFront(helper, port.getRotatedBlockState(north, Direction.UP), Direction.EAST);
        assertFront(helper, port.getRotatedBlockState(north, Direction.NORTH), Direction.SOUTH);
        helper.succeed();
    }

    private static void assertFront(GameTestHelper helper, BlockState state, Direction expected) {
        helper.assertTrue(KineticInputPortBlock.front(state) == expected, "Expected front " + expected + ", got " + state);
    }
}
