package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.create.KineticInputPortBlock;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.MachineWork;
import fr.thegostsniperfr.arffornia.multiblock.Materials;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What the sheet of a machine counts and offers, from the shipped plans. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class MachineSheetGameTests {
    private static final String PLATFORM = "platform";
    /** The player's choice is kept for the whole session, so the test that changes it runs alone. */
    private static final String CHOICE_BATCH = "machine_sheet_choice";
    private static final String BATCH = "machine_sheet";

    private MachineSheetGameTests() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, path);
    }

    private static MachineSheet sheet(GameTestHelper helper, Block controller) {
        return MachineSheet.of(MultiblockDefinitions.forTrigger(helper.getLevel(), controller).orElseThrow());
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void smelterSheetNeedsItsWholePlan(GameTestHelper helper) {
        Map<Block, Integer> needs = sheet(helper, ModBlocks.SMELTER_CONTROLLER.get()).needs(0);

        Map<Block, Integer> expected = Map.of(ModBlocks.SMELTER_CONTROLLER.get(), 1, Blocks.BRICKS, 15, ModBlocks.MACHINE_CASING.get(), 7, ModBlocks.FIREBOX.get(), 1,
                ModBlocks.ITEM_INPUT_PORT.get(), 1, ModBlocks.ITEM_OUTPUT_PORT.get(), 1, Blocks.MAGMA_BLOCK, 1);
        helper.assertTrue(needs.equals(expected), "Expected " + expected + ", got " + needs);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void layersOfASheetAddUpToTheWhole(GameTestHelper helper) {
        for (MultiblockDefinition definition : MultiblockDefinitions.server()) {
            MachineSheet sheet = MachineSheet.of(definition);
            Map<Block, Integer> sum = new HashMap<>();
            for (int layer = 1; layer <= sheet.plan().height(); layer++) {
                sheet.needs(layer).forEach((block, count) -> sum.merge(block, count, Integer::sum));
            }

            helper.assertTrue(sum.equals(sheet.needs(0)), "Expected " + sheet.needs(0) + " over the layers, got " + sum);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void anOptionalPortIsAnExtraAndNotAChoice(GameTestHelper helper) {
        MachineSheet sheet = sheet(helper, ModBlocks.SMELTER_CONTROLLER.get());

        helper.assertTrue(sheet.extras().equals(List.of(ModBlocks.FLUID_OUTPUT_PORT.get())) && sheet.options(Blocks.BRICKS).isEmpty(),
                "Expected the fluid output port as an extra and no choice for bricks, got " + sheet.extras() + " and " + sheet.options(Blocks.BRICKS));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void smelterMaterialsAreThoseOfItsRecipes(GameTestHelper helper) {
        assertMaterials(helper, ModBlocks.SMELTER_CONTROLLER.get(), Map.of(), Map.of(Items.BRICK, 108, Items.IRON_INGOT, 15, Items.STONE, 12, Items.MAGMA_CREAM, 4,
                Items.BLAST_FURNACE, 1, Items.FURNACE, 1, Items.REDSTONE, 1, Items.HOPPER, 1, Items.DROPPER, 1));
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void assemblerMaterialsAreThoseOfItsRecipes(GameTestHelper helper) {
        assertMaterials(helper, ModBlocks.ASSEMBLER_CONTROLLER.get(), Map.of(), Map.of(Items.IRON_INGOT, 37, Items.STONE, 32, Items.COPPER_INGOT, 2, Items.PISTON, 1,
                Items.CRAFTING_TABLE, 1, Items.HOPPER, 1, Items.DROPPER, 1, Items.BUCKET, 1, Items.REDSTONE_BLOCK, 1));
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void materialsLeaveOutTheBlocksThePlayerHas(GameTestHelper helper) {
        assertMaterials(helper, ModBlocks.SMELTER_CONTROLLER.get(), Map.of(ModBlocks.SMELTER_CONTROLLER.get().asItem(), 1, Items.BRICKS, 20, ModBlocks.MACHINE_CASING.get().asItem(), 9,
                Items.MAGMA_BLOCK, 1), Map.of(Items.IRON_INGOT, 3, Items.FURNACE, 1, Items.HOPPER, 1, Items.DROPPER, 1));
    }

    private static void assertMaterials(GameTestHelper helper, Block controller, Map<Item, Integer> stock, Map<Item, Integer> expected) {
        MachineSheet sheet = sheet(helper, controller);
        ServerLevel level = helper.getLevel();

        Map<Item, Integer> needed = Materials.of(sheet, sheet.needs(0), item -> stock.getOrDefault(item, 0),
                block -> Materials.recipe(level.getRecipeManager(), level.registryAccess(), block), level.registryAccess());

        helper.assertTrue(needed.equals(expected), "Expected " + expected + ", got " + needed);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = CHOICE_BATCH)
    public static void whatIsLeftToPlaceFollowsTheChosenDrive(GameTestHelper helper) {
        Block energy = ModBlocks.ENERGY_INPUT_PORT.get();
        Block firebox = ModBlocks.FIREBOX.get();
        MachineSheet sheet = sheet(helper, ModBlocks.ASSEMBLER_CONTROLLER.get());

        sheet.choose(firebox);
        Map<Block, Integer> left = sheet.chosen(Map.of(energy, 1, ModBlocks.MACHINE_CASING.get(), 3));
        sheet.choose(energy);

        helper.assertTrue(left.equals(Map.of(firebox, 1, ModBlocks.MACHINE_CASING.get(), 3)), "Expected a firebox and 3 casings, got " + left);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = CHOICE_BATCH)
    public static void aChosenDriveReplacesTheOtherAndStillForms(GameTestHelper helper) {
        Block energy = ModBlocks.ENERGY_INPUT_PORT.get();
        Block firebox = ModBlocks.FIREBOX.get();
        MachineSheet before = sheet(helper, ModBlocks.ASSEMBLER_CONTROLLER.get());

        before.choose(firebox);
        MachineSheet after = sheet(helper, ModBlocks.ASSEMBLER_CONTROLLER.get());
        before.choose(energy);

        helper.assertTrue(before.options(energy).contains(firebox) && after.options(firebox).contains(energy), "Either drive must offer the other");
        helper.assertTrue(after.drive().equals(Optional.of(firebox)) && !after.needs(0).containsKey(energy) && after.needs(0).get(firebox) == 1,
                "Expected one firebox instead of the energy port, got " + after.needs(0));
        helper.assertTrue(after.plan().forms(), "The plan with the chosen drive must form");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = CHOICE_BATCH)
    public static void aChosenKineticPortLooksWhereTheFireboxDid(GameTestHelper helper) {
        Block firebox = ModBlocks.FIREBOX.get();
        MachineSheet before = sheet(helper, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPlacement asked = before.plan().blocks().stream().filter(block -> block.state().is(firebox)).findFirst().orElseThrow();
        Block kinetic = before.options(firebox).stream().filter(block -> block instanceof KineticInputPortBlock).findFirst().orElseThrow();

        before.choose(kinetic);
        MachineSheet after = sheet(helper, ModBlocks.SMELTER_CONTROLLER.get());
        before.choose(firebox);

        BlockPlacement placed = after.plan().blocks().stream().filter(block -> block.state().is(kinetic)).findFirst().orElseThrow();
        helper.assertTrue(placed.pos().equals(asked.pos()) && KineticInputPortBlock.front(placed.state()) == asked.state().getValue(PortBlock.FACING)
                && after.drive().equals(Optional.of(kinetic)), "Expected the kinetic port to replace " + asked + ", got " + placed);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = CHOICE_BATCH)
    public static void onlyAnEnergyPortAsksThePlayerForFe(GameTestHelper helper) {
        Block energy = ModBlocks.ENERGY_INPUT_PORT.get();
        MachineSheet assembler = sheet(helper, ModBlocks.ASSEMBLER_CONTROLLER.get());

        boolean withPort = assembler.takesEnergy();
        assembler.choose(ModBlocks.FIREBOX.get());
        boolean withFirebox = sheet(helper, ModBlocks.ASSEMBLER_CONTROLLER.get()).takesEnergy();
        assembler.choose(energy);

        helper.assertTrue(withPort && !withFirebox, "Expected FE with the port only, got " + withPort + " and " + withFirebox);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theSmelterRunsOnCoalAndTheAssemblerOnEitherDrive(GameTestHelper helper) {
        Block firebox = ModBlocks.FIREBOX.get();
        Block energy = ModBlocks.ENERGY_INPUT_PORT.get();

        List<Block> smelter = sheet(helper, ModBlocks.SMELTER_CONTROLLER.get()).options(firebox);
        List<Block> assembler = sheet(helper, ModBlocks.ASSEMBLER_CONTROLLER.get()).options(energy);

        helper.assertTrue(!smelter.contains(energy) && assembler.containsAll(List.of(energy, firebox)), "Got " + smelter + " and " + assembler);
        helper.succeed();
    }

    private static Set<String> useful(GameTestHelper helper, RecipeManager recipes) {
        return MachineWork.useful(List.copyOf(MultiblockDefinitions.server()), recipes, helper.getLevel().registryAccess()).stream().map(machine -> machine.id().getPath())
                .collect(Collectors.toSet());
    }

    private static RecipeManager pack(GameTestHelper helper, Stream<RecipeHolder<?>> recipes) {
        RecipeManager manager = new RecipeManager(helper.getLevel().registryAccess());
        manager.replaceRecipes(recipes.toList());
        return manager;
    }

    private static Stream<RecipeHolder<?>> shipped(GameTestHelper helper) {
        // other tests add recipes of their own while these run
        return helper.getLevel().getRecipeManager().getRecipes().stream().filter(holder -> !holder.id().getPath().startsWith("test/"));
    }

    private static MachineRecipe turningDirtInto(String machine, ItemLike product) {
        return new MachineRecipe(id(machine), Optional.empty(), List.of(SizedIngredient.of(Items.DIRT, 1)), List.of(new ItemStack(product)), 0, 20);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theShippedRecipesOfferOnlyMachinesWithSomethingToDo(GameTestHelper helper) {
        Set<String> useful = useful(helper, pack(helper, shipped(helper)));

        // the Alloy Furnace has work only where another mod brings tin and zinc
        Set<String> always = useful.stream().filter(machine -> !machine.equals("alloy_furnace")).collect(Collectors.toSet());
        helper.assertTrue(always.equals(Set.of("smelter", "assembler", "settling_tank")), "Got " + useful);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aMachineIsOfferedAsSoonAsAPackGivesItARecipe(GameTestHelper helper) {
        AcceleratorRecipe ring = new AcceleratorRecipe(Optional.empty(), List.of(SizedIngredient.of(Items.DIRT, 1)), Optional.empty(), id("spectrometer"), 1, 0,
                List.of(new ItemStack(Items.DIAMOND)));
        Set<String> before = useful(helper, pack(helper, shipped(helper)));

        Set<String> added = useful(helper, pack(helper, Stream.concat(shipped(helper), Stream.of(new RecipeHolder<>(id("test_kiln"), turningDirtInto("tunnel_kiln", Items.BRICK)),
                new RecipeHolder<>(id("test_ring"), ring)))));
        added.removeAll(before);

        helper.assertTrue(added.equals(Set.of("tunnel_kiln", "spectrometer", "particle_injector")), "Got " + added);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aMachineIsNotOfferedInAPackWithoutItsControllerRecipe(GameTestHelper helper) {
        Item controller = ModBlocks.SMELTER_CONTROLLER.get().asItem();
        Set<String> gone = useful(helper, pack(helper, shipped(helper)));

        gone.removeAll(useful(helper, pack(helper, shipped(helper)
                .filter(holder -> !(holder.value() instanceof CraftingRecipe crafted && crafted.getResultItem(helper.getLevel().registryAccess()).is(controller))))));

        helper.assertTrue(gone.equals(Set.of("smelter")), "Expected only the Smelter to go, got " + gone);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aControllerMadeByAMachineCounts(GameTestHelper helper) {
        Set<String> useful = useful(helper, pack(helper, Stream.of(new RecipeHolder<>(id("test_controller"), turningDirtInto("assembler", ModBlocks.SETTLING_TANK_CONTROLLER.get())))));

        helper.assertTrue(useful.equals(Set.of("settling_tank")), "Got " + useful);
        helper.succeed();
    }

    private static List<Item> firstProducts(GameTestHelper helper, RecipeManager recipes, Block controller) {
        return MachineWork.first(recipes, sheet(helper, controller).plan().definition()).stream().flatMap(recipe -> recipe.results().stream()).map(ItemStack::getItem).toList();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aRecipeWithAnEmptyTagIsNotTheFirstToTry(GameTestHelper helper) {
        MachineRecipe unfilled = new MachineRecipe(id("smelter"), Optional.empty(), List.of(SizedIngredient.of(TagKey.create(Registries.ITEM, id("test/unfilled")), 1)),
                List.of(new ItemStack(Items.DIAMOND)), 0, 20);

        List<Item> products = firstProducts(helper, pack(helper, Stream.of(new RecipeHolder<>(id("test_unfilled"), unfilled))), ModBlocks.SMELTER_CONTROLLER.get());

        helper.assertTrue(products.isEmpty(), "Got " + products);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theFirstRecipeOfAMachineTakesOnlyVanillaItems(GameTestHelper helper) {
        RecipeManager recipes = pack(helper, shipped(helper));
        Item plate = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("create:iron_sheet")).orElse(ModItems.WAXED_WIRE.get());

        List<Item> smelted = firstProducts(helper, recipes, ModBlocks.SMELTER_CONTROLLER.get());
        List<Item> assembled = firstProducts(helper, recipes, ModBlocks.ASSEMBLER_CONTROLLER.get());

        helper.assertTrue(smelted.equals(List.of(ModItems.BLISTER_STEEL_INGOT.get())) && assembled.equals(List.of(plate)), "Got " + smelted + " and " + assembled);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aMachineWithoutARecipeHasNoWork(GameTestHelper helper) {
        RecipeManager none = pack(helper, Stream.empty());

        Set<String> working = MultiblockDefinitions.server().stream().filter(machine -> MachineWork.hasWork(none, machine)).map(machine -> machine.id().getPath()).collect(Collectors.toSet());
        boolean smelts = MachineWork.hasWork(helper.getLevel().getRecipeManager(), sheet(helper, ModBlocks.SMELTER_CONTROLLER.get()).plan().definition());

        helper.assertTrue(working.equals(Set.of("settling_tank")) && smelts && firstProducts(helper, none, ModBlocks.SMELTER_CONTROLLER.get()).isEmpty(),
                "Expected work for the Settling Tank alone without recipes, and for the Smelter with them; got " + working + " and " + smelts);
        helper.succeed();
    }
}
