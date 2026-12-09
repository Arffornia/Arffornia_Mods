package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.common.gui.BackpackContainer;
import net.p3pp3rf1y.sophisticatedbackpacks.common.gui.BackpackContext;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerType;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeWrapper;
import net.p3pp3rf1y.sophisticatedcore.util.NoopStorageWrapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_GRID;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.MILESTONE_KEY;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.installTestRecipes;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.join;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.leave;
import static fr.thegostsniperfr.arffornia.gametest.StagedCraftingGameTests.progression;

/** Sophisticated Backpacks' crafting upgrade (Sophisticated Core), a GameTest pack mod kept out of the holder class. */
final class BackpackGridScenarios {
    private static final int RESULT_SLOT = 9;

    private BackpackGridScenarios() {
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }

    /** The upgrade's own container, as a backpack menu builds it for {@code player}. */
    private static CraftingUpgradeContainer openUpgrade(ServerPlayer player, List<ItemStack> grid) {
        CraftingUpgradeWrapper wrapper = new CraftingUpgradeWrapper(NoopStorageWrapper.INSTANCE, item("sophisticatedbackpacks:crafting_upgrade"), stack -> {
        });
        CraftingUpgradeContainer container = new CraftingUpgradeContainer(player, 0, wrapper, new UpgradeContainerType<>(CraftingUpgradeContainer::new));
        fill(container, grid);
        return container;
    }

    private static void fill(CraftingUpgradeContainer container, List<ItemStack> grid) {
        for (int slot = 0; slot < grid.size(); slot++) {
            container.getSlots().get(slot).set(grid.get(slot).copy());
        }
    }

    private static Slot result(CraftingUpgradeContainer container) {
        return container.getSlots().get(RESULT_SLOT);
    }

    static void lockedUpgradeShowsNothing(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));

        ItemStack shown = result(openUpgrade(player, MILESTONE_GRID)).getItem().copy();

        leave(player);
        helper.assertTrue(shown.isEmpty(), "the backpack crafting upgrade shows nothing for a locked recipe, got " + shown);
        helper.succeed();
    }

    static void unlockedUpgradeShowsTheResult(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));

        Slot result = result(openUpgrade(player, MILESTONE_GRID));
        ItemStack shown = result.getItem().copy();
        boolean mayTake = result.mayPickup(player);

        leave(player);
        helper.assertTrue(shown.is(Items.EMERALD) && mayTake, "the unlocked upgrade shows an emerald that can be taken, got " + shown + " (may take: " + mayTake + ")");
        helper.succeed();
    }

    static void staleResultCannotBeTakenAfterLosingAccess(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        CraftingUpgradeContainer container = openUpgrade(player, MILESTONE_GRID);
        // No re-match: the result slot keeps the emerald matched while the player had access.
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression(server, 1));
        ItemStack stale = result(container).getItem().copy();

        boolean mayTake = result(container).mayPickup(player);

        leave(player);
        helper.assertTrue(stale.is(Items.EMERALD), "setup: the stale result still shows, got " + stale);
        helper.assertFalse(mayTake, "a locked player cannot take the stale backpack result");
        helper.succeed();
    }

    static void openBackpackEmptiesWhenTheTeamLosesTheMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        long team = progression(server, 1, MILESTONE_KEY);
        ServerPlayer player = join(helper, team);
        ItemStack backpack = item("sophisticatedbackpacks:backpack");
        // A backpack gets its storage (and so its upgrade slots) on first use; give it one up front.
        backpack.set(ModCoreDataComponents.STORAGE_UUID.get(), UUID.randomUUID());
        BackpackWrapper.fromStack(backpack).getUpgradeHandler().setStackInSlot(0, item("sophisticatedbackpacks:crafting_upgrade"));
        player.getInventory().setItem(0, backpack);
        BackpackContainer menu = new BackpackContainer(1, player, new BackpackContext.Item("main", 0));
        player.containerMenu = menu;
        CraftingUpgradeContainer crafting = menu.getUpgradeContainers().values().stream()
                .filter(CraftingUpgradeContainer.class::isInstance).map(CraftingUpgradeContainer.class::cast).findFirst().orElseThrow();
        fill(crafting, MILESTONE_GRID);
        boolean shownBefore = result(crafting).getItem().is(Items.EMERALD);

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        ItemStack after = result(crafting).getItem().copy();
        // The upgrade's "next result" button picks from the results it matched last; none may bring the emerald back.
        crafting.selectCraftingResult(0);
        ItemStack afterSelect = result(crafting).getItem().copy();

        player.containerMenu = player.inventoryMenu;
        leave(player);
        helper.assertTrue(shownBefore && after.isEmpty(), "the open backpack re-matches on a loss, got " + after + " (shown before: " + shownBefore + ")");
        helper.assertTrue(afterSelect.isEmpty(), "selecting a result after the loss shows nothing, got " + afterSelect);
        helper.succeed();
    }
}
