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
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Crafts every Arffornia component on a crafting grid from the real items of the pack mods, which the GameTest
 * server loads from {@code run/gametest/mods} (build.gradle {@code gameTestPackMods}).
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
    public static void relayCoreCraftsFromTheStageTwoComponents(GameTestHelper helper) {
        crafts(helper, "relay_core", "arffornia:polymer_plate", "arffornia:polymer_plate", "arffornia:energy_lattice",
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
    public static void matrixCoreCraftsFromAControlFrameAndALivingCore(GameTestHelper helper) {
        crafts(helper, "matrix_core", "arffornia:control_frame", "arffornia:living_core");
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
