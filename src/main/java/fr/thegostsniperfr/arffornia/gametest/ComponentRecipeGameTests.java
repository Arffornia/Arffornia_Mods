package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Crafts the hand-made Arffornia components on a crafting grid from the real items of the pack mods (the Assembler
 * ones are in {@link AssemblerGameTests}), which the GameTest
 * server loads from {@code run/gametest/mods} (build.gradle {@code gameTestPackMods}). The machine routes of spec 026 are
 * checked on the loaded recipe: Arffornia has no compile dependency on Create, Mekanism or AE2, so the two
 * Mekanism and AE2 accessors are reached by reflection.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ComponentRecipeGameTests {
    private static final String PLATFORM = "platform";

    @GameTest(template = PLATFORM)
    public static void driveCoreCraftsFromAndesiteAlloyAndAnIronSheet(GameTestHelper helper) {
        crafts(helper, "drive_core", "create:andesite_alloy", "create:andesite_alloy", "create:iron_sheet");
    }

    @GameTest(template = PLATFORM)
    public static void driveCoreAcceptsAnyIronPlate(GameTestHelper helper) {
        crafts(helper, "drive_core", "create:andesite_alloy", "create:andesite_alloy", "immersiveengineering:plate_iron");
    }

    @GameTest(template = PLATFORM)
    public static void osmiumLatticeCraftsFromMekanismOsmium(GameTestHelper helper) {
        crafts(helper, "osmium_lattice", "mekanism:ingot_osmium", "mekanism:ingot_osmium", "minecraft:redstone", "create:iron_sheet");
    }

    @GameTest(template = PLATFORM)
    public static void chargedLensCraftsFromCertusQuartz(GameTestHelper helper) {
        crafts(helper, "charged_lens", "ae2:certus_quartz_crystal", "minecraft:redstone", "minecraft:glass", "minecraft:glass");
    }

    @GameTest(template = PLATFORM)
    public static void chargedLensCraftsFromAProsperityShard(GameTestHelper helper) {
        crafts(helper, "charged_lens", "mysticalagriculture:prosperity_shard", "minecraft:redstone", "minecraft:glass", "minecraft:glass");
    }

    @GameTest(template = PLATFORM)
    public static void seedCoreCraftsFromTheStageOneComponents(GameTestHelper helper) {
        crafts(helper, "seed_core", "arffornia:drive_core", "arffornia:drive_core", "arffornia:osmium_lattice",
                "arffornia:osmium_lattice", "arffornia:charged_lens");
    }

    @GameTest(template = PLATFORM)
    public static void relayCoreCraftsFromTheStageTwoComponentsAndCrushedOsmium(GameTestHelper helper) {
        crafts(helper, "relay_core", "arffornia:polymer_plate", "arffornia:polymer_plate", "arffornia:energy_lattice",
                "arffornia:energy_lattice", "arffornia:machine_core_pack", "arffornia:machine_core_pack", "arffornia:growth_matrix",
                "create:crushed_raw_osmium");
    }

    @GameTest(template = PLATFORM)
    public static void relayCoreNeedsCrushedOsmium(GameTestHelper helper) {
        craftsNothing(helper, "relay_core", "arffornia:polymer_plate", "arffornia:polymer_plate", "arffornia:energy_lattice",
                "arffornia:energy_lattice", "arffornia:machine_core_pack", "arffornia:machine_core_pack", "arffornia:growth_matrix");
    }

    @GameTest(template = PLATFORM)
    public static void logicModuleCraftsFromSiliconFluixAndAGoldSheet(GameTestHelper helper) {
        crafts(helper, "logic_module", "ae2:silicon", "ae2:fluix_crystal", "create:golden_sheet", "arffornia:drive_core");
    }

    @GameTest(template = PLATFORM)
    public static void controlFrameCraftsFromAPressureFrameAndALogicModule(GameTestHelper helper) {
        crafts(helper, "control_frame", "arffornia:pressure_frame", "arffornia:logic_module");
    }

    @GameTest(template = PLATFORM)
    public static void livingCoreCraftsFromAPowerPackAndAMobMatrix(GameTestHelper helper) {
        crafts(helper, "living_core", "arffornia:power_pack", "arffornia:mob_matrix");
    }

    @GameTest(template = PLATFORM)
    public static void matrixCoreCraftsFromAControlFrameALivingCoreAndAnOsmiumClump(GameTestHelper helper) {
        crafts(helper, "matrix_core", "arffornia:control_frame", "arffornia:living_core", "mekanism:clump_osmium");
    }

    @GameTest(template = PLATFORM)
    public static void matrixCoreNeedsAnOsmiumClump(GameTestHelper helper) {
        craftsNothing(helper, "matrix_core", "arffornia:control_frame", "arffornia:living_core");
    }

    @GameTest(template = PLATFORM)
    public static void driveCoreMixesFromThreeAndesiteAlloysAndTwoIronPlates(GameTestHelper helper) {
        var recipe = machineRecipe(helper, "drive_core_from_mixing", "create:mixing", "drive_core", 2);

        assertInputs(helper, recipe, "create:andesite_alloy", "create:andesite_alloy", "create:andesite_alloy",
                "create:iron_sheet", "immersiveengineering:plate_iron");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void osmiumLatticeInfusesFromTwoOsmiumIngotsAndCarbon(GameTestHelper helper) {
        var recipe = machineRecipe(helper, "osmium_lattice_from_infusing", "mekanism:metallurgic_infusing", "osmium_lattice", 1);

        Object itemInput = invoke(helper, recipe, "getItemInput");
        Object chemicalInput = invoke(helper, recipe, "getChemicalInput");
        var osmium = item(helper, "mekanism:ingot_osmium");
        helper.assertTrue((boolean) invoke(helper, itemInput, "test", new ItemStack(osmium, 2)), "two osmium ingots must fill the input");
        helper.assertFalse((boolean) invoke(helper, itemInput, "test", new ItemStack(osmium, 1)), "one osmium ingot must not be enough");
        helper.assertFalse(((List<?>) invoke(helper, chemicalInput, "getRepresentations")).isEmpty(),
                "the mekanism:carbon chemical tag resolves to no chemical");
        helper.assertValueEqual(invoke(helper, chemicalInput, "amount"), 10L, "carbon per lattice, in mB");
        helper.succeed();
    }

    /** An infuser keeps the recipe it made last: with a second one on the same inputs it makes that instead of lattices. */
    @GameTest(template = PLATFORM)
    public static void noOtherInfuserRecipeRunsOnWhatMakesAnOsmiumLattice(GameTestHelper helper) {
        var lattice = machineRecipe(helper, "osmium_lattice_from_infusing", "mekanism:metallurgic_infusing", "osmium_lattice", 1);
        ItemStack osmium = new ItemStack(item(helper, "mekanism:ingot_osmium"), 64);
        List<?> chemicals = (List<?>) invoke(helper, invoke(helper, lattice, "getChemicalInput"), "getRepresentations");

        List<ResourceLocation> rivals = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(holder -> holder.value().getType() == lattice.getType() && holder.value() != lattice)
                .filter(holder -> (boolean) invoke(helper, invoke(helper, holder.value(), "getItemInput"), "test", osmium))
                .filter(holder -> chemicals.stream().anyMatch(chemical -> (boolean) invoke(helper, invoke(helper, holder.value(), "getChemicalInput"), "testType", chemical)))
                .map(RecipeHolder::id).toList();

        helper.assertTrue(rivals.isEmpty(), "also made from osmium and the same chemical: " + rivals);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void chargedLensPressesFromCertusGlassAndRedstone(GameTestHelper helper) {
        var recipe = machineRecipe(helper, "charged_lens_from_inscriber", "ae2:inscriber", "charged_lens", 1);

        assertPressMode(helper, recipe);
        assertInputs(helper, recipe, "ae2:certus_quartz_crystal", "minecraft:glass", "minecraft:redstone");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void chargedLensPressesFromAProsperityShard(GameTestHelper helper) {
        var recipe = machineRecipe(helper, "charged_lens_from_inscriber_prosperity_shard", "ae2:inscriber", "charged_lens", 1);

        assertPressMode(helper, recipe);
        assertInputs(helper, recipe, "mysticalagriculture:prosperity_shard", "minecraft:glass", "minecraft:redstone");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void createAutomationSkipsTheDriveCoreHandRecipe(GameTestHelper helper) {
        var id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "component/drive_core_manual_only");
        var holder = helper.getLevel().getRecipeManager().byKey(id);
        helper.assertTrue(holder.isPresent(), id + " is not loaded");

        Object ignored = null;
        try {
            ignored = Class.forName("com.simibubi.create.AllRecipeTypes").getMethod("shouldIgnoreInAutomation", RecipeHolder.class)
                    .invoke(null, holder.get());
        } catch (ReflectiveOperationException e) {
            helper.fail("Create's AllRecipeTypes.shouldIgnoreInAutomation is unavailable: " + e);
        }

        helper.assertValueEqual(ignored, true, "the mixer must not run the Drive Core hand recipe");
        helper.succeed();
    }

    /** The hint of {@code first_steps/deliver_goal}: the press comes with a later goal, and the small pack has no hammer. */
    @GameTest(template = PLATFORM)
    public static void theWrenchFlattensIronAndStaysInTheGrid(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var input = grid(helper, List.of("minecraft:iron_ingot", "minecraft:iron_ingot", "arffornia:wrench"));

        var recipe = manager.getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel()).orElseThrow().value();
        var plate = recipe.assemble(input, helper.getLevel().registryAccess());
        var left = recipe.getRemainingItems(input).stream().filter(stack -> !stack.isEmpty()).toList();

        helper.assertValueEqual(BuiltInRegistries.ITEM.getKey(plate.getItem()).toString(), "create:iron_sheet", "two ingots and the Wrench");
        helper.assertTrue(left.size() == 1 && BuiltInRegistries.ITEM.getKey(left.getFirst().getItem()).toString().equals("arffornia:wrench"),
                "the Wrench must stay in the grid, left: " + left);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anIncompleteGridCraftsNoComponent(GameTestHelper helper) {
        var input = grid(helper, List.of("create:andesite_alloy", "create:iron_sheet"));

        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());

        helper.assertTrue(recipe.isEmpty(), "one andesite alloy and an iron sheet must not make a Drive Core");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void everyComponentHasACraftingOrAssemblerRecipe(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var registries = helper.getLevel().registryAccess();
        var produced = new ArrayList<Item>();
        manager.getAllRecipesFor(RecipeType.CRAFTING).forEach(holder -> produced.add(holder.value().getResultItem(registries).getItem()));
        manager.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(MachineTypes.ASSEMBLER.id()))
                .forEach(holder -> produced.add(holder.value().getResultItem(registries).getItem()));

        for (var component : ModItems.COMPONENTS) {
            helper.assertTrue(produced.contains(component.get()), component.getId() + " has no crafting or Assembler recipe");
        }
        helper.succeed();
    }

    private static void crafts(GameTestHelper helper, String component, String... ingredients) {
        var input = grid(helper, List.of(ingredients));

        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());

        helper.assertTrue(recipe.isPresent(), "no crafting recipe matches the " + component + " ingredients");
        ItemStack result = recipe.get().value().assemble(input, helper.getLevel().registryAccess());
        helper.assertTrue(result.is(item(helper, Arffornia.MODID + ":" + component)) && result.getCount() == 1,
                "expected 1 " + component + ", got " + result);
        helper.succeed();
    }

    private static void craftsNothing(GameTestHelper helper, String component, String... ingredients) {
        var input = grid(helper, List.of(ingredients));

        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());

        helper.assertTrue(recipe.isEmpty(), "the " + component + " ingredients without its stage item must craft nothing");
        helper.succeed();
    }

    private static Recipe<?> machineRecipe(GameTestHelper helper, String name, String type, String component, int count) {
        var id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "component/" + name);
        var holder = helper.getLevel().getRecipeManager().byKey(id);
        if (holder.isEmpty()) {
            helper.fail(id + " is not loaded: its JSON did not parse or a condition failed");
        }
        Recipe<?> recipe = holder.get().value();
        helper.assertValueEqual(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()), ResourceLocation.parse(type), id + " type");
        ItemStack result = recipe.getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(item(helper, Arffornia.MODID + ":" + component)) && result.getCount() == count,
                "expected " + count + " " + component + " from " + id + ", got " + result);
        return recipe;
    }

    /** Each listed item must fill its own ingredient slot, and no slot may stay unfilled. */
    private static void assertInputs(GameTestHelper helper, Recipe<?> recipe, String... items) {
        List<Ingredient> open = new ArrayList<>(recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty()).toList());
        for (String id : items) {
            var stack = new ItemStack(item(helper, id));
            var slot = open.stream().filter(ingredient -> ingredient.test(stack)).findFirst();
            if (slot.isEmpty()) {
                helper.fail(id + " fills no free input of " + recipe);
            }
            open.remove(slot.get());
        }
        helper.assertTrue(open.isEmpty(), open.size() + " inputs of " + recipe + " are left unfilled");
    }

    private static void assertPressMode(GameTestHelper helper, Recipe<?> recipe) {
        helper.assertValueEqual(String.valueOf(invoke(helper, recipe, "getProcessType")), "PRESS",
                "the inscriber must consume all three inputs");
    }

    private static Object invoke(GameTestHelper helper, Object target, String method, Object... args) {
        for (Method candidate : target.getClass().getMethods()) {
            if (candidate.getName().equals(method) && !candidate.isBridge() && accepts(candidate, args)) {
                try {
                    return candidate.invoke(target, args);
                } catch (ReflectiveOperationException | IllegalArgumentException e) {
                    helper.fail(method + " on " + target.getClass().getName() + ": " + e);
                }
            }
        }
        helper.fail(target.getClass().getName() + " has no " + method + " with " + args.length + " arguments");
        return null;
    }

    private static boolean accepts(Method method, Object[] args) {
        Class<?>[] types = method.getParameterTypes();
        if (types.length != args.length) {
            return false;
        }
        for (int i = 0; i < types.length; i++) {
            if (!types[i].isInstance(args[i])) {
                return false;
            }
        }
        return true;
    }

    private static CraftingInput grid(GameTestHelper helper, List<String> ingredients) {
        List<ItemStack> stacks = new ArrayList<>();
        for (String id : ingredients) {
            stacks.add(new ItemStack(item(helper, id)));
        }
        while (stacks.size() < 9) {
            stacks.add(ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, stacks);
    }

    private static Item item(GameTestHelper helper, String id) {
        var key = ResourceLocation.parse(id);
        if (!BuiltInRegistries.ITEM.containsKey(key)) {
            helper.fail(id + " is not registered: is its mod in run/gametest/mods?");
        }
        return BuiltInRegistries.ITEM.get(key);
    }
}
