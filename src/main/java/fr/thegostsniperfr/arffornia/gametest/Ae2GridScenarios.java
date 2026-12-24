package fr.thegostsniperfr.arffornia.gametest;

import appeng.api.parts.PartHelper;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.crafting.CraftingEvent;
import appeng.helpers.InventoryAction;
import appeng.menu.SlotSemantics;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.CraftingTermSlot;
import appeng.parts.encoding.PatternEncodingTerminalPart;
import appeng.parts.reporting.CraftingTerminalPart;
import fr.thegostsniperfr.arffornia.paths.QuestOutbox;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_GRID;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_KEY;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.installTestRecipes;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.join;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.leave;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.progression;

/** AE2 is a GameTest pack mod; its types stay out of the holder class, which also loads in runs without AE2. */
final class Ae2GridScenarios {
    private static final BlockPos TERMINAL = new BlockPos(2, 1, 2);

    private Ae2GridScenarios() {
    }

    private static CraftingTermMenu openTerminal(GameTestHelper helper, ServerPlayer player, List<ItemStack> grid) {
        CraftingTerminalPart part = PartHelper.setPart(helper.getLevel(), helper.absolutePos(TERMINAL), Direction.NORTH, null, AEParts.CRAFTING_TERMINAL.get());
        CraftingTermMenu menu = new CraftingTermMenu(1, player.getInventory(), part);
        player.containerMenu = menu;
        List<Slot> slots = menu.getSlots(SlotSemantics.CRAFTING_GRID);
        for (int slot = 0; slot < grid.size(); slot++) {
            slots.get(slot).set(grid.get(slot).copy());
        }
        menu.slotsChanged(player.getInventory());
        return menu;
    }

    private static CraftingTermSlot output(CraftingTermMenu menu) {
        return (CraftingTermSlot) menu.getSlots(SlotSemantics.CRAFTING_RESULT).getFirst();
    }

    private static List<Integer> gridCounts(CraftingTermMenu menu) {
        return menu.getSlots(SlotSemantics.CRAFTING_GRID).stream().limit(MILESTONE_GRID.size()).map(slot -> slot.getItem().getCount()).toList();
    }

    private static List<ItemStack> fullStacks() {
        return MILESTONE_GRID.stream().map(stack -> stack.copyWithCount(64)).toList();
    }

    private static void close(ServerPlayer player) {
        player.containerMenu = player.inventoryMenu;
        leave(player);
    }

    static void lockedTerminalShowsNoOutput(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));

        ItemStack shown = output(openTerminal(helper, player, MILESTONE_GRID)).getItem().copy();

        close(player);
        helper.assertTrue(shown.isEmpty(), "the crafting terminal shows nothing for a locked recipe, got " + shown);
        helper.succeed();
    }

    static void unlockedTerminalCraftsOneOfEach(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        CraftingTermMenu menu = openTerminal(helper, player, fullStacks());

        output(menu).doClick(InventoryAction.CRAFT_ITEM, player);
        ItemStack carried = menu.getCarried().copy();
        List<Integer> counts = gridCounts(menu);

        close(player);
        helper.assertTrue(carried.is(Items.EMERALD) && counts.stream().allMatch(count -> count == 63),
                "the unlocked terminal crafts one emerald from one of each, got " + carried + " " + counts);
        helper.succeed();
    }

    static void outputEmptiesWhenTheTeamLosesTheMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        long team = progression(server, 1, MILESTONE_KEY);
        ServerPlayer player = join(helper, team);
        CraftingTermMenu menu = openTerminal(helper, player, MILESTONE_GRID);
        boolean shownBefore = output(menu).getItem().is(Items.EMERALD);

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        ItemStack after = output(menu).getItem().copy();

        close(player);
        helper.assertTrue(shownBefore && after.isEmpty(), "the open terminal re-matches on a loss, got " + after + " (shown before: " + shownBefore + ")");
        helper.succeed();
    }

    static void clickAfterLosingAccessCraftsNothingAndKeepsTheGrid(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        CraftingTermMenu menu = openTerminal(helper, player, fullStacks());
        // No re-match: the output still shows the emerald matched while the player had access.
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression(server, 1));
        ItemStack stale = output(menu).getItem().copy();

        output(menu).doClick(InventoryAction.CRAFT_ITEM, player);
        output(menu).doClick(InventoryAction.CRAFT_SHIFT, player);
        ItemStack carried = menu.getCarried().copy();
        boolean anyEmerald = player.getInventory().contains(new ItemStack(Items.EMERALD));
        List<Integer> counts = gridCounts(menu);

        close(player);
        helper.assertTrue(stale.is(Items.EMERALD), "setup: the stale output still shows, got " + stale);
        helper.assertTrue(carried.isEmpty() && !anyEmerald && counts.stream().allMatch(count -> count == 64),
                "a locked click crafts nothing and keeps every ingredient, got carried " + carried + ", emerald in inventory " + anyEmerald + ", grid " + counts);
        helper.succeed();
    }

    static void patternEncodingOfALockedRecipeStillWorks(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));
        PatternEncodingTerminalPart part = PartHelper.setPart(helper.getLevel(), helper.absolutePos(TERMINAL), Direction.NORTH, null,
                AEParts.PATTERN_ENCODING_TERMINAL.get());
        PatternEncodingTermMenu menu = new PatternEncodingTermMenu(1, player.getInventory(), part);
        player.containerMenu = menu;
        menu.getSlots(SlotSemantics.BLANK_PATTERN).getFirst().set(AEItems.BLANK_PATTERN.stack());
        for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
            menu.getCraftingGridSlots()[slot].set(MILESTONE_GRID.get(slot).copy());
        }

        menu.encode();
        ItemStack encoded = menu.getSlots(SlotSemantics.ENCODED_PATTERN).getFirst().getItem().copy();

        close(player);
        helper.assertTrue(AEItems.CRAFTING_PATTERN.is(encoded), "a locked recipe can still be encoded into a pattern (G1), got " + encoded);
        helper.succeed();
    }

    static void contractCountsWhatTheTerminalMakes(GameTestHelper helper) {
        ServerPlayer player = ContractGameTests.playerWith(helper, ContractGameTests.BREAD, 1000);
        player.getInventory().clearContent();
        CraftingTermMenu menu = openTerminal(helper, player, Collections.nCopies(3, new ItemStack(Items.WHEAT, 64)));

        output(menu).doClick(InventoryAction.CRAFT_ITEM, player);
        output(menu).doClick(InventoryAction.CRAFT_SHIFT, player);
        int made = menu.getCarried().getCount() + player.getInventory().countItem(Items.BREAD);
        long counted = ContractGameTests.counted(player);

        player.containerMenu = player.inventoryMenu;
        ContractGameTests.close(helper, player);
        helper.assertTrue(made == 64 && counted == made, "one loaf, then the other 63, got " + made + " made and " + counted + " counted");
        helper.succeed();
    }

    /** What AE2 announces for each pattern a molecular assembler finishes. */
    static void autocraftingMakesNoShare(GameTestHelper helper) {
        ServerPlayer player = ContractGameTests.playerWith(helper, ContractGameTests.BREAD, 16);

        CraftingEvent.fireAutoCraftingEvent(helper.getLevel(), null, new ItemStack(Items.BREAD, 16), new TransientCraftingContainer(player.inventoryMenu, 3, 3));
        int shares = QuestOutbox.get(player.server).senders().size();

        ContractGameTests.close(helper, player);
        helper.assertTrue(shares == 0, "a machine makes no share, got " + shares);
        helper.succeed();
    }
}
