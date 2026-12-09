package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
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
 * Crafts every Arffornia component on a crafting grid from the real items of the pack mods, which the GameTest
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
    public static void polymerPlateCraftsFromIndustrialForegoingPlastic(GameTestHelper helper) {
        crafts(helper, "polymer_plate", "industrialforegoing:plastic", "industrialforegoing:plastic", "create:iron_sheet");
    }

    @GameTest(template = PLATFORM)
    public static void energyLatticeCraftsFromAnEnergyCellAndABattery(GameTestHelper helper) {
        crafts(helper, "energy_lattice", "ae2:energy_cell", "oritech:basic_battery", "arffornia:osmium_lattice", "arffornia:osmium_lattice");
    }

    @GameTest(template = PLATFORM)
    public static void machineCorePackCraftsFromAnOritechCoreAndAMotor(GameTestHelper helper) {
        crafts(helper, "machine_core_pack", "oritech:machine_core_2", "oritech:motor", "arffornia:drive_core",
                "arffornia:drive_core");
    }

    @GameTest(template = PLATFORM)
    public static void growthMatrixCraftsFromEssencesFertilizerAndCrops(GameTestHelper helper) {
        crafts(helper, "growth_matrix", "mysticalagriculture:inferium_essence", "mysticalagriculture:inferium_essence",
                "mysticalagriculture:inferium_essence", "mysticalagriculture:inferium_essence", "industrialforegoing:fertilizer",
                "industrialforegoing:fertilizer", "minecraft:carrot", "minecraft:potato", "arffornia:charged_lens");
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
    public static void pressureFrameCraftsFromCompressedIronAndSteel(GameTestHelper helper) {
        crafts(helper, "pressure_frame", "pneumaticcraft:ingot_iron_compressed", "pneumaticcraft:ingot_iron_compressed",
                "arffornia:polymer_plate", "arffornia:polymer_plate", "mekanism:ingot_steel");
    }

    @GameTest(template = PLATFORM)
    public static void logicModuleCraftsFromSiliconFluixAndAGoldSheet(GameTestHelper helper) {
        crafts(helper, "logic_module", "ae2:silicon", "ae2:fluix_crystal", "create:golden_sheet", "arffornia:drive_core");
    }

    @GameTest(template = PLATFORM)
    public static void powerPackCraftsFromEnergyLatticesABatteryAndFerricore(GameTestHelper helper) {
        crafts(helper, "power_pack", "arffornia:energy_lattice", "arffornia:energy_lattice", "oritech:advanced_battery",
                "justdirethings:ferricore_ingot");
    }

    @GameTest(template = PLATFORM)
    public static void mobMatrixCraftsFromMobDropsEssencesAndFerricore(GameTestHelper helper) {
        crafts(helper, "mob_matrix", "minecraft:bone", "minecraft:bone", "minecraft:rotten_flesh", "minecraft:rotten_flesh",
                "mysticalagriculture:inferium_essence", "mysticalagriculture:inferium_essence", "justdirethings:ferricore_ingot");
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
    public static void osmiumLatticeInfusesFromTwoOsmiumIngotsAndRedstone(GameTestHelper helper) {
        var recipe = machineRecipe(helper, "osmium_lattice_from_infusing", "mekanism:metallurgic_infusing", "osmium_lattice", 1);

        Object itemInput = invoke(helper, recipe, "getItemInput");
        Object chemicalInput = invoke(helper, recipe, "getChemicalInput");
        var osmium = item(helper, "mekanism:ingot_osmium");
        helper.assertTrue((boolean) invoke(helper, itemInput, "test", new ItemStack(osmium, 2)), "two osmium ingots must fill the input");
        helper.assertFalse((boolean) invoke(helper, itemInput, "test", new ItemStack(osmium, 1)), "one osmium ingot must not be enough");
        helper.assertFalse(((List<?>) invoke(helper, chemicalInput, "getRepresentations")).isEmpty(),
                "the mekanism:redstone chemical tag resolves to no chemical");
        helper.assertValueEqual(invoke(helper, chemicalInput, "amount"), 10L, "redstone infusion per lattice, in mB");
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

    @GameTest(template = PLATFORM)
    public static void anIncompleteGridCraftsNoComponent(GameTestHelper helper) {
        var input = grid(helper, List.of("create:andesite_alloy", "create:iron_sheet"));

        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());

        helper.assertTrue(recipe.isEmpty(), "one andesite alloy and an iron sheet must not make a Drive Core");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void everyComponentHasARecipe(GameTestHelper helper) {
        var produced = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .map(holder -> holder.value().getResultItem(helper.getLevel().registryAccess()).getItem())
                .toList();

        for (var component : ModItems.COMPONENTS) {
            helper.assertTrue(produced.contains(component.get()), component.getId() + " has no crafting recipe");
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
