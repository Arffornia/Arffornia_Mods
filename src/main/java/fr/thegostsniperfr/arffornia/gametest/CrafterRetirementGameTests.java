package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Crafter Block is retired (owner decision 2026-12-09): keystones are crafted at a crafting table through the
 * {@code arffornia:staged} lock, and worlds that still hold Crafters load them as crafting tables.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class CrafterRetirementGameTests {
    private static final String PLATFORM = "platform";
    private static final String WRAPPERS_BATCH = "staged_wrappers";
    private static final String FIRST_POWER = "tutorial/first_power";
    private static final ResourceLocation WATER_WHEEL_RECIPE = ResourceLocation.fromNamespaceAndPath("create", "crafting/kinetics/water_wheel");
    private static final ResourceLocation RETIRED_CRAFTER = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "crafter_block");
    private static final ResourceLocation RETIRED_CRAFTER_PART = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "crafter_part_block");
    private static final ResourceLocation RETIRED_MACHINE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "crafter");

    private CrafterRetirementGameTests() {
    }

    @GameTest(template = PLATFORM)
    public static void waterWheel_shippedRecipeIsLockedByFirstPower(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Recipe<?> shipped = server.getRecipeManager().byKey(WATER_WHEEL_RECIPE).map(RecipeHolder::value).orElse(null);

        helper.assertTrue(shipped instanceof StagedCraftingRecipe staged && staged.gate().equals("arffornia:milestone/" + FIRST_POWER)
                        && "First power".equals(staged.title().get("en")) && "Première énergie".equals(staged.title().get("fr")),
                "the mod ships Create's Water Wheel recipe behind First power, got " + shipped);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void waterWheel_isRefusedBeforeFirstPowerAndCraftedAfter(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Item waterWheel = item("create:water_wheel");
        List<ItemStack> grid = gridOf(server.getRecipeManager().byKey(WATER_WHEEL_RECIPE).orElseThrow().value());
        ServerPlayer player = StagedCraftingGameTests.join(helper, StagedCraftingGameTests.progression(server, 1));
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);

        ItemStack before = StagedCraftingGameTests.fillTable(helper, player, grid).getSlot(0).getItem();
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(FIRST_POWER), 1));
        ItemStack after = StagedCraftingGameTests.fillTable(helper, player, grid).getSlot(0).getItem();

        StagedCraftingGameTests.leave(player);
        helper.assertTrue(before.isEmpty(), "no Water Wheel at the crafting table before First power, got " + before);
        helper.assertTrue(after.is(waterWheel), "the Water Wheel is crafted at the crafting table after First power, got " + after);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = WRAPPERS_BATCH)
    public static void stagedWrapper_overAShapelessOriginal_locksThenCrafts(GameTestHelper helper) {
        assertWrapperLocksThenCrafts(helper, ResourceLocation.withDefaultNamespace("flint_and_steel"));
    }

    @GameTest(template = PLATFORM, batch = WRAPPERS_BATCH)
    public static void stagedWrapper_overMekanismMekData_locksThenCraftsAndKeepsItsAssembly(GameTestHelper helper) {
        assertWrapperLocksThenCrafts(helper, firstOfSerializer(helper, "mekanism:mek_data"));
    }

    @GameTest(template = PLATFORM, batch = WRAPPERS_BATCH)
    public static void stagedWrapper_overAe2StorageCellUpgrade_locksThenCrafts(GameTestHelper helper) {
        assertWrapperLocksThenCrafts(helper, firstOfSerializer(helper, "ae2:storage_cell_upgrade"));
    }

    @GameTest(template = PLATFORM)
    public static void retiredCrafterIds_resolveToACraftingTable(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.get(RETIRED_CRAFTER);
        var part = BuiltInRegistries.BLOCK.get(RETIRED_CRAFTER_PART);
        var item = BuiltInRegistries.ITEM.get(RETIRED_CRAFTER);

        helper.assertTrue(block == Blocks.CRAFTING_TABLE, "arffornia:crafter_block loads as a crafting table, got " + block);
        helper.assertTrue(part == Blocks.AIR, "the Crafter's top part loads as air, got " + part);
        helper.assertTrue(item == Items.CRAFTING_TABLE, "a Crafter item loads as a crafting table, got " + item);
        helper.assertFalse(BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(RETIRED_CRAFTER),
                "no Crafter block entity type is registered any more");
        helper.succeed();
    }

    /** What a chunk saved with a Crafter hands over for its block entity: the retired id must be skipped, not crash. */
    @GameTest(template = PLATFORM)
    public static void aSavedCrafterBlockEntity_isSkippedOnLoad(GameTestHelper helper) {
        CompoundTag saved = new CompoundTag();
        saved.putString("id", RETIRED_CRAFTER.toString());
        saved.putInt("x", 0);
        saved.putInt("y", 0);
        saved.putInt("z", 0);

        BlockEntity loaded = BlockEntity.loadStatic(helper.absolutePos(new BlockPos(2, 1, 2)),
                Blocks.CRAFTING_TABLE.defaultBlockState(), saved, helper.getLevel().registryAccess());

        helper.assertTrue(loaded == null, "the retired Crafter block entity is dropped, got " + loaded);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aCraftingTable_doesNotPayForARetiredCrafterRequirement(GameTestHelper helper) {
        Item retired = SpaceElevatorBlockEntity.requiredItem(RETIRED_CRAFTER.toString());
        Item table = SpaceElevatorBlockEntity.requiredItem("minecraft:crafting_table");

        helper.assertTrue(retired == null, "a requirement for the retired Crafter matches no item, got " + retired);
        helper.assertTrue(table == Items.CRAFTING_TABLE, "a real id still resolves, got " + table);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void noMachineRecipe_namesTheRetiredCrafter(GameTestHelper helper) {
        List<ResourceLocation> stale = helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(RETIRED_MACHINE))
                .map(RecipeHolder::id)
                .toList();

        helper.assertTrue(stale.isEmpty(), "no arffornia:machine recipe runs on the retired Crafter, got " + stale);
        helper.succeed();
    }

    /** A structure saved from a world with a working Crafter, its top part and a chest holding a Crafter item. */
    @GameTest(template = "legacy_crafter")
    public static void aWorldSavedWithACrafter_loadsItAsACraftingTable(GameTestHelper helper) {
        // GameTest places a template one block above its file coordinates: the saved (2, 1, 2) is (2, 2, 2) here.
        BlockPos master = new BlockPos(2, 2, 2);

        helper.assertBlockPresent(Blocks.CRAFTING_TABLE, master);
        helper.assertBlockPresent(Blocks.AIR, master.above());
        ChestBlockEntity chest = helper.getBlockEntity(new BlockPos(0, 2, 0));
        helper.assertTrue(chest.getItem(0).is(Items.CRAFTING_TABLE), "the Crafter item in the chest is a crafting table, got " + chest.getItem(0));
        helper.succeed();
    }

    /**
     * Installs the original under its own id wrapped the way the website datapack writes it (JSON through the codec),
     * then checks that a player is refused before the milestone and gets what the original makes after.
     */
    private static void assertWrapperLocksThenCrafts(GameTestHelper helper, ResourceLocation originalId) {
        MinecraftServer server = helper.getLevel().getServer();
        RecipeHolder<?> original = server.getRecipeManager().byKey(originalId)
                .orElseThrow(() -> new IllegalStateException("missing recipe " + originalId));
        String key = "test/wrapped_" + GameTestIds.next();
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        JsonElement body = Recipe.CODEC.encodeStart(ops, original.value()).getOrThrow();
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("type", "arffornia:staged");
        wrapper.addProperty("gate", "arffornia:milestone/" + key);
        wrapper.add("recipe", body);
        Recipe<?> wrapped = Recipe.CODEC.parse(ops, wrapper).getOrThrow();
        List<ItemStack> grid = gridOf(original.value());
        ItemStack expected = ((CraftingRecipe) original.value()).assemble(
                net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid), helper.getLevel().registryAccess());

        StagedCraftingGameTests.replace(server, Map.of(originalId, (CraftingRecipe) wrapped));
        ServerPlayer player = StagedCraftingGameTests.join(helper, StagedCraftingGameTests.progression(server, 1));
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        ItemStack before;
        ItemStack after;
        try {
            before = StagedCraftingGameTests.fillTable(helper, player, grid).getSlot(0).getItem();
            Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(key), 1));
            after = StagedCraftingGameTests.fillTable(helper, player, grid).getSlot(0).getItem();
        } finally {
            StagedCraftingGameTests.leave(player);
            StagedCraftingGameTests.replace(server, Map.of(originalId, (CraftingRecipe) original.value()));
        }
        helper.assertTrue(wrapped instanceof StagedCraftingRecipe, originalId + " wraps into a staged recipe, got " + wrapped);
        helper.assertTrue(!expected.isEmpty(), originalId + ": the grid built from its ingredients matches the original");
        helper.assertTrue(before.isEmpty(), originalId + " is refused before the milestone, got " + before);
        helper.assertTrue(ItemStack.isSameItemSameComponents(after, expected) && after.getCount() == expected.getCount(),
                originalId + " crafts what the original makes after the milestone: expected " + expected + ", got " + after);
        helper.succeed();
    }

    private static ResourceLocation firstOfSerializer(GameTestHelper helper, String serializer) {
        ResourceLocation wanted = ResourceLocation.parse(serializer);
        return helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> wanted.equals(BuiltInRegistries.RECIPE_SERIALIZER.getKey(holder.value().getSerializer())))
                .map(RecipeHolder::id)
                .sorted()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no " + serializer + " recipe loaded"));
    }

    /** A 3x3 grid that the recipe matches: the first item of each ingredient, laid out by the recipe's shape if it has one. */
    private static List<ItemStack> gridOf(Recipe<?> recipe) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        List<Ingredient> ingredients = recipe.getIngredients();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        for (int index = 0; index < ingredients.size(); index++) {
            Ingredient ingredient = ingredients.get(index);
            if (!ingredient.isEmpty()) {
                grid.set(index / width * 3 + index % width, ingredient.getItems()[0].copy());
            }
        }
        return grid;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }
}
