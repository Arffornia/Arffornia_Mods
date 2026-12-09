package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.blay09.mods.craftingtweaks.CompressType;
import net.blay09.mods.craftingtweaks.network.CompressMessage;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import java.util.List;
import java.util.Map;

import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_KEY;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.fillTable;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.join;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.leave;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.progression;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.replace;

/** Crafting Tweaks' compress key crafts a 3x3 of one item straight from the inventory. A GameTest pack mod kept out of the holder class. */
final class CraftingTweaksScenarios {
    private static final ResourceLocation COMPRESS_RECIPE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/staged_compress");
    /** The first slot of the player's main inventory in a crafting table menu (result, 9 grid slots, then the inventory). */
    private static final int FIRST_INVENTORY_SLOT = 10;

    private CraftingTweaksScenarios() {
    }

    /** Nine dead bushes in a 3x3 make an emerald once the team has done the test milestone. */
    private static void installCompressRecipe(MinecraftServer server) {
        replace(server, Map.of(COMPRESS_RECIPE, StagedCraftingRecipe.of(Stages.milestoneStage(MILESTONE_KEY), Map.of(),
                new ShapedRecipe("", CraftingBookCategory.MISC,
                        ShapedRecipePattern.of(Map.of('d', Ingredient.of(Items.DEAD_BUSH)), "ddd", "ddd", "ddd"), new ItemStack(Items.EMERALD)))));
    }

    /** Presses compress over nine dead bushes with a crafting table open; returns {dead bushes left, emeralds}. */
    private static int[] compressNineBushes(GameTestHelper helper, ServerPlayer player) {
        CraftingMenu menu = fillTable(helper, player, List.of());
        player.containerMenu = menu;
        player.getInventory().setItem(9, new ItemStack(Items.DEAD_BUSH, 9));

        CompressMessage.handle(player, new CompressMessage(FIRST_INVENTORY_SLOT, CompressType.COMPRESS_STACK));

        int bushes = player.getInventory().countItem(Items.DEAD_BUSH);
        int emeralds = player.getInventory().countItem(Items.EMERALD);
        player.containerMenu = player.inventoryMenu;
        return new int[]{bushes, emeralds};
    }

    static void compressDoesNotCraftALockedRecipe(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installCompressRecipe(server);
        ServerPlayer player = join(helper, progression(server, 1));

        int[] after = compressNineBushes(helper, player);

        leave(player);
        helper.assertTrue(after[0] == 9 && after[1] == 0, "compress crafts nothing while locked, got " + after[0] + " dead bushes and " + after[1] + " emeralds");
        helper.succeed();
    }

    static void compressCraftsOnceUnlocked(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installCompressRecipe(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));

        int[] after = compressNineBushes(helper, player);

        leave(player);
        helper.assertTrue(after[0] == 0 && after[1] == 1, "compress crafts the unlocked recipe, got " + after[0] + " dead bushes and " + after[1] + " emeralds");
        helper.succeed();
    }
}
