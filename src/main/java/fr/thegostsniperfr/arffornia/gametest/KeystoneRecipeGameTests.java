package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import fr.thegostsniperfr.arffornia.tutorial.SandboxMilestones;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spec 028 stage 1 keystones: each one is crafted only from its Arffornia part, at the crafting table, once its
 * milestone is done. The grids are made of the real pack items; the original grid must match no crafting recipe, with a
 * player or without one (automation), so no copy of the original recipe survives.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class KeystoneRecipeGameTests {
    private static final String PLATFORM = "platform";

    private record Keystone(String recipeId, String result, String milestone, Map<Character, String> key, String[] replacement,
                            String[] original) {
    }

    private static final Keystone WATER_WHEEL = new Keystone("create:crafting/kinetics/water_wheel", "create:water_wheel",
            "tutorial/water_power",
            Map.of('T', "arffornia:tarred_plank", 'H', "arffornia:bushed_hub", 'P', "minecraft:oak_planks", 'S', "create:shaft"),
            new String[]{"TTT", "THT", "TTT"}, new String[]{"PPP", "PSP", "PPP"});
    private static final Keystone PRESS = new Keystone("create:crafting/kinetics/mechanical_press", "create:mechanical_press",
            "tutorial/first_automation",
            Map.of('S', "create:shaft", 'C', "create:andesite_casing", 'G', "arffornia:steel_gear", 'I', "minecraft:iron_block"),
            new String[]{"S", "C", "G"}, new String[]{"S", "C", "I"});
    private static final Keystone MIXER = new Keystone("create:crafting/kinetics/mechanical_mixer", "create:mechanical_mixer",
            "tutorial/first_automation",
            Map.of('G', "arffornia:steel_gear", 'C', "create:andesite_casing", 'W', "create:whisk", 'K', "create:cogwheel"),
            new String[]{"G", "C", "W"}, new String[]{"K", "C", "W"});
    private static final Keystone HEAT_GENERATOR = new Keystone("mekanismgenerators:generator/heat", "mekanismgenerators:heat_generator",
            "tutorial/first_electricity",
            Map.of('I', "minecraft:iron_ingot", 'W', "minecraft:oak_planks", 'O', "mekanism:ingot_osmium", 'T', "arffornia:thermopile",
                    'F', "minecraft:furnace", 'C', "minecraft:copper_ingot"),
            new String[]{"III", "WOW", "TFT"}, new String[]{"III", "WOW", "CFC"});
    private static final Keystone ENRICHMENT_CHAMBER = new Keystone("mekanism:enrichment_chamber", "mekanism:enrichment_chamber",
            "tutorial/ore_doubling",
            Map.of('A', "minecraft:redstone", 'C', "mekanism:basic_control_circuit", 'J', "arffornia:crusher_jaw",
                    'X', "mekanism:steel_casing", 'I', "minecraft:iron_ingot"),
            new String[]{"ACA", "JXJ", "ACA"}, new String[]{"ACA", "IXI", "ACA"});
    private static final Keystone DRIVE = new Keystone("ae2:network/blocks/storage_drive", "ae2:drive", "tutorial/first_storage",
            Map.of('a', "minecraft:iron_ingot", 'b', "ae2:engineering_processor", 'c', "ae2:fluix_glass_cable", 'd', "arffornia:crystal_detector"),
            new String[]{"aba", "cdc", "aba"}, new String[]{"aba", "c c", "aba"});
    private static final Keystone HAND_CRANK = new Keystone("create:crafting/kinetics/hand_crank", "create:hand_crank", "tutorial/first_power",
            Map.of('C', "minecraft:oak_planks", 'A', "create:andesite_alloy"),
            new String[]{"CCC", "  A"}, null);

    private KeystoneRecipeGameTests() {
    }

    @GameTest(template = PLATFORM)
    public static void waterWheel_craftsOnlyFromTarredPlanksAndABushedHub_afterWaterPower(GameTestHelper helper) {
        assertReplacedKeystone(helper, WATER_WHEEL);
    }

    @GameTest(template = PLATFORM)
    public static void mechanicalPress_craftsOnlyFromASteelGear_afterFirstAutomation(GameTestHelper helper) {
        assertReplacedKeystone(helper, PRESS);
    }

    @GameTest(template = PLATFORM)
    public static void mechanicalMixer_craftsOnlyFromASteelGear_afterFirstAutomation(GameTestHelper helper) {
        assertReplacedKeystone(helper, MIXER);
    }

    @GameTest(template = PLATFORM)
    public static void heatGenerator_craftsOnlyFromThermopiles_afterFirstElectricity(GameTestHelper helper) {
        assertReplacedKeystone(helper, HEAT_GENERATOR);
    }

    @GameTest(template = PLATFORM)
    public static void enrichmentChamber_craftsOnlyFromCrusherJaws_afterOreDoubling(GameTestHelper helper) {
        assertReplacedKeystone(helper, ENRICHMENT_CHAMBER);
    }

    @GameTest(template = PLATFORM)
    public static void meDrive_craftsOnlyWithACrystalDetector_afterFirstStorage(GameTestHelper helper) {
        assertReplacedKeystone(helper, DRIVE);
    }

    @GameTest(template = PLATFORM)
    public static void handCrank_keepsCreatesRecipe_behindTheTutorialMilestone(GameTestHelper helper) {
        assertReplacedKeystone(helper, HAND_CRANK);
    }

    @GameTest(template = PLATFORM)
    public static void tutorialFirstPower_unlocksTheHandCrank_andNotTheWaterWheel(GameTestHelper helper) {
        List<Item> unlocks = SandboxMilestones.get("tutorial/first_power").orElseThrow().unlocks().stream().map(ItemStack::getItem).toList();

        helper.assertTrue(unlocks.equals(List.of(item("create:hand_crank"))), "First power unlocks the hand crank only, got " + unlocks);
        helper.succeed();
    }

    private static void assertReplacedKeystone(GameTestHelper helper, Keystone keystone) {
        MinecraftServer server = helper.getLevel().getServer();
        Item result = item(keystone.result());
        Recipe<?> shipped = server.getRecipeManager().byKey(ResourceLocation.parse(keystone.recipeId())).map(RecipeHolder::value).orElse(null);
        List<ResourceLocation> producers = server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> holder.value().getResultItem(helper.getLevel().registryAccess()).is(result))
                .map(RecipeHolder::id)
                .toList();
        List<ItemStack> replacement = grid(helper, keystone.key(), keystone.replacement());

        ServerPlayer player = StagedCraftingGameTests.join(helper, StagedCraftingGameTests.progression(server, 1));
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        ItemStack before;
        ItemStack after;
        ItemStack originalAfter = ItemStack.EMPTY;
        try {
            before = StagedCraftingGameTests.fillTable(helper, player, replacement).getSlot(0).getItem();
            Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(keystone.milestone()), 1));
            after = StagedCraftingGameTests.fillTable(helper, player, replacement).getSlot(0).getItem();
            if (keystone.original() != null) {
                originalAfter = StagedCraftingGameTests.fillTable(helper, player, grid(helper, keystone.key(), keystone.original())).getSlot(0).getItem();
            }
        } finally {
            StagedCraftingGameTests.leave(player);
        }

        helper.assertTrue(shipped instanceof StagedCraftingRecipe staged && staged.gate().equals("arffornia:milestone/" + keystone.milestone()),
                keystone.recipeId() + " ships behind arffornia:milestone/" + keystone.milestone() + ", got " + shipped);
        helper.assertTrue(producers.equals(List.of(ResourceLocation.parse(keystone.recipeId()))),
                "only " + keystone.recipeId() + " crafts " + keystone.result() + ", got " + producers);
        helper.assertTrue(before.isEmpty(), keystone.result() + " is refused before " + keystone.milestone() + ", got " + before);
        helper.assertTrue(after.is(result), keystone.result() + " crafts from " + String.join("/", keystone.replacement()) + " after "
                + keystone.milestone() + ", got " + after);
        if (keystone.original() != null) {
            CraftingInput original = CraftingInput.of(3, 3, grid(helper, keystone.key(), keystone.original()));
            var automation = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, original, helper.getLevel());
            helper.assertTrue(originalAfter.isEmpty(), "the original " + keystone.result() + " grid crafts nothing at the table, got " + originalAfter);
            helper.assertTrue(automation.isEmpty(), "the original " + keystone.result() + " grid matches no recipe without a player, got "
                    + automation.map(RecipeHolder::id).orElse(null));
        }
        helper.succeed();
    }

    /** A 3x3 grid from rows of key characters, each row left-aligned from the top-left corner. */
    private static List<ItemStack> grid(GameTestHelper helper, Map<Character, String> key, String[] rows) {
        List<ItemStack> grid = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                char symbol = row < rows.length && column < rows[row].length() ? rows[row].charAt(column) : ' ';
                if (symbol == ' ') {
                    grid.add(ItemStack.EMPTY);
                    continue;
                }
                Item item = item(key.get(symbol));
                helper.assertTrue(item != Items.AIR, "missing pack item " + key.get(symbol));
                grid.add(new ItemStack(item));
            }
        }
        return grid;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }
}
