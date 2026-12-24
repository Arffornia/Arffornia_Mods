package fr.thegostsniperfr.arffornia.gametest;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.helpers.InventoryAction;
import appeng.menu.SlotSemantics;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.CraftingTermSlot;
import appeng.parts.encoding.EncodingMode;
import appeng.parts.encoding.PatternEncodingTerminalPart;
import appeng.parts.reporting.CraftingTerminalPart;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;

import java.util.ArrayList;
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

    private static PatternEncodingTermMenu openPatternTerminal(GameTestHelper helper, ServerPlayer player) {
        PatternEncodingTerminalPart part = PartHelper.setPart(helper.getLevel(), helper.absolutePos(TERMINAL), Direction.NORTH, null,
                AEParts.PATTERN_ENCODING_TERMINAL.get());
        PatternEncodingTermMenu menu = new PatternEncodingTermMenu(1, player.getInventory(), part);
        player.containerMenu = menu;
        menu.getSlots(SlotSemantics.BLANK_PATTERN).getFirst().set(AEItems.BLANK_PATTERN.stack());
        for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
            menu.getCraftingGridSlots()[slot].set(MILESTONE_GRID.get(slot).copy());
        }
        return menu;
    }

    private static Slot encoded(PatternEncodingTermMenu menu) {
        return menu.getSlots(SlotSemantics.ENCODED_PATTERN).getFirst();
    }

    static void patternEncodingRefusesALockedRecipe(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));
        PatternEncodingTermMenu menu = openPatternTerminal(helper, player);
        ItemStack earlier = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.DIRT), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.STONE), 1)));

        menu.encode();
        ItemStack encodedFromBlank = encoded(menu).getItem().copy();
        encoded(menu).set(earlier.copy());
        // A pattern put in the slot loads its own contents and mode into the terminal.
        menu.setMode(EncodingMode.CRAFTING);
        menu.broadcastChanges();
        for (int slot = 0; slot < menu.getCraftingGridSlots().length; slot++) {
            menu.getCraftingGridSlots()[slot].set(slot < MILESTONE_GRID.size() ? MILESTONE_GRID.get(slot).copy() : ItemStack.EMPTY);
        }
        menu.encode();
        ItemStack kept = encoded(menu).getItem().copy();
        int blanks = menu.getSlots(SlotSemantics.BLANK_PATTERN).getFirst().getItem().getCount();
        List<TranslatableContents> reasons = ClientPackets.vanillaSentTo(player, ClientboundSystemChatPacket.class)
                .map(line -> line.content().getContents()).filter(TranslatableContents.class::isInstance).map(TranslatableContents.class::cast)
                .filter(line -> line.getKey().equals("chat.arffornia.ae2.pattern_locked")).toList();

        close(player);
        helper.assertTrue(encodedFromBlank.isEmpty() && blanks == 1, "no pattern is written and the blank stays, got " + encodedFromBlank + ", blanks " + blanks);
        helper.assertTrue(ItemStack.isSameItemSameComponents(kept, earlier), "the pattern already in the slot is not wiped, got " + kept);
        helper.assertTrue(reasons.size() == 2, "each refusal says why, got " + reasons);
        helper.assertTrue(reasons.getFirst().getArgs()[1] instanceof Component why && why.getContents() instanceof TranslatableContents named
                && named.getKey().equals("gui.arffornia.staged.locked_milestone") && named.getArgs()[0] instanceof Component goal
                && goal.getString().equals("Test lock"), "the reason names the goal to deliver, got " + reasons.getFirst());
        helper.succeed();
    }

    static void patternEncodingWorksOnceUnlocked(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        PatternEncodingTermMenu menu = openPatternTerminal(helper, player);

        menu.encode();
        ItemStack encoded = encoded(menu).getItem().copy();

        close(player);
        helper.assertTrue(AEItems.CRAFTING_PATTERN.is(encoded), "an unlocked recipe is encoded, got " + encoded);
        helper.succeed();
    }

    static void patternEncodingRefusesAfterLosingAccess(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        PatternEncodingTermMenu menu = openPatternTerminal(helper, player);
        menu.encode();
        boolean encodedBefore = AEItems.CRAFTING_PATTERN.is(encoded(menu).getItem());
        encoded(menu).set(ItemStack.EMPTY);
        menu.getSlots(SlotSemantics.BLANK_PATTERN).getFirst().set(AEItems.BLANK_PATTERN.stack());

        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression(server, 1));
        menu.encode();
        ItemStack after = encoded(menu).getItem().copy();

        close(player);
        helper.assertTrue(encodedBefore, "setup: the unlocked team encodes");
        helper.assertTrue(after.isEmpty(), "the recipe the terminal remembered is judged again, got " + after);
        helper.succeed();
    }

    static void existingPatternStillCrafts(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        PatternEncodingTermMenu menu = openPatternTerminal(helper, player);
        menu.encode();
        ItemStack pattern = encoded(menu).getItem().copy();

        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression(server, 1));
        IPatternDetails details = PatternDetailsHelper.decodePattern(pattern, helper.getLevel());
        List<ItemStack> grid = new ArrayList<>(MILESTONE_GRID);
        while (grid.size() < 9) {
            grid.add(ItemStack.EMPTY);
        }
        ItemStack made = details instanceof IMolecularAssemblerSupportedPattern crafting ? crafting.assemble(CraftingInput.of(3, 3, grid), helper.getLevel()) : ItemStack.EMPTY;

        close(player);
        helper.assertTrue(made.is(Items.EMERALD), "AE2's machines pass the lock (D8), got " + made);
        helper.succeed();
    }
}
