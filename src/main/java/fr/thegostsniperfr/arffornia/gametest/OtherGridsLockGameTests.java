package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_GRID;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_KEY;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_RECIPE;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.PLATFORM;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.fillTable;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.installTestRecipes;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.join;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.leave;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.progression;

/**
 * The milestone lock in other mods' player crafting grids (#187, owner decision 2026-12-09): the AE2 crafting terminal,
 * the Sophisticated Backpacks crafting upgrade, the Refined Storage crafting grid and Crafting Tweaks' compress refuse a
 * locked player, and so does AE2 pattern encoding (owner decision 2026-12-23). Each mod's code lives in its own scenario class, since this holder
 * also loads in dev runs without those mods.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class OtherGridsLockGameTests {
    private OtherGridsLockGameTests() {
    }

    @GameTest(template = PLATFORM)
    public static void anyResultSlot_refusesALockedPlayer_whenTheResultCameFromALockedRecipe(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));
        List<ItemStack> fullStacks = MILESTONE_GRID.stream().map(stack -> stack.copyWithCount(64)).toList();
        CraftingMenu menu = fillTable(helper, player, fullStacks);
        // What a grid that matches without a player (Refined Storage) or before a loss of access leaves in its result slot.
        menu.getSlot(0).set(new ItemStack(Items.EMERALD));

        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        ItemStack carried = menu.getCarried().copy();
        boolean anyEmerald = player.getInventory().contains(new ItemStack(Items.EMERALD));
        List<Integer> counts = new ArrayList<>();
        for (int slot = 0; slot < fullStacks.size(); slot++) {
            counts.add(menu.getSlot(1 + slot).getItem().getCount());
        }

        leave(player);
        helper.assertTrue(carried.isEmpty() && !anyEmerald && counts.stream().allMatch(count -> count == 64),
                "a locked player takes nothing and keeps every ingredient, got carried " + carried + ", emerald in inventory " + anyEmerald + ", grid " + counts);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anyResultSlot_letsAnUnlockedPlayerAndAFakePlayerTakeIt(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        CraftingMenu menu = fillTable(helper, player, MILESTONE_GRID);

        boolean playerMayTake = menu.getSlot(0).mayPickup(player);
        boolean machineMayTake = menu.getSlot(0).mayPickup(FakePlayerFactory.getMinecraft(helper.getLevel()));

        leave(player);
        helper.assertTrue(playerMayTake && machineMayTake, "unlocked player may take: " + playerMayTake + ", fake player may take: " + machineMayTake);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aResultSlotWithoutACraftingGrid_letsThePlayerTake_insteadOfThrowing(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));
        ResultContainer container = new ResultContainer();
        container.setItem(0, new ItemStack(Items.EMERALD));
        ResultSlot slot = new ResultSlot(player, null, container, 0, 0, 0);

        boolean mayTake;
        try {
            mayTake = slot.mayPickup(player);
        } finally {
            leave(player);
        }

        helper.assertTrue(mayTake, "a result slot with no grid behind it is not judged");
        helper.succeed();
    }

    /** The client seam of the AE2 terminal: what it hides from the output it matched without a player. */
    @GameTest(template = PLATFORM)
    public static void clientOutput_hidesOnlyAStagedRecipeTheSyncedProgressionHasNotUnlocked(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        RecipeHolder<?> staged = server.getRecipeManager().byKey(MILESTONE_RECIPE).orElseThrow();
        RecipeHolder<?> plain = server.getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("crafting_table")).orElseThrow();
        ProgressionSnapshot locked = new ProgressionSnapshot(GameTestIds.next(), Set.of(), null, false, Set.of(), 1);
        ProgressionSnapshot unlocked = new ProgressionSnapshot(GameTestIds.next(), Set.of(), null, false, Set.of(MILESTONE_KEY), 1);

        boolean hidesLocked = StagedCraftingRecipe.hiddenOnClient(staged, locked);
        boolean hidesUnlocked = StagedCraftingRecipe.hiddenOnClient(staged, unlocked);
        boolean hidesPlain = StagedCraftingRecipe.hiddenOnClient(plain, locked);
        boolean hidesNone = StagedCraftingRecipe.hiddenOnClient(null, locked);

        helper.assertTrue(hidesLocked && !hidesUnlocked && !hidesPlain && !hidesNone,
                "hidden: locked " + hidesLocked + ", unlocked " + hidesUnlocked + ", plain recipe " + hidesPlain + ", no recipe " + hidesNone);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void ae2CraftingTerminal_showsNoOutput_whenTheMilestoneIsLocked(GameTestHelper helper) {
        Ae2GridScenarios.lockedTerminalShowsNoOutput(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2CraftingTerminal_craftsOneOfEach_onceTheTeamHasTheMilestone(GameTestHelper helper) {
        Ae2GridScenarios.unlockedTerminalCraftsOneOfEach(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2CraftingTerminal_outputEmpties_whenTheTeamLosesTheMilestone(GameTestHelper helper) {
        Ae2GridScenarios.outputEmptiesWhenTheTeamLosesTheMilestone(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2CraftingTerminal_clickAfterLosingAccess_craftsNothingAndKeepsTheGrid(GameTestHelper helper) {
        Ae2GridScenarios.clickAfterLosingAccessCraftsNothingAndKeepsTheGrid(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2PatternEncoding_refusesALockedRecipe_saysWhy_andKeepsThePatterns(GameTestHelper helper) {
        Ae2GridScenarios.patternEncodingRefusesALockedRecipe(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2PatternEncoding_encodes_onceTheTeamHasTheMilestone(GameTestHelper helper) {
        Ae2GridScenarios.patternEncodingWorksOnceUnlocked(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2PatternEncoding_refuses_whenTheTeamLostTheMilestoneWithTheTerminalOpen(GameTestHelper helper) {
        Ae2GridScenarios.patternEncodingRefusesAfterLosingAccess(helper);
    }

    @GameTest(template = PLATFORM)
    public static void ae2ExistingPattern_stillDecodesAndCrafts_whileTheRecipeIsLocked(GameTestHelper helper) {
        Ae2GridScenarios.existingPatternStillCrafts(helper);
    }

    @GameTest(template = PLATFORM)
    public static void backpackCraftingUpgrade_showsNothing_whenTheMilestoneIsLocked(GameTestHelper helper) {
        BackpackGridScenarios.lockedUpgradeShowsNothing(helper);
    }

    @GameTest(template = PLATFORM)
    public static void backpackCraftingUpgrade_showsTheResult_onceTheTeamHasTheMilestone(GameTestHelper helper) {
        BackpackGridScenarios.unlockedUpgradeShowsTheResult(helper);
    }

    @GameTest(template = PLATFORM)
    public static void backpackCraftingUpgrade_staleResultCannotBeTaken_afterLosingAccess(GameTestHelper helper) {
        BackpackGridScenarios.staleResultCannotBeTakenAfterLosingAccess(helper);
    }

    @GameTest(template = PLATFORM)
    public static void backpackCraftingUpgrade_openBackpackEmpties_whenTheTeamLosesTheMilestone(GameTestHelper helper) {
        BackpackGridScenarios.openBackpackEmptiesWhenTheTeamLosesTheMilestone(helper);
    }

    @GameTest(template = PLATFORM)
    public static void refinedStorageCraftingGrid_lockedPlayerTakesNothing_andTheGridKeepsItsItems(GameTestHelper helper) {
        RefinedStorageGridScenarios.lockedPlayerCannotTakeTheSharedResult(helper);
    }

    @GameTest(template = PLATFORM)
    public static void refinedStorageCraftingGrid_unlockedPlayerTakesTheResult(GameTestHelper helper) {
        RefinedStorageGridScenarios.unlockedPlayerTakesTheResult(helper);
    }

    @GameTest(template = PLATFORM)
    public static void craftingTweaksCompress_craftsNothing_whenTheRecipeIsLocked(GameTestHelper helper) {
        CraftingTweaksScenarios.compressDoesNotCraftALockedRecipe(helper);
    }

    @GameTest(template = PLATFORM)
    public static void craftingTweaksCompress_crafts_onceTheTeamHasTheMilestone(GameTestHelper helper) {
        CraftingTweaksScenarios.compressCraftsOnceUnlocked(helper);
    }
}
