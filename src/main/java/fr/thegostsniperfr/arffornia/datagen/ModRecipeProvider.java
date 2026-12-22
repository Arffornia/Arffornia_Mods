package fr.thegostsniperfr.arffornia.datagen;

import fr.thegostsniperfr.arffornia.item.GuideBook;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.world.item.Items;

import java.util.concurrent.CompletableFuture;

public final class ModRecipeProvider extends RecipeProvider {
    public ModRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput output) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, GuideBook.stack().orElseThrow())
                .requires(Items.BOOK).requires(Items.COPPER_INGOT)
                .unlockedBy("has_book", has(Items.BOOK))
                .save(output.withConditions(new ModLoadedCondition("guideme")), GuideBook.GUIDE);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.MACHINE_CASING.get(), 4)
                .pattern("ISI").pattern("S S").pattern("ISI")
                .define('I', Items.IRON_INGOT).define('S', Items.STONE)
                .unlockedBy("has_iron_ingot", has(Items.IRON_INGOT))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.SMELTER_CONTROLLER.get())
                .pattern("BBB").pattern("BFB").pattern("BRB")
                .define('B', Items.BRICKS).define('F', Items.BLAST_FURNACE).define('R', Items.REDSTONE)
                .unlockedBy("has_blast_furnace", has(Items.BLAST_FURNACE))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.FIREBOX.get())
                .pattern("BBB").pattern("BFB").pattern("III")
                .define('B', Items.BRICKS).define('F', Items.FURNACE).define('I', Items.IRON_INGOT)
                .unlockedBy("has_furnace", has(Items.FURNACE))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.ASSEMBLER_CONTROLLER.get())
                .pattern("IPI").pattern("CTC").pattern("III")
                .define('I', Items.IRON_INGOT).define('P', Items.PISTON).define('C', Items.COPPER_INGOT).define('T', Items.CRAFTING_TABLE)
                .unlockedBy("has_piston", has(Items.PISTON))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.ALLOY_CRUCIBLE.get())
                .pattern("B B").pattern("BCB").pattern("BRB")
                .define('B', Items.BRICKS).define('C', Items.CAULDRON).define('R', Items.REDSTONE)
                .unlockedBy("has_smelter_controller", has(ModBlocks.SMELTER_CONTROLLER.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.MOLTEN_CHANNEL.get(), 6)
                .pattern("B B").pattern("BBB")
                .define('B', Items.BRICK)
                .unlockedBy("has_smelter_controller", has(ModBlocks.SMELTER_CONTROLLER.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.STEAM_TURBINE.get())
                .pattern("ICI").pattern("PRP").pattern("IMI")
                .define('I', Items.IRON_INGOT).define('C', Items.COPPER_BLOCK).define('P', Items.PISTON)
                .define('R', Items.REDSTONE_BLOCK).define('M', ModBlocks.MACHINE_CASING.get())
                .unlockedBy("has_machine_casing", has(ModBlocks.MACHINE_CASING.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.HELIOSTAT_RECEIVER.get())
                .pattern("GGG").pattern("CFC").pattern("IMI")
                .define('G', Items.GOLD_INGOT).define('C', Items.COPPER_BLOCK).define('F', Items.BLAST_FURNACE)
                .define('I', Items.IRON_INGOT).define('M', ModBlocks.MACHINE_CASING.get())
                .unlockedBy("has_steam_turbine", has(ModBlocks.STEAM_TURBINE.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.HELIOSTAT_MIRROR.get(), 2)
                .pattern("GGG").pattern(" I ").pattern("SSS")
                .define('G', Items.GLASS_PANE).define('I', Items.IRON_INGOT).define('S', Items.SMOOTH_STONE_SLAB)
                .unlockedBy("has_steam_turbine", has(ModBlocks.STEAM_TURBINE.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.INJECTOR_CONTROLLER.get())
                .pattern("CEC").pattern("DMD").pattern("CRC")
                .define('C', Items.COPPER_BLOCK).define('E', Items.ENDER_EYE).define('D', Items.DIAMOND)
                .define('M', ModBlocks.MACHINE_CASING.get()).define('R', Items.REDSTONE_BLOCK)
                .unlockedBy("has_machine_casing", has(ModBlocks.MACHINE_CASING.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.PYLON_MK1.get(), 2)
                .pattern(" L ").pattern(" I ").pattern("SIS")
                .define('L', Items.LIGHTNING_ROD).define('I', Items.IRON_BLOCK).define('S', Items.SMOOTH_STONE)
                .unlockedBy("has_injector_controller", has(ModBlocks.INJECTOR_CONTROLLER.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.PYLON_MK2.get())
                .pattern("G").pattern("P").pattern("G")
                .define('G', Items.GOLD_BLOCK).define('P', ModBlocks.PYLON_MK1.get())
                .unlockedBy("has_pylon", has(ModBlocks.PYLON_MK1.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.PYLON_MK3.get())
                .pattern("D").pattern("P").pattern("D")
                .define('D', Items.DIAMOND_BLOCK).define('P', ModBlocks.PYLON_MK2.get())
                .unlockedBy("has_pylon", has(ModBlocks.PYLON_MK2.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ModBlocks.SPECTROMETER_CORE.get())
                .pattern("AAA").pattern("AEA").pattern("AAA")
                .define('A', Items.AMETHYST_BLOCK).define('E', Items.ENDER_EYE)
                .unlockedBy("has_injector_controller", has(ModBlocks.INJECTOR_CONTROLLER.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.WRENCH.get())
                .pattern(" I ").pattern(" CI").pattern("I  ")
                .define('I', Items.IRON_INGOT).define('C', Items.COPPER_INGOT)
                .unlockedBy("has_iron_ingot", has(Items.IRON_INGOT))
                .save(output);
        detectorCore(output, ModBlocks.CALORIMETER_CORE.get(), Items.MAGMA_BLOCK);
        detectorCore(output, ModBlocks.QUANTUM_TRAP_CORE.get(), Items.END_CRYSTAL);
        detectorCore(output, ModBlocks.VOID_ANALYSER_CORE.get(), Items.NETHER_STAR);
        port(output, ModBlocks.ITEM_INPUT_PORT.get(), Items.HOPPER);
        port(output, ModBlocks.ITEM_OUTPUT_PORT.get(), Items.DROPPER);
        port(output, ModBlocks.ENERGY_INPUT_PORT.get(), Items.REDSTONE_BLOCK);
        port(output, ModBlocks.FLUID_INPUT_PORT.get(), Items.BUCKET);
        port(output, ModBlocks.FLUID_OUTPUT_PORT.get(), Items.CAULDRON);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.SETTLING_TANK_CASING.get(), 8)
                .pattern("CCC").pattern("CGC").pattern("CCC")
                .define('C', Items.COPPER_INGOT).define('G', ModBlocks.MACHINE_CASING.get())
                .unlockedBy("has_machine_casing", has(ModBlocks.MACHINE_CASING.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.TUNNEL_KILN_CASING.get(), 8)
                .pattern("DDD").pattern("DCD").pattern("DDD")
                .define('D', Items.DEEPSLATE_BRICKS).define('C', ModBlocks.MACHINE_CASING.get())
                .unlockedBy("has_machine_casing", has(ModBlocks.MACHINE_CASING.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.TUNNEL_KILN_ENTRY.get())
                .pattern("DDD").pattern("DFD").pattern("DRD")
                .define('D', ModBlocks.TUNNEL_KILN_CASING.get()).define('F', Items.BLAST_FURNACE).define('R', Items.REDSTONE)
                .unlockedBy("has_tunnel_kiln_casing", has(ModBlocks.TUNNEL_KILN_CASING.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.TUNNEL_KILN_EXIT.get())
                .pattern("DDD").pattern("D D").pattern("DHD")
                .define('D', ModBlocks.TUNNEL_KILN_CASING.get()).define('H', Items.HOPPER)
                .unlockedBy("has_tunnel_kiln_casing", has(ModBlocks.TUNNEL_KILN_CASING.get()))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.SETTLING_TANK_CONTROLLER.get())
                .pattern("CCC").pattern("CKC").pattern("CRC")
                .define('C', ModBlocks.SETTLING_TANK_CASING.get()).define('K', Items.CAULDRON).define('R', Items.REDSTONE)
                .unlockedBy("has_settling_tank_casing", has(ModBlocks.SETTLING_TANK_CASING.get()))
                .save(output);
    }

    /** A detector core: the Spectrometer's core around one stage-specific part. */
    private static void detectorCore(RecipeOutput output, net.minecraft.world.level.ItemLike core, net.minecraft.world.level.ItemLike part) {
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, core)
                .pattern(" P ").pattern("PSP").pattern(" P ")
                .define('P', part).define('S', ModBlocks.SPECTROMETER_CORE.get())
                .unlockedBy("has_spectrometer_core", has(ModBlocks.SPECTROMETER_CORE.get()))
                .save(output);
    }

    private static void port(RecipeOutput output, net.minecraft.world.level.ItemLike port, net.minecraft.world.level.ItemLike top) {
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, port)
                .pattern("T").pattern("C")
                .define('T', top).define('C', ModBlocks.MACHINE_CASING.get())
                .unlockedBy("has_machine_casing", has(ModBlocks.MACHINE_CASING.get()))
                .save(output);
    }

    /**
     * The Space Elevator kit (spec 025 amendment of 2026-12-08): a chest, four iron and four copper ingots. The big
     * cost is paid later, phase by phase, into the placed Elevator. Written as JSON like the component recipes.
     */
    public static final class SpaceElevatorRecipe implements DataProvider {
        private final PackOutput output;

        public SpaceElevatorRecipe(PackOutput output) {
            this.output = output;
        }

        @Override
        public CompletableFuture<?> run(CachedOutput cache) {
            JsonObject json = new JsonObject();
            json.addProperty("type", "minecraft:crafting_shaped");
            json.addProperty("category", "misc");
            JsonArray pattern = new JsonArray();
            for (String row : new String[]{"ICI", "CHC", "ICI"}) {
                pattern.add(row);
            }
            json.add("pattern", pattern);
            JsonObject key = new JsonObject();
            key.add("H", item("minecraft:chest"));
            key.add("I", item("minecraft:iron_ingot"));
            key.add("C", item("minecraft:copper_ingot"));
            json.add("key", key);
            JsonObject result = new JsonObject();
            result.addProperty("id", Arffornia.MODID + ":space_elevator");
            result.addProperty("count", 1);
            json.add("result", result);
            return DataProvider.saveStable(cache, json, output.getOutputFolder(PackOutput.Target.DATA_PACK)
                    .resolve(Arffornia.MODID).resolve("recipe/space_elevator.json"));
        }

        private static JsonObject item(String id) {
            JsonObject ingredient = new JsonObject();
            ingredient.addProperty("item", id);
            return ingredient;
        }

        @Override
        public String getName() {
            return "Arffornia Space Elevator recipe";
        }
    }
}
