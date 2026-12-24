package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.multiblock.ChestMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What the guide counts in chests: only what a menu showed the player, and only while the chest stands as they saw it. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ChestMemoryGameTests {
    private static final String PLATFORM = "platform";
    private static final BlockPos CHEST = new BlockPos(2, 2, 2);
    private static final int BRICKS = 40;
    private static final int SINGLE = 27;

    private ChestMemoryGameTests() {
    }

    private static List<ItemStack> contents(int slots) {
        List<ItemStack> contents = new ArrayList<>(Collections.nCopies(slots, ItemStack.EMPTY));
        contents.set(3, new ItemStack(Items.BRICKS, 30));
        contents.set(slots - 1, new ItemStack(Items.BRICKS, BRICKS - 30));
        return contents;
    }

    private static int bricks(GameTestHelper helper, ChestMemory memory, double away) {
        return memory.count(helper.getLevel(), Vec3.atCenterOf(helper.absolutePos(CHEST)).add(0, away, 0), Items.BRICKS);
    }

    private static ChestMemory seen(GameTestHelper helper, Block block) {
        helper.setBlock(CHEST, block);
        ChestMemory memory = new ChestMemory();
        memory.remember(helper.getLevel(), helper.absolutePos(CHEST), contents(SINGLE));
        return memory;
    }

    private static void assertCount(GameTestHelper helper, int expected, int counted, String why) {
        helper.assertTrue(counted == expected, why + ": expected " + expected + ", got " + counted);
    }

    private static void placeDouble(GameTestHelper helper) {
        var left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockPos other = CHEST.relative(ChestBlock.getConnectedDirection(left));
        ServerLevel level = helper.getLevel();
        level.setBlock(helper.absolutePos(CHEST), left, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(helper.absolutePos(other), left.setValue(ChestBlock.TYPE, ChestType.RIGHT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    @GameTest(template = PLATFORM)
    public static void countsWhatAnOpenedChestBarrelOrShulkerBoxShowed(GameTestHelper helper) {
        for (Block block : List.of(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL, Blocks.SHULKER_BOX)) {
            assertCount(helper, BRICKS, bricks(helper, seen(helper, block), 1), block.toString());
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aChestThePlayerNeverOpenedCountsForNothing(GameTestHelper helper) {
        helper.setBlock(CHEST, Blocks.BARREL);
        ((net.minecraft.world.Container) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST))).setItem(0, new ItemStack(Items.BRICKS, BRICKS));

        assertCount(helper, 0, bricks(helper, new ChestMemory(), 1), "A barrel nobody opened");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aChestTooFarAwayIsNotCounted(GameTestHelper helper) {
        ChestMemory memory = seen(helper, Blocks.BARREL);

        assertCount(helper, 0, bricks(helper, memory, ChestMemory.REACH + 1), "Out of reach");
        assertCount(helper, BRICKS, bricks(helper, memory, ChestMemory.REACH - 1), "Back in reach");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aBrokenChestIsForgottenEvenWhenAnotherTakesItsPlace(GameTestHelper helper) {
        ChestMemory memory = seen(helper, Blocks.BARREL);

        helper.setBlock(CHEST, Blocks.AIR);
        assertCount(helper, 0, bricks(helper, memory, 1), "Broken");
        helper.setBlock(CHEST, Blocks.BARREL);
        assertCount(helper, 0, bricks(helper, memory, 1), "A new barrel there");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void bothHalvesOfADoubleChestCountOnce(GameTestHelper helper) {
        placeDouble(helper);
        ChestMemory memory = new ChestMemory();
        BlockPos pos = helper.absolutePos(CHEST);
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(helper.getLevel().getBlockState(pos)));

        memory.remember(helper.getLevel(), pos, contents(2 * SINGLE));
        memory.remember(helper.getLevel(), other, contents(2 * SINGLE));

        assertCount(helper, BRICKS, bricks(helper, memory, 1), "Opened by either half");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aDoubleChestCutInTwoIsForgotten(GameTestHelper helper) {
        placeDouble(helper);
        ChestMemory memory = new ChestMemory();
        BlockPos pos = helper.absolutePos(CHEST);
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(helper.getLevel().getBlockState(pos)));
        memory.remember(helper.getLevel(), pos, contents(2 * SINGLE));

        helper.getLevel().setBlockAndUpdate(other, Blocks.AIR.defaultBlockState());

        assertCount(helper, 0, bricks(helper, memory, 1), "One half broken");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aMenuThatIsNotTheChestsIsRefused(GameTestHelper helper) {
        ChestMemory memory = new ChestMemory();
        BlockPos pos = helper.absolutePos(CHEST);

        helper.setBlock(CHEST, Blocks.BARREL);
        boolean isBigMenuKept = memory.remember(helper.getLevel(), pos, contents(2 * SINGLE));
        helper.setBlock(CHEST, Blocks.ENDER_CHEST);
        boolean isEnderChestKept = memory.remember(helper.getLevel(), pos, contents(SINGLE));
        helper.setBlock(CHEST, Blocks.CRAFTING_TABLE);
        boolean isTableKept = memory.remember(helper.getLevel(), pos, contents(SINGLE));

        helper.assertFalse(isBigMenuKept || isEnderChestKept || isTableKept, "Only a chest, a barrel or a shulker box of its own size may be kept");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherDimensionForgetsEverything(GameTestHelper helper) {
        ChestMemory memory = seen(helper, Blocks.BARREL);
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);

        assertCount(helper, 0, memory.count(nether, Vec3.atCenterOf(helper.absolutePos(CHEST)), Items.BRICKS), "In the Nether");
        assertCount(helper, 0, bricks(helper, memory, 1), "Back home");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anOldMemoryIsDropped(GameTestHelper helper) {
        helper.setBlock(CHEST, Blocks.BARREL);
        ChestMemory memory = new ChestMemory();
        memory.remember(helper.getLevel(), helper.absolutePos(CHEST), contents(SINGLE));
        long now = helper.getLevel().getGameTime();

        assertCount(helper, BRICKS, memory.count(helper.getLevel(), now + ChestMemory.KEPT_TICKS, Vec3.atCenterOf(helper.absolutePos(CHEST)), Items.BRICKS), "At the limit");
        assertCount(helper, 0, memory.count(helper.getLevel(), now + ChestMemory.KEPT_TICKS + 1, Vec3.atCenterOf(helper.absolutePos(CHEST)), Items.BRICKS), "Past it");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aClockTurnedBackForgetsNothing(GameTestHelper helper) {
        ChestMemory memory = seen(helper, Blocks.BARREL);
        long before = helper.getLevel().getGameTime() - 5;

        assertCount(helper, BRICKS, memory.count(helper.getLevel(), before, Vec3.atCenterOf(helper.absolutePos(CHEST)), Items.BRICKS), "A slow server corrects the clock");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void keepsNoMoreThanItsLimitOfChests(GameTestHelper helper) {
        ChestMemory memory = new ChestMemory();
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(0, 2, 0));
        List<BlockPos> column = java.util.stream.IntStream.rangeClosed(0, ChestMemory.MAX_CHESTS).mapToObj(i -> base.offset(i % 5, i / 25, i / 5 % 5)).toList();

        for (BlockPos pos : column) {
            level.setBlock(pos, Blocks.BARREL.defaultBlockState(), Block.UPDATE_CLIENTS);
            List<ItemStack> contents = contents(SINGLE);
            contents.set(0, new ItemStack(pos.equals(column.getFirst()) ? Items.APPLE : pos.equals(column.getLast()) ? Items.BREAD : Items.STICK));
            memory.remember(level, pos, contents);
        }
        int counted = memory.count(level, Vec3.atCenterOf(base), Items.BRICKS);
        int first = memory.count(level, Vec3.atCenterOf(base), Items.APPLE);
        int last = memory.count(level, Vec3.atCenterOf(base), Items.BREAD);
        column.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));

        assertCount(helper, ChestMemory.MAX_CHESTS * BRICKS, counted, "All but one");
        assertCount(helper, 0, first, "The oldest goes first");
        assertCount(helper, 1, last, "The newest stays");
        helper.succeed();
    }
}
