package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.create.CreateTestSupport;
import fr.thegostsniperfr.arffornia.compat.mekanism.MekanismTestSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The numbers and sides the guide's page "First electricity" and the item tips give for other mods' machines. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class FirstPowerGameTests {
    private static final String PLATFORM = "platform";
    private static final BlockPos GENERATOR = new BlockPos(2, 3, 2);
    /** One pass of an infuser, 10,000 J, and what it draws in a tick, 50 J, at Mekanism's 2.5 J for 1 FE. */
    private static final int FE_PER_PASS = 4_000;
    private static final int FE_PER_TICK = 20;

    private FirstPowerGameTests() {
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException(id + " should be registered by the pack mods"));
    }

    /** The block sunk in stone, its front to the north. */
    private static void bury(GameTestHelper helper, String id) {
        BlockPos.betweenClosed(GENERATOR.offset(-1, -2, -1), GENERATOR.offset(1, 1, 1)).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        helper.setBlock(GENERATOR, block(id).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        // a Mekanism machine gets the sides it works from out of the item it is placed with
        helper.getBlockEntity(GENERATOR).applyComponentsFromItemStack(new ItemStack(block(id)));
    }

    private static IEnergyStorage energy(GameTestHelper helper, Direction side) {
        return helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, helper.absolutePos(GENERATOR), side);
    }

    private static Set<Direction> powerSides(GameTestHelper helper) {
        Set<Direction> sides = EnumSet.noneOf(Direction.class);
        for (Direction side : Direction.values()) {
            if (energy(helper, side) != null) {
                sides.add(side);
            }
        }
        return sides;
    }

    @GameTest(template = PLATFORM)
    public static void aHeatGeneratorGivesPowerByItsFrontOnly(GameTestHelper helper) {
        bury(helper, "mekanismgenerators:heat_generator");

        Set<Direction> sides = powerSides(helper);

        helper.assertTrue(sides.equals(Set.of(Direction.NORTH)), "power leaves by " + sides);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void lavaUnderStoneOnFourSidesOfAHeatGeneratorRunsAnInfuser(GameTestHelper helper) {
        bury(helper, "mekanismgenerators:heat_generator");
        List<Direction> lava = List.of(Direction.DOWN, Direction.WEST, Direction.EAST, Direction.SOUTH);
        lava.forEach(side -> helper.setBlock(GENERATOR.relative(side), Blocks.LAVA));

        helper.runAfterDelay(100, () -> {
            int warm = energy(helper, Direction.NORTH).getEnergyStored();
            helper.runAfterDelay(100, () -> {
                int made = energy(helper, Direction.NORTH).getEnergyStored() - warm;
                helper.assertTrue(made >= 100 * FE_PER_TICK, "100 ticks gave " + made + " FE");
                lava.forEach(side -> helper.assertBlockPresent(Blocks.LAVA, GENERATOR.relative(side)));
                helper.succeed();
            });
        });
    }

    private static void placeStone(GameTestHelper helper, BlockPos against, Direction side) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stone = new ItemStack(Items.COBBLESTONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, stone);
        BlockPos pos = helper.absolutePos(against);
        stone.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false)));
    }

    /** A click goes through lava to the block behind it, so a stone aimed at the lava lands in it. */
    @GameTest(template = PLATFORM)
    public static void aStoneCoversTheLavaBesideAGeneratorOnlyWhenPlacedAgainstTheStoneOnTop(GameTestHelper helper) {
        bury(helper, "mekanismgenerators:heat_generator");
        List.of(GENERATOR.west(), GENERATOR.east()).forEach(hole -> {
            helper.setBlock(hole, Blocks.LAVA);
            helper.setBlock(hole.above(), Blocks.AIR);
        });

        placeStone(helper, GENERATOR.above(), Direction.WEST);
        placeStone(helper, GENERATOR.east().below(), Direction.UP);

        helper.assertBlockPresent(Blocks.COBBLESTONE, GENERATOR.west().above());
        helper.assertBlockPresent(Blocks.LAVA, GENERATOR.west());
        helper.assertBlockPresent(Blocks.COBBLESTONE, GENERATOR.east());
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void eightCoalInAHeatGeneratorDoNotPayForOnePassOfAnInfuser(GameTestHelper helper) {
        bury(helper, "mekanismgenerators:heat_generator");
        var fuel = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(GENERATOR), Direction.UP);
        ItemStack rest = fuel.insertItem(0, new ItemStack(Items.COAL, 8), false);

        helper.runAfterDelay(300, () -> {
            int made = energy(helper, Direction.NORTH).getEnergyStored();
            helper.assertTrue(rest.isEmpty() && fuel.getStackInSlot(0).isEmpty(), "the coal should be burnt, left " + fuel.getStackInSlot(0));
            helper.assertTrue(made > 0 && made < FE_PER_PASS, "8 coal gave " + made + " FE");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void theMachinesOfTheSecondAndThirdEveningTakePowerWhereTheGuideSays(GameTestHelper helper) {
        for (String id : List.of("mekanism:metallurgic_infuser", "mekanism:enrichment_chamber")) {
            bury(helper, id);
            helper.assertTrue(powerSides(helper).equals(EnumSet.allOf(Direction.class)), id + " takes power by " + powerSides(helper));
        }
        helper.setBlock(GENERATOR, block("ae2:energy_acceptor"));
        helper.assertTrue(powerSides(helper).equals(EnumSet.allOf(Direction.class)), "the energy acceptor takes power by " + powerSides(helper));
        helper.setBlock(GENERATOR, block("ae2:inscriber").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));

        Set<Direction> inscriber = powerSides(helper);

        helper.assertTrue(inscriber.equals(EnumSet.complementOf(EnumSet.of(Direction.NORTH))), "the inscriber takes power by " + inscriber);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anInfuserWithCarbonLeftSaysWhyItRefusesRedstoneAndNothingOfTheRest(GameTestHelper helper) {
        List<String> redstone = refusedByACarbonInfuser(helper, Items.REDSTONE);
        List<String> charcoal = refusedByACarbonInfuser(helper, Items.CHARCOAL);
        List<String> iron = refusedByACarbonInfuser(helper, Items.IRON_INGOT);

        helper.assertTrue(redstone.equals(List.of("tooltip.arffornia.infuser.leftover", "tooltip.arffornia.infuser.dump", "tooltip.arffornia.infuser.energy")), "redstone: " + redstone);
        helper.assertTrue(charcoal.isEmpty() && iron.isEmpty(), "charcoal: " + charcoal + ", iron: " + iron);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void charcoalRefusedByARedstoneInfuserIsNotSaidToMakeEnergy(GameTestHelper helper) {
        List<String> charcoal = MekanismTestSupport.refusedByARedstoneInfuser(helper.getLevel(), helper.absolutePos(GENERATOR), new ItemStack(Items.CHARCOAL));

        helper.assertTrue(charcoal.equals(List.of("tooltip.arffornia.infuser.leftover", "tooltip.arffornia.infuser.dump")), "charcoal: " + charcoal);
        helper.succeed();
    }

    private static List<String> refusedByACarbonInfuser(GameTestHelper helper, Item item) {
        return MekanismTestSupport.refusedByACarbonInfuser(helper.getLevel(), helper.absolutePos(GENERATOR), new ItemStack(item));
    }

    private static int inBasin(GameTestHelper helper, Item item) {
        var basin = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(GENERATOR), Direction.UP);
        int count = 0;
        for (int slot = 0; slot < basin.getSlots(); slot++) {
            count += basin.getStackInSlot(slot).is(item) ? basin.getStackInSlot(slot).getCount() : 0;
        }
        return count;
    }

    @GameTest(template = PLATFORM)
    public static void aBasinTakesWhatIsThrownInAndWhatAHopperGives(GameTestHelper helper) {
        helper.setBlock(GENERATOR, block("create:basin"));
        helper.setBlock(GENERATOR.west(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        helper.<HopperBlockEntity>getBlockEntity(GENERATOR.west()).setItem(0, new ItemStack(Items.COPPER_INGOT, 2));

        helper.spawnItem(Items.IRON_INGOT, GENERATOR.above());

        helper.succeedWhen(() -> {
            helper.assertTrue(inBasin(helper, Items.IRON_INGOT) == 1, "the thrown ingot should be in the basin");
            helper.assertTrue(inBasin(helper, Items.COPPER_INGOT) == 2, "the hopper should empty into the basin, got " + inBasin(helper, Items.COPPER_INGOT));
        });
    }

    @GameTest(template = PLATFORM)
    public static void aBasinTakesNothingFromAClick(GameTestHelper helper) {
        helper.setBlock(GENERATOR, block("create:basin"));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 4));

        helper.useBlock(GENERATOR, player);

        helper.assertTrue(inBasin(helper, Items.IRON_INGOT) == 0 && player.getMainHandItem().getCount() == 4, "a click should leave the items in hand");
        helper.succeed();
    }

    /** The mixer needs 32 RPM, the rest turns at the wheel's own 8. */
    @GameTest(template = PLATFORM)
    public static void aWaterWheelTurnsCrushingWheelsAloneButNotOnTopOfAMixerAndAPress(GameTestHelper helper) {
        double given = CreateTestSupport.capacity(block("create:water_wheel"), 8);
        double pair = 2 * CreateTestSupport.impact(block("create:crushing_wheel"), 8);
        double mixerAndPress = CreateTestSupport.impact(block("create:mechanical_mixer"), 32) + CreateTestSupport.impact(block("create:mechanical_press"), 8);

        helper.assertTrue(pair <= given && mixerAndPress <= given && pair + mixerAndPress > given,
                "a water wheel gives " + given + ", the pair asks " + pair + ", the mixer and the press " + mixerAndPress);
        helper.succeed();
    }

    private static long asks(GameTestHelper helper, String recipe, Item item) {
        return helper.getLevel().getRecipeManager().byKey(ResourceLocation.parse(recipe)).orElseThrow(() -> new IllegalStateException(recipe + " should be loaded"))
                .value().getIngredients().stream().filter(asked -> asked.test(new ItemStack(item))).count();
    }

    @GameTest(template = PLATFORM)
    public static void fluixTakesTheThreeItemsItsTipNames(GameTestHelper helper) {
        String recipe = "ae2:transform/fluix_crystals";
        Item charged = BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:charged_certus_quartz_crystal"));

        long asked = asks(helper, recipe, charged) + asks(helper, recipe, Items.REDSTONE) + asks(helper, recipe, Items.QUARTZ);

        helper.assertTrue(asked == 3, "fluix asks for " + asked + " of the three items");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aTerminalTakesQuartzAndTwoGlowstoneDustFromTheNether(GameTestHelper helper) {
        long quartz = asks(helper, "ae2:materials/annihilationcore", Items.QUARTZ);
        long glowstone = asks(helper, "ae2:network/parts/panels_semi_dark_monitor", Items.GLOWSTONE_DUST);

        helper.assertTrue(quartz == 1 && glowstone == 2, "the terminal asks for " + quartz + " quartz and " + glowstone + " glowstone dust");
        helper.succeed();
    }
}
