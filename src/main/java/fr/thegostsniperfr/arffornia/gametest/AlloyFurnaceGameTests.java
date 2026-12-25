package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.alloy.AlloyFurnaceBlockEntity;
import fr.thegostsniperfr.arffornia.machine.smelter.SmelterControllerBlock;
import fr.thegostsniperfr.arffornia.multiblock.LinkedUnitsShape;
import fr.thegostsniperfr.arffornia.multiblock.LinkedUnitsShape.Problem;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The Alloy Furnace (spec 022) at its three sizes: a crucible in the middle of a 13x5x13 platform, with Smelter kilns
 * west and east (two kilns), south (third kiln) and north (fourth kiln), each joined to it by one Molten Channel. Kilns are built from the
 * Smelter's blocks, unformed, their controller facing the channel.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AlloyFurnaceGameTests {
    private static final String PLATFORM = "platform_wide";

    private static final String[][] KILN = {
            {"CCC", "CCC", "CCC"},
            {"BKB", "O#I", "BEB"},
            {"BBB", "BBB", "BBB"},
    };
    private static final BlockPos CRUCIBLE = new BlockPos(6, 2, 6);

    /** One kiln: the channel joining it, its centre and how it is turned so its controller faces the channel. */
    private record Kiln(BlockPos channel, BlockPos centre, Rotation rotation) {
        BlockPos at(BlockPos relativeToCentre) {
            return centre.offset(StructureTemplate.transform(relativeToCentre, Mirror.NONE, rotation, BlockPos.ZERO));
        }

        BlockPos inputPort() {
            return at(new BlockPos(1, 0, 0));
        }

        BlockPos outputPort() {
            return at(new BlockPos(-1, 0, 0));
        }

        BlockPos energyPort() {
            return at(new BlockPos(0, 0, 1));
        }

        BlockPos brick() {
            return at(new BlockPos(1, 1, 1));
        }
    }

    private static final Kiln WEST = new Kiln(new BlockPos(5, 2, 6), new BlockPos(3, 2, 6), Rotation.CLOCKWISE_90);
    private static final Kiln EAST = new Kiln(new BlockPos(7, 2, 6), new BlockPos(9, 2, 6), Rotation.COUNTERCLOCKWISE_90);
    private static final Kiln SOUTH = new Kiln(new BlockPos(6, 2, 7), new BlockPos(6, 2, 9), Rotation.NONE);
    private static final Kiln NORTH = new Kiln(new BlockPos(6, 2, 5), new BlockPos(6, 2, 3), Rotation.CLOCKWISE_180);

    private AlloyFurnaceGameTests() {
    }

    private static Block blockOf(char key) {
        return switch (key) {
            case 'C' -> ModBlocks.MACHINE_CASING.get();
            case 'B' -> Blocks.BRICKS;
            case '#' -> Blocks.MAGMA_BLOCK;
            case 'K' -> ModBlocks.SMELTER_CONTROLLER.get();
            case 'I' -> ModBlocks.ITEM_INPUT_PORT.get();
            case 'O' -> ModBlocks.ITEM_OUTPUT_PORT.get();
            case 'E' -> ModBlocks.ENERGY_INPUT_PORT.get();
            default -> throw new IllegalArgumentException("unknown key " + key);
        };
    }

    /** Builds the crucible and the kilns with their channels; returns every block placed, by relative position. */
    private static Map<BlockPos, Block> build(GameTestHelper helper, Kiln... kilns) {
        Map<BlockPos, Block> built = new HashMap<>();
        helper.setBlock(CRUCIBLE, ModBlocks.ALLOY_CRUCIBLE.get());
        built.put(CRUCIBLE, ModBlocks.ALLOY_CRUCIBLE.get());
        for (Kiln kiln : kilns) {
            helper.setBlock(kiln.channel(), ModBlocks.MOLTEN_CHANNEL.get());
            built.put(kiln.channel(), ModBlocks.MOLTEN_CHANNEL.get());
            for (int y = 0; y < KILN.length; y++) {
                for (int z = 0; z < KILN[y].length; z++) {
                    for (int x = 0; x < KILN[y][z].length(); x++) {
                        BlockPos pos = kiln.at(new BlockPos(x - 1, y - 1, z - 1));
                        Block block = blockOf(KILN[y][z].charAt(x));
                        helper.setBlock(pos, block);
                        built.put(pos, block);
                    }
                }
            }
        }
        return built;
    }

    private static FakePlayer player(GameTestHelper helper, int id) {
        ProgressionBackends.fake().createProgression(id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, false));
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "alloy" + id));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    private static Multiblocks.Result wrench(GameTestHelper helper, int id) {
        return Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(CRUCIBLE), player(helper, id)).orElseThrow();
    }

    private static AlloyFurnaceBlockEntity formed(GameTestHelper helper, Kiln... kilns) {
        build(helper, kilns);
        Multiblocks.Result result = wrench(helper, GameTestIds.next());
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Alloy Furnace should form, got " + result);
        return (AlloyFurnaceBlockEntity) helper.getBlockEntity(CRUCIBLE);
    }

    private static LinkedUnitsShape shape(GameTestHelper helper) {
        MultiblockDefinition definition = MultiblockDefinitions.forTrigger(helper.getLevel(), ModBlocks.ALLOY_CRUCIBLE.get()).orElseThrow();
        return (LinkedUnitsShape) definition.shape();
    }

    private static void assertProblem(GameTestHelper helper, Problem.Kind expected) {
        LinkedUnitsShape.Evaluation result = shape(helper).evaluate(helper.getLevel(), helper.absolutePos(CRUCIBLE));
        helper.assertTrue(result.formation().isEmpty(), "The Alloy Furnace must not form");
        helper.assertTrue(result.problem().map(Problem::kind).equals(Optional.of(expected)), "Expected " + expected + ", got " + result.problem());
    }

    /** A test-only recipe making one gold block, so it collides with no other suite's. */
    private static void registerRecipe(GameTestHelper helper, int id, int ticks, SizedIngredient... ingredients) {
        ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/alloy_" + id);
        MachineRecipe recipe = new MachineRecipe(MachineTypes.ALLOY_FURNACE.id(), Optional.empty(), List.of(ingredients),
                List.of(new ItemStack(Items.GOLD_BLOCK)), 600, ticks);
        RecipeManager manager = helper.getLevel().getServer().getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> holder.id().equals(recipeId));
        recipes.add(new RecipeHolder<>(recipeId, recipe));
        manager.replaceRecipes(recipes);
    }

    /** Three of {@code metal} and one gold ingot: a two-metal alloy. */
    private static void registerTwoMetalRecipe(GameTestHelper helper, int id, Item metal, int ticks) {
        registerRecipe(helper, id, ticks, SizedIngredient.of(metal, 3), SizedIngredient.of(Items.GOLD_INGOT, 1));
    }

    /** Feeds the furnace the way a factory would: one metal per kiln through its input port, power through a port. */
    private static void feed(GameTestHelper helper, Item metal, Kiln metalKiln, Kiln goldKiln) {
        feed(helper, metalKiln, new ItemStack(metal, 3));
        feed(helper, goldKiln, new ItemStack(Items.GOLD_INGOT, 1));
        power(helper, metalKiln);
    }

    private static void feed(GameTestHelper helper, Kiln kiln, ItemStack stack) {
        IItemHandler input = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(kiln.inputPort()), Direction.UP);
        helper.assertTrue(input != null, "Every kiln's input port should reach the furnace");
        helper.assertTrue(insertAnywhere(input, stack).isEmpty(), "The kiln should take " + stack);
    }

    private static void power(GameTestHelper helper, Kiln kiln) {
        IEnergyStorage energy = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, helper.absolutePos(kiln.energyPort()), Direction.UP);
        helper.assertTrue(energy != null, "Every kiln's energy port should reach the furnace");
        energy.receiveEnergy(4_000, false);
    }

    private static ItemStack insertAnywhere(IItemHandler handler, ItemStack stack) {
        ItemStack rest = stack;
        for (int slot = 0; slot < handler.getSlots() && !rest.isEmpty(); slot++) {
            rest = handler.insertItem(slot, rest, false);
        }
        return rest;
    }

    private static ItemStack output(AlloyFurnaceBlockEntity furnace) {
        return furnace.items().getStackInSlot(MachineTypes.ALLOY_FURNACE.layout().outputSlot(0));
    }

    // ---- formation ----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void twoKilnsJoinedByChannelsFormAnAlloyFurnace(GameTestHelper helper) {
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST);

        helper.assertTrue(furnace.units() == 2, "Two kilns expected, got " + furnace.units());
        helper.assertTrue(furnace.parts().size() == 2 * 27 + 2, "Two kilns and two channels expected, got " + furnace.parts().size());
        helper.assertBlockPresent(ModBlocks.MULTIBLOCK_PART.get(), WEST.channel());
        helper.assertBlockPresent(ModBlocks.MULTIBLOCK_PART.get(), EAST.brick());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void threeKilnsFormALargerAlloyFurnace(GameTestHelper helper) {
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST, SOUTH);

        helper.assertTrue(furnace.units() == 3, "Three kilns expected, got " + furnace.units());
        helper.assertTrue(furnace.parts().size() == 3 * 27 + 3, "Three kilns and three channels expected, got " + furnace.parts().size());
        helper.assertBlockPresent(ModBlocks.MULTIBLOCK_PART.get(), SOUTH.brick());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void fourKilnsFormTheLargestAlloyFurnace(GameTestHelper helper) {
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST, SOUTH, NORTH);

        helper.assertTrue(furnace.units() == 4, "Four kilns expected, got " + furnace.units());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void oneKilnIsNotAnAlloyFurnace(GameTestHelper helper) {
        build(helper, WEST);

        assertProblem(helper, Problem.Kind.UNIT_COUNT);
        Multiblocks.Result result = wrench(helper, GameTestIds.next());

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "One kiln must not form, got " + result);
        helper.assertBlockPresent(ModBlocks.ALLOY_CRUCIBLE.get(), CRUCIBLE);
        helper.assertBlockPresent(Blocks.BRICKS, WEST.brick());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void kilnWithAMissingBrickStopsTheFurnaceForming(GameTestHelper helper) {
        build(helper, WEST, EAST, SOUTH);
        helper.setBlock(EAST.brick(), Blocks.AIR);

        assertProblem(helper, Problem.Kind.UNIT_INCOMPLETE);
        helper.assertTrue(shape(helper).missing(helper.getLevel(), helper.absolutePos(CRUCIBLE), Direction.NORTH).size() == 1,
                "The hologram should show the one missing brick");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theAlloyFurnacePlanHasAKilnForEachMetalOfGunmetal(GameTestHelper helper) {
        MultiblockPlan plan = MultiblockPlan.of(MultiblockDefinitions.forTrigger(helper.getLevel(), ModBlocks.ALLOY_CRUCIBLE.get()).orElseThrow());

        helper.assertTrue(plan.counts().get(ModBlocks.SMELTER_CONTROLLER.get()) == 3, "Three kilns expected, got " + plan.counts());
        helper.assertTrue(plan.forms(), "The plan should form as drawn");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void crucibleWithoutChannelsAsksForThem(GameTestHelper helper) {
        helper.setBlock(CRUCIBLE, ModBlocks.ALLOY_CRUCIBLE.get());

        assertProblem(helper, Problem.Kind.NO_LINK);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void channelsMayNotReachASecondCrucible(GameTestHelper helper) {
        build(helper, WEST, EAST);
        helper.setBlock(new BlockPos(6, 2, 8), ModBlocks.MOLTEN_CHANNEL.get());
        helper.setBlock(new BlockPos(6, 2, 7), ModBlocks.MOLTEN_CHANNEL.get());
        helper.setBlock(new BlockPos(6, 2, 9), ModBlocks.ALLOY_CRUCIBLE.get());

        assertProblem(helper, Problem.Kind.SHARED_LINK);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void alloyFurnaceRulesSurviveTheClientPacket(GameTestHelper helper) {
        LinkedUnitsShape loaded = shape(helper);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);

        LinkedUnitsShape.STREAM_CODEC.encode(buf, loaded);
        LinkedUnitsShape decoded = LinkedUnitsShape.STREAM_CODEC.decode(buf);

        helper.assertTrue(decoded.unit().equals(loaded.unit()) && decoded.units().equals(loaded.units())
                        && decoded.links().equals(loaded.links()) && decoded.maxLinks() == loaded.maxLinks()
                        && decoded.unitTrigger() == loaded.unitTrigger(),
                "The client should get the same rules as the server");
        helper.assertTrue(loaded.units().min() == 2 && loaded.units().max() == 4, "The shipped definition allows 2 to 4 kilns");
        helper.succeed();
    }

    // ---- processing ----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void twoKilnFurnaceMakesAnAlloyFromItsPorts(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.COPPER_INGOT, 40);
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST);

        feed(helper, Items.COPPER_INGOT, WEST, EAST);

        helper.succeedWhen(() -> {
            helper.assertTrue(output(furnace).is(Items.GOLD_BLOCK), "The furnace should make the alloy");
            helper.assertTrue(furnace.items().getStackInSlot(0).isEmpty() && furnace.items().getStackInSlot(1).isEmpty()
                    && furnace.items().getStackInSlot(2).isEmpty(), "The metals should be used up");
            IItemHandler out = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(EAST.outputPort()), Direction.UP);
            helper.assertTrue(out != null && out.extractItem(0, 1, true)
                    .is(Items.GOLD_BLOCK), "Any kiln's output port should give the alloy");
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 120)
    public static void twoKilnFurnaceTakesTheRecipeTime(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.EXPOSED_COPPER, 60);
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST);
        feed(helper, Items.EXPOSED_COPPER, WEST, EAST);

        helper.runAfterDelay(50, () -> {
            helper.assertTrue(output(furnace).isEmpty(), "Two kilns must not finish a 60-tick recipe in 50 ticks");
            helper.succeedWhen(() -> helper.assertTrue(output(furnace).is(Items.GOLD_BLOCK), "The craft should finish"));
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 120)
    public static void thirdKilnDoesNotChangeTheCraftTimeOfATwoMetalAlloy(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.WEATHERED_COPPER, 60);
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST, SOUTH);
        feed(helper, Items.WEATHERED_COPPER, WEST, SOUTH);
        feed(helper, WEST, new ItemStack(Items.WEATHERED_COPPER, 3));
        feed(helper, EAST, new ItemStack(Items.GOLD_INGOT, 1));

        helper.runAfterDelay(50, () -> {
            helper.assertTrue(output(furnace).isEmpty(), "Three kilns must not finish a 60-tick recipe in 50 ticks");
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(output(furnace).getCount() == 1, "Three kilns make one two-metal craft at a time, got " + output(furnace));
                helper.succeed();
            });
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 120)
    public static void fourKilnsMakeTwiceTheAlloyInTheSameTime(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.OXIDIZED_COPPER, 60);
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST, SOUTH, NORTH);
        feed(helper, WEST, new ItemStack(Items.OXIDIZED_COPPER, 6));
        feed(helper, EAST, new ItemStack(Items.GOLD_INGOT, 2));
        power(helper, WEST);

        helper.runAfterDelay(50, () -> {
            helper.assertTrue(output(furnace).isEmpty(), "Four kilns must not finish a 60-tick recipe in 50 ticks");
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(output(furnace).getCount() == 2, "Four kilns should make two crafts at once, got " + output(furnace));
                helper.assertTrue(furnace.items().getStackInSlot(0).isEmpty() && furnace.items().getStackInSlot(1).isEmpty()
                        && furnace.items().getStackInSlot(2).isEmpty(), "Both sets of metals should be used up");
                helper.succeed();
            });
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 120)
    public static void fourKilnsWithOneSetOfMetalsStillMakeOneCraft(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.CUT_COPPER, 40);
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST, SOUTH, NORTH);
        feed(helper, Items.CUT_COPPER, WEST, EAST);

        helper.succeedWhen(() -> helper.assertTrue(output(furnace).getCount() == 1, "One set of metals should make one craft"));
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void twoKilnsCannotMakeAThreeMetalAlloy(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, 20, SizedIngredient.of(Items.EXPOSED_CUT_COPPER, 1), SizedIngredient.of(Items.GOLD_INGOT, 1),
                SizedIngredient.of(Items.AMETHYST_SHARD, 1));
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST);
        feed(helper, WEST, new ItemStack(Items.EXPOSED_CUT_COPPER, 1));
        feed(helper, EAST, new ItemStack(Items.GOLD_INGOT, 1));
        feed(helper, WEST, new ItemStack(Items.AMETHYST_SHARD, 1));
        power(helper, WEST);

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(output(furnace).isEmpty(), "Two kilns must not make a three-metal alloy");
            helper.assertTrue(furnace.status() == MachineStatus.TOO_SMALL, "The screen should say the furnace is too small, got " + furnace.status());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void threeKilnsMakeAThreeMetalAlloy(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, 20, SizedIngredient.of(Items.WEATHERED_CUT_COPPER, 1), SizedIngredient.of(Items.GOLD_INGOT, 1),
                SizedIngredient.of(Items.ECHO_SHARD, 1));
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST, SOUTH);
        feed(helper, WEST, new ItemStack(Items.WEATHERED_CUT_COPPER, 1));
        feed(helper, EAST, new ItemStack(Items.GOLD_INGOT, 1));
        feed(helper, SOUTH, new ItemStack(Items.ECHO_SHARD, 1));
        power(helper, WEST);

        helper.succeedWhen(() -> helper.assertTrue(output(furnace).getCount() == 1, "Three kilns should make the three-metal alloy"));
    }

    // ---- looks ---------------------------------------------------------------------------------------------------

    private static boolean isLit(AlloyFurnaceBlockEntity furnace) {
        return furnace.lookOf(ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState()).getValue(SmelterControllerBlock.LIT);
    }

    private static boolean moves(AlloyFurnaceBlockEntity furnace, PortBlock port) {
        return furnace.lookOf(port.defaultBlockState()).getValue(PortBlock.WORKING);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void aColdFurnaceShowsItsControllersUnlitAndAWorkingOneLit(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.OXIDIZED_CUT_COPPER, 400);
        AlloyFurnaceBlockEntity furnace = formed(helper, WEST, EAST);

        helper.runAfterDelay(5, () -> {
            helper.assertFalse(isLit(furnace), "A cold furnace should show no flame in its controllers");
            feed(helper, Items.OXIDIZED_CUT_COPPER, WEST, EAST);
            helper.succeedWhen(() -> helper.assertTrue(isLit(furnace), "A working furnace should show the flame"));
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void aFireboxStaysDarkWhileTheFurnaceRunsOnElectricity(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.WAXED_CUT_COPPER, 400);
        build(helper, WEST, EAST);
        helper.setBlock(EAST.energyPort(), ModBlocks.FIREBOX.get());
        helper.assertTrue(wrench(helper, GameTestIds.next()) == Multiblocks.Result.FORMED, "A furnace with one firebox should form");
        AlloyFurnaceBlockEntity furnace = (AlloyFurnaceBlockEntity) helper.getBlockEntity(CRUCIBLE);

        feed(helper, Items.WAXED_CUT_COPPER, WEST, EAST);

        helper.succeedWhen(() -> {
            helper.assertTrue(moves(furnace, ModBlocks.ITEM_INPUT_PORT.get()), "The input port should move while the furnace works");
            helper.assertFalse(moves(furnace, ModBlocks.FIREBOX.get()), "An empty firebox should show no fire");
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void aFireboxBurnsWhileItsFuelDoes(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerTwoMetalRecipe(helper, id, Items.WAXED_EXPOSED_COPPER, 20);
        build(helper, WEST, EAST);
        helper.setBlock(WEST.energyPort(), ModBlocks.FIREBOX.get());
        helper.setBlock(EAST.energyPort(), ModBlocks.FIREBOX.get());
        helper.assertTrue(wrench(helper, GameTestIds.next()) == Multiblocks.Result.FORMED, "A furnace with fireboxes should form");
        AlloyFurnaceBlockEntity furnace = (AlloyFurnaceBlockEntity) helper.getBlockEntity(CRUCIBLE);
        furnace.fuel().insertItem(0, new ItemStack(Items.COAL), false);
        feed(helper, WEST, new ItemStack(Items.WAXED_EXPOSED_COPPER, 3));
        feed(helper, EAST, new ItemStack(Items.GOLD_INGOT, 1));

        helper.runAfterDelay(70, () -> {
            helper.assertFalse(moves(furnace, ModBlocks.ITEM_INPUT_PORT.get()), "The craft is over: the input port should stand still");
            helper.assertTrue(moves(furnace, ModBlocks.FIREBOX.get()), "The coal still burns: the firebox should show it");
            helper.succeed();
        });
    }

    // ---- disassembly ---------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void breakingAChannelRestoresEveryOtherBlock(GameTestHelper helper) {
        Map<BlockPos, Block> built = build(helper, WEST, EAST);
        wrench(helper, GameTestIds.next());

        helper.destroyBlock(WEST.channel());

        helper.assertBlockPresent(Blocks.AIR, WEST.channel());
        built.forEach((pos, block) -> {
            if (!pos.equals(WEST.channel())) {
                helper.assertBlockPresent(block, pos);
            }
        });
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void breakingAKilnOfTheLargeFurnaceRestoresItAndDropsTheContents(GameTestHelper helper) {
        Map<BlockPos, Block> built = build(helper, WEST, EAST, SOUTH);
        wrench(helper, GameTestIds.next());
        AlloyFurnaceBlockEntity furnace = (AlloyFurnaceBlockEntity) helper.getBlockEntity(CRUCIBLE);
        furnace.items().setStackInSlot(0, new ItemStack(Items.COPPER_INGOT, 5));

        helper.destroyBlock(SOUTH.brick());

        built.forEach((pos, block) -> {
            if (!pos.equals(SOUTH.brick())) {
                helper.assertBlockPresent(block, pos);
            }
        });
        helper.assertItemEntityPresent(Items.COPPER_INGOT, CRUCIBLE, 2.0);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aControllerSavedBeforeItHadALitStateStillPlays(GameTestHelper helper) {
        CompoundTag saved = NbtUtils.writeBlockState(ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState());
        saved.getCompound("Properties").remove("lit");

        BlockState loaded = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), saved);

        helper.assertTrue(loaded.getValue(SmelterControllerBlock.LIT), "It loads as " + loaded);
        helper.succeed();
    }
}
