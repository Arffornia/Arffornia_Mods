package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.CuboidShape;
import fr.thegostsniperfr.arffornia.multiblock.CuboidShape.Problem;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The Settling Tank (spec 022) through its shipped definition: a hollow box of tank casing on a 12x11x12 platform, its
 * low corner at (1, 1, 1), the controller in the middle of the north face, a fluid input at the back, a fluid output on
 * the west side and the slag port on the east side.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SettlingTankGameTests {
    private static final String PLATFORM = "platform_tank";
    private static final int BUCKET = 1000;

    private SettlingTankGameTests() {
    }

    /** Where the blocks of a {@code width x height x depth} tank go. */
    record Tank(int width, int height, int depth) {
        BlockPos low() {
            return new BlockPos(1, 1, 1);
        }

        BlockPos high() {
            return new BlockPos(width, height, depth);
        }

        BlockPos controller() {
            return new BlockPos(1 + width / 2, 1 + height / 2, 1);
        }

        BlockPos fluidInput() {
            return new BlockPos(1 + width / 2, 1 + height / 2, depth);
        }

        BlockPos fluidOutput() {
            return new BlockPos(1, 1 + height / 2, 1 + depth / 2);
        }

        BlockPos slagPort() {
            return new BlockPos(width, 1 + height / 2, 1 + depth / 2);
        }

        /** A casing block in the middle of the top face. */
        BlockPos topFace() {
            return new BlockPos(1 + width / 2, height, 1 + depth / 2);
        }

        BlockPos topEdge() {
            return new BlockPos(1 + width / 2, height, 1);
        }

        int interior() {
            return (width - 2) * (height - 2) * (depth - 2);
        }
    }

    private static final Tank SMALLEST = new Tank(3, 3, 3);

    private static void build(GameTestHelper helper, Tank tank, Map<BlockPos, Block> overrides) {
        BlockPos low = tank.low();
        BlockPos high = tank.high();
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            boolean shell = pos.getX() == low.getX() || pos.getX() == high.getX() || pos.getY() == low.getY() || pos.getY() == high.getY()
                    || pos.getZ() == low.getZ() || pos.getZ() == high.getZ();
            helper.setBlock(pos, shell ? ModBlocks.SETTLING_TANK_CASING.get() : Blocks.AIR);
        }
        Map<BlockPos, Block> blocks = new HashMap<>(Map.of(
                tank.controller(), ModBlocks.SETTLING_TANK_CONTROLLER.get(),
                tank.fluidInput(), ModBlocks.FLUID_INPUT_PORT.get(),
                tank.fluidOutput(), ModBlocks.FLUID_OUTPUT_PORT.get(),
                tank.slagPort(), ModBlocks.ITEM_OUTPUT_PORT.get()));
        blocks.putAll(overrides);
        blocks.forEach(helper::setBlock);
    }

    static FakePlayer player(GameTestHelper helper, int id) {
        ProgressionBackends.fake().createProgression(id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, false));
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tank" + id));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    private static Multiblocks.Result wrench(GameTestHelper helper, Tank tank) {
        return Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(tank.controller()), player(helper, GameTestIds.next())).orElseThrow();
    }

    static SettlingTankBlockEntity formed(GameTestHelper helper, Tank tank, Map<BlockPos, Block> overrides) {
        return formedBy(helper, tank, overrides, player(helper, GameTestIds.next()));
    }

    static SettlingTankBlockEntity formedBy(GameTestHelper helper, Tank tank, Map<BlockPos, Block> overrides, FakePlayer player) {
        build(helper, tank, overrides);
        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(tank.controller()), player).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The " + tank + " should form, got " + result);
        return (SettlingTankBlockEntity) helper.getBlockEntity(tank.controller());
    }

    /** 9x9x9, 386 blocks; {@code platform_tank} has the room. */
    static SettlingTankBlockEntity largest(GameTestHelper helper) {
        return formed(helper, new Tank(9, 9, 9));
    }

    static SettlingTankBlockEntity formed(GameTestHelper helper, Tank tank) {
        return formed(helper, tank, Map.of());
    }

    private static CuboidShape shape(GameTestHelper helper) {
        return (CuboidShape) MultiblockDefinitions.forTrigger(helper.getLevel(), ModBlocks.SETTLING_TANK_CONTROLLER.get()).orElseThrow().shape();
    }

    private static void assertProblem(GameTestHelper helper, Tank tank, Problem.Kind expected) {
        CuboidShape.Evaluation result = shape(helper).evaluate(helper.getLevel(), helper.absolutePos(tank.controller()));
        helper.assertTrue(result.formation().isEmpty(), "The tank must not form");
        helper.assertTrue(result.problem().map(Problem::kind).equals(Optional.of(expected)), "Expected " + expected + ", got " + result.problem());
    }

    private static IFluidHandler fluids(GameTestHelper helper, BlockPos port) {
        IFluidHandler handler = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(port), Direction.UP);
        helper.assertTrue(handler != null, "The fluid port at " + port + " should reach the tank");
        return handler;
    }

    private static IItemHandler items(GameTestHelper helper, BlockPos port) {
        IItemHandler handler = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(port), Direction.UP);
        helper.assertTrue(handler != null, "The slag port at " + port + " should reach the tank");
        return handler;
    }

    private static int lava(GameTestHelper helper, Tank tank, int buckets) {
        return fluids(helper, tank.fluidInput()).fill(new FluidStack(Fluids.LAVA, buckets * BUCKET), FluidAction.EXECUTE);
    }

    @GameTest(template = PLATFORM)
    public static void smallestTankHoldsSixteenBuckets(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper, SMALLEST);

        int filled = lava(helper, SMALLEST, 40);

        helper.assertTrue(tank.tank().getCapacity() == 16 * BUCKET, "One block of interior holds 16 buckets, got " + tank.tank().getCapacity());
        helper.assertTrue(filled == 16 * BUCKET, "The input port should stop at the capacity, filled " + filled);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void capacityFollowsTheInteriorVolume(GameTestHelper helper) {
        Tank tank = new Tank(5, 4, 6);

        SettlingTankBlockEntity formed = formed(helper, tank);

        int expected = tank.interior() * SettlingTankBlockEntity.MB_PER_BLOCK;
        helper.assertTrue(formed.tank().getCapacity() == expected, "A 5x4x6 tank has 24 blocks inside, " + expected + " mB, got " + formed.tank().getCapacity());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tankAtTheCapFormsWithItsFullCapacity(GameTestHelper helper) {
        Tank tank = new Tank(9, 9, 9);

        SettlingTankBlockEntity formed = formed(helper, tank);

        helper.assertTrue(formed.tank().getCapacity() == 343 * SettlingTankBlockEntity.MB_PER_BLOCK,
                "A 9x9x9 tank holds 343 blocks of fluid, got " + formed.tank().getCapacity());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tankPastTheCapIsRefused(GameTestHelper helper) {
        Tank tank = new Tank(10, 9, 9);
        build(helper, tank, Map.of());

        Multiblocks.Result result = wrench(helper, tank);

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "A 10 wide tank must not form, got " + result);
        assertProblem(helper, tank, Problem.Kind.TOO_LARGE);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void definitionAboveTheCodeCapIsRejected(GameTestHelper helper) {
        CuboidShape shipped = shape(helper);
        CuboidShape raised = new CuboidShape(shipped.frame(), shipped.windows(), shipped.interior(), shipped.min(),
                new CuboidShape.Size(9, 10, 9), shipped.ports());

        boolean rejected;
        try {
            ModBlocks.SETTLING_TANK.get().checkShape(raised);
            rejected = false;
        } catch (IllegalArgumentException e) {
            rejected = true;
        }

        helper.assertTrue(rejected, "A data file may not raise the tank past 9x9x9");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void shippedDefinitionIsWithinTheCodeCapAndSurvivesTheClientPacket(GameTestHelper helper) {
        CuboidShape shipped = shape(helper);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);

        ModBlocks.SETTLING_TANK.get().checkShape(shipped);
        CuboidShape.STREAM_CODEC.encode(buf, shipped);

        helper.assertTrue(CuboidShape.STREAM_CODEC.decode(buf).equals(shipped) && shipped.windows().contains(Blocks.GLASS),
                "The shipped rules, glass windows included, should reach the client unchanged");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void glassInsideAFaceFormsAWindow(GameTestHelper helper) {
        Tank tank = new Tank(5, 5, 5);

        SettlingTankBlockEntity formed = formed(helper, tank, Map.of(tank.topFace(), Blocks.GLASS, new BlockPos(2, 2, 1), Blocks.TINTED_GLASS));

        helper.assertTrue(formed.tank().getCapacity() == 27 * SettlingTankBlockEntity.MB_PER_BLOCK, "Windows keep the capacity, got " + formed.tank().getCapacity());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void glassOnAnEdgeIsRefused(GameTestHelper helper) {
        Tank tank = new Tank(5, 5, 5);
        build(helper, tank, Map.of(tank.topEdge(), Blocks.GLASS));

        assertProblem(helper, tank, Problem.Kind.INCOMPLETE);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tankWithoutAFluidOutputIsRefused(GameTestHelper helper) {
        build(helper, SMALLEST, Map.of(SMALLEST.fluidOutput(), ModBlocks.SETTLING_TANK_CASING.get()));

        assertProblem(helper, SMALLEST, Problem.Kind.PORT_COUNT);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void inputPortFillsButNeverDrains(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper, SMALLEST);
        IFluidHandler input = fluids(helper, SMALLEST.fluidInput());
        input.fill(new FluidStack(Fluids.WATER, 4 * BUCKET), FluidAction.EXECUTE);

        FluidStack drained = input.drain(BUCKET, FluidAction.EXECUTE);

        helper.assertTrue(drained.isEmpty() && tank.tank().getFluidAmount() == 4 * BUCKET, "The input port must not drain, got " + drained.getAmount());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void outputPortDrainsButNeverFills(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper, SMALLEST);
        fluids(helper, SMALLEST.fluidInput()).fill(new FluidStack(Fluids.WATER, 4 * BUCKET), FluidAction.EXECUTE);
        IFluidHandler output = fluids(helper, SMALLEST.fluidOutput());

        int filled = output.fill(new FluidStack(Fluids.WATER, BUCKET), FluidAction.EXECUTE);
        FluidStack drained = output.drain(3 * BUCKET, FluidAction.EXECUTE);

        helper.assertTrue(filled == 0, "The output port must not fill, filled " + filled);
        helper.assertTrue(drained.getAmount() == 3 * BUCKET && tank.tank().getFluidAmount() == BUCKET,
                "The output port should drain 3 buckets, drained " + drained.getAmount() + ", left " + tank.tank().getFluidAmount());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tankHoldsOneFluidAtATime(GameTestHelper helper) {
        formed(helper, SMALLEST);
        lava(helper, SMALLEST, 1);

        int water = fluids(helper, SMALLEST.fluidInput()).fill(new FluidStack(Fluids.WATER, BUCKET), FluidAction.EXECUTE);

        helper.assertTrue(water == 0, "Water must not mix with the lava, filled " + water);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = SettlingTankBlockEntity.SETTLE_TICKS + 100)
    public static void lavaSettlesSlagIntoTheSlagPort(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper, SMALLEST);
        lava(helper, SMALLEST, 16);

        helper.runAfterDelay(SettlingTankBlockEntity.SETTLE_TICKS + 5, () -> {
            ItemStack slag = items(helper, SMALLEST.slagPort()).getStackInSlot(0);
            helper.assertTrue(slag.is(ModItems.SLAG.get()) && slag.getCount() == 1, "One slag after one cycle, got " + slag);
            helper.assertTrue(tank.tank().getFluidAmount() == 16 * BUCKET - SettlingTankBlockEntity.LAVA_PER_SLAG,
                    "Settling takes its lava, left " + tank.tank().getFluidAmount());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = SettlingTankBlockEntity.SETTLE_TICKS + 100)
    public static void bigTankSettlesAtMostFourSlagPerCycle(GameTestHelper helper) {
        Tank big = new Tank(5, 5, 5);
        formed(helper, big);
        lava(helper, big, 27 * 16);

        helper.runAfterDelay(SettlingTankBlockEntity.SETTLE_TICKS + 5, () -> {
            ItemStack slag = items(helper, big.slagPort()).getStackInSlot(0);
            helper.assertTrue(slag.getCount() == SettlingTankBlockEntity.MAX_SLAG_PER_SETTLE,
                    "A full 5x5x5 tank is past the slag cap: 4 per cycle, got " + slag.getCount());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void slagPerCycleFlattensBeforeTheCap(GameTestHelper helper) {
        int[] lava = {249, 250, 16_000, 16_001, 48_000, 48_001, 5_488_000};
        int[] expected = {0, 1, 1, 2, 3, 4, 4};

        for (int i = 0; i < lava.length; i++) {
            int slag = SettlingTankBlockEntity.slagPerSettle(lava[i]);
            helper.assertTrue(slag == expected[i], lava[i] + " mB of lava should settle " + expected[i] + " slag, got " + slag);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = SettlingTankBlockEntity.SETTLE_TICKS + 100)
    public static void waterNeverSettles(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper, SMALLEST);
        fluids(helper, SMALLEST.fluidInput()).fill(new FluidStack(Fluids.WATER, 16 * BUCKET), FluidAction.EXECUTE);

        helper.runAfterDelay(SettlingTankBlockEntity.SETTLE_TICKS + 5, () -> {
            helper.assertTrue(items(helper, SMALLEST.slagPort()).getStackInSlot(0).isEmpty() && tank.tank().getFluidAmount() == 16 * BUCKET,
                    "Water must stay as it is");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void fluidSurvivesSavingAndLoading(GameTestHelper helper) {
        SettlingTankBlockEntity tank = formed(helper, SMALLEST);
        lava(helper, SMALLEST, 5);
        CompoundTag saved = tank.saveWithoutMetadata(helper.getLevel().registryAccess());

        SettlingTankBlockEntity loaded = new SettlingTankBlockEntity(tank.getBlockPos(), tank.getBlockState());
        loaded.loadWithComponents(saved, helper.getLevel().registryAccess());

        helper.assertTrue(loaded.tank().getCapacity() == 16 * BUCKET && loaded.tank().getFluid().is(Fluids.LAVA)
                && loaded.tank().getFluidAmount() == 5 * BUCKET, "The tank should load with 5 buckets of lava out of 16, got " + loaded.tank().getFluid().getAmount());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void breakingACasingRestoresTheTank(GameTestHelper helper) {
        formed(helper, SMALLEST);
        lava(helper, SMALLEST, 5);

        helper.destroyBlock(new BlockPos(3, 3, 3));

        helper.assertBlockPresent(ModBlocks.SETTLING_TANK_CONTROLLER.get(), SMALLEST.controller());
        helper.assertBlockPresent(ModBlocks.FLUID_INPUT_PORT.get(), SMALLEST.fluidInput());
        helper.assertBlockPresent(ModBlocks.SETTLING_TANK_CASING.get(), new BlockPos(1, 1, 1));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(2, 2, 2));
        helper.succeed();
    }
}
