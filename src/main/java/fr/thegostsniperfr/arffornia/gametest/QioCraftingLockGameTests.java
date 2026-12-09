package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.staged.LockedRecipes;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The milestone lock in Mekanism's QIO crafting windows (dashboard block and portable dashboard) and in the
 * Integrated Terminals crafting tab: a player whose team has not passed the gate takes nothing, by click, shift-click
 * (Mekanism's craft-all) or number key; a craft with no player behind it still passes (decision G1).
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class QioCraftingLockGameTests {
    private static final String PLATFORM = "platform";
    private static final BlockPos DASHBOARD = new BlockPos(2, 1, 2);
    private static final GameProfile AUTOCRAFTER = new GameProfile(UUID.fromString("0b6f3c52-8f3e-4a8e-9d0e-5d1c1f2a7b93"), "arffornia_qio_autocrafter");
    private static final String IT_CRAFTING_TAB = "org.cyclops.integratedterminals.core.terminalstorage.TerminalStorageTabIngredientComponentItemStackCraftingCommon";

    private QioCraftingLockGameTests() {
    }

    /** A staged shapeless recipe of its own per test: {@code count} dead bushes make an emerald once the team did the milestone. */
    private record Lock(String milestoneKey, List<ItemStack> grid, RecipeHolder<CraftingRecipe> holder) {
    }

    private static Lock installLock(MinecraftServer server) {
        long id = GameTestIds.next();
        String key = "test/qio_lock_" + id;
        ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/qio_lock_" + id);
        // A shape no vanilla or pack recipe uses, so the staged recipe is the only match.
        List<ItemStack> grid = List.of(new ItemStack(Items.DEAD_BUSH), new ItemStack(Items.ROTTEN_FLESH), new ItemStack(Items.POISONOUS_POTATO),
                new ItemStack(Items.DEAD_BUSH));
        StagedCraftingRecipe recipe = StagedCraftingRecipe.of(Stages.milestoneStage(key), Map.of("en", "QIO lock", "fr", "Verrou QIO"),
                new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.EMERALD),
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.DEAD_BUSH), Ingredient.of(Items.ROTTEN_FLESH),
                                Ingredient.of(Items.POISONOUS_POTATO), Ingredient.of(Items.DEAD_BUSH))));
        RecipeHolder<CraftingRecipe> holder = new RecipeHolder<>(recipeId, recipe);
        RecipeManager manager = server.getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(existing -> existing.id().getPath().startsWith("test/qio_lock_"));
        recipes.add(holder);
        manager.replaceRecipes(recipes);
        return new Lock(key, grid, holder);
    }

    private static long progression(MinecraftServer server, String... completedKeys) {
        long id = GameTestIds.next();
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(completedKeys), 1));
        return id;
    }

    private static ServerPlayer join(GameTestHelper helper, long progressionId) {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "qio" + GameTestIds.next());
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        TeamManagerImpl teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        if (teams.getTeamForPlayerID(player.getUUID()).isEmpty()) {
            teams.playerLoggedIn(player, player.getUUID(), profile.getName());
        }
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progressionId);
        return player;
    }

    private static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    private static int count(Player player, net.minecraft.world.item.Item item) {
        return player.getInventory().countItem(item);
    }

    private static void requireMekanism(GameTestHelper helper) {
        if (!ModList.get().isLoaded("mekanism")) {
            helper.fail("Mekanism is a GameTest pack mod (gameTestPackMods); it is missing from run/gametest/mods");
        }
    }

    // --- Mekanism QIO dashboard (block) ---

    @GameTest(template = PLATFORM)
    public static void qioDashboard_lockedPlayer_takesNothing_byClickShiftClickOrNumberKey(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        ServerPlayer player = join(helper, progression(server));
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.dashboard(helper, DASHBOARD, player, lock.grid());
        List<ItemStack> before = grid.inputs();

        boolean mayPickup = grid.outputMayBePicked(player);
        ItemStack clicked = grid.click(player);
        grid.shiftClick(player);
        grid.swapToHotbar(player);
        int emeralds = count(player, Items.EMERALD);
        List<ItemStack> after = grid.inputs();

        grid.close(player);
        leave(player);
        helper.assertFalse(mayPickup, "a locked staged result cannot be picked up from the QIO dashboard");
        helper.assertTrue(clicked.isEmpty(), "a click on the locked result gives nothing, got " + clicked);
        helper.assertTrue(emeralds == 0, "shift-click and number key give nothing, got " + emeralds + " emeralds");
        helper.assertTrue(sameStacks(before, after), "the grid keeps its ingredients: before " + before + ", after " + after);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void qioDashboard_unlockedPlayer_craftsByClickAndShiftClick(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        ServerPlayer player = join(helper, progression(server, lock.milestoneKey()));
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.dashboard(helper, DASHBOARD, player, lock.grid());

        ItemStack clicked = grid.click(player);
        QioCraftingScenarios.Grid again = QioCraftingScenarios.dashboard(helper, DASHBOARD.east(), player, lock.grid());
        again.shiftClick(player);
        int emeralds = count(player, Items.EMERALD);

        grid.close(player);
        again.close(player);
        leave(player);
        helper.assertTrue(clicked.is(Items.EMERALD), "the team did the milestone, so a click gives an emerald, got " + clicked);
        helper.assertTrue(emeralds == 1, "and shift-click crafts it into the inventory, got " + emeralds);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void qioDashboard_losingAccessWithTheWindowOpen_neitherDuplicatesNorLosesItems(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        long team = progression(server, lock.milestoneKey());
        ServerPlayer player = join(helper, team);
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.dashboard(helper, DASHBOARD, player, lock.grid());
        boolean mayPickupBefore = grid.outputMayBePicked(player);
        List<ItemStack> before = grid.inputs();

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        ItemStack clicked = grid.click(player);
        grid.shiftClick(player);
        int emeralds = count(player, Items.EMERALD);
        List<ItemStack> after = grid.inputs();

        grid.close(player);
        leave(player);
        helper.assertTrue(mayPickupBefore, "with the milestone the result could be picked up");
        helper.assertTrue(clicked.isEmpty() && emeralds == 0, "after losing it nothing is crafted, got " + clicked + " and " + emeralds + " emeralds");
        helper.assertTrue(sameStacks(before, after), "the grid keeps its ingredients: before " + before + ", after " + after);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void qioDashboard_craftWithNoPlayerBehindIt_passes(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        ServerPlayer machine = FakePlayerFactory.get(helper.getLevel(), AUTOCRAFTER);
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.dashboard(helper, DASHBOARD, machine, lock.grid());

        ItemStack windowOutput = grid.outputWithoutPlayer();
        grid.shiftClick(machine);
        int emeralds = count(machine, Items.EMERALD);

        grid.close(machine);
        machine.getInventory().clearContent();
        helper.assertTrue(windowOutput.is(Items.EMERALD), "the window matches with no player (computers read it), got " + windowOutput);
        helper.assertTrue(emeralds == 1, "a fake player (a machine) crafts the staged recipe, got " + emeralds);
        helper.succeed();
    }

    // --- Mekanism portable QIO dashboard ---

    @GameTest(template = PLATFORM)
    public static void portableQioDashboard_lockedPlayer_takesNothing_byClickOrShiftClick(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        ServerPlayer player = join(helper, progression(server));
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.portable(player, lock.grid());
        List<ItemStack> before = grid.inputs();

        boolean mayPickup = grid.outputMayBePicked(player);
        ItemStack clicked = grid.click(player);
        grid.shiftClick(player);
        int emeralds = count(player, Items.EMERALD);
        List<ItemStack> after = grid.inputs();

        grid.close(player);
        leave(player);
        helper.assertFalse(mayPickup, "a locked staged result cannot be picked up from the portable dashboard");
        helper.assertTrue(clicked.isEmpty() && emeralds == 0, "nothing is crafted, got " + clicked + " and " + emeralds + " emeralds");
        helper.assertTrue(sameStacks(before, after), "the grid keeps its ingredients: before " + before + ", after " + after);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void portableQioDashboard_unlockedPlayer_crafts(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        ServerPlayer player = join(helper, progression(server, lock.milestoneKey()));
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.portable(player, lock.grid());

        ItemStack clicked = grid.click(player);

        grid.close(player);
        leave(player);
        helper.assertTrue(clicked.is(Items.EMERALD), "the team did the milestone, so the portable dashboard gives an emerald, got " + clicked);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void portableQioDashboard_losingAccessWithTheWindowOpen_neitherDuplicatesNorLosesItems(GameTestHelper helper) {
        requireMekanism(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        long team = progression(server, lock.milestoneKey());
        ServerPlayer player = join(helper, team);
        QioCraftingScenarios.Grid grid = QioCraftingScenarios.portable(player, lock.grid());
        boolean mayPickupBefore = grid.outputMayBePicked(player);
        List<ItemStack> before = grid.inputs();

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        ItemStack clicked = grid.click(player);
        grid.shiftClick(player);
        int emeralds = count(player, Items.EMERALD);
        List<ItemStack> after = grid.inputs();

        grid.close(player);
        leave(player);
        helper.assertTrue(mayPickupBefore, "with the milestone the result could be picked up");
        helper.assertTrue(clicked.isEmpty() && emeralds == 0, "after losing it nothing is crafted, got " + clicked + " and " + emeralds + " emeralds");
        helper.assertTrue(sameStacks(before, after), "the grid keeps its ingredients: before " + before + ", after " + after);
        helper.succeed();
    }

    // --- Integrated Terminals crafting tab ---

    @GameTest(template = PLATFORM)
    public static void integratedTerminalsCraftingTab_carriesTheLock(GameTestHelper helper) throws ClassNotFoundException {
        if (!ModList.get().isLoaded("integratedterminals")) {
            helper.fail("Integrated Terminals is a GameTest pack mod (gameTestPackMods); it is missing from run/gametest/mods");
        }

        // Mixin merges the handler into the target class (under a prefixed name) when it applies.
        boolean applied = Arrays.stream(Class.forName(IT_CRAFTING_TAB, true, QioCraftingLockGameTests.class.getClassLoader()).getDeclaredMethods())
                .anyMatch(method -> method.getName().contains("arffornia$recipeForThePlayer"));

        helper.assertTrue(applied, "the Integrated Terminals crafting tab looks its recipe up through the milestone lock");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void terminalLookup_dropsALockedCachedRecipe_forALockedPlayerOnly(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Lock lock = installLock(server);
        ServerPlayer locked = join(helper, progression(server));
        ServerPlayer unlocked = join(helper, progression(server, lock.milestoneKey()));
        ServerPlayer machine = FakePlayerFactory.get(helper.getLevel(), AUTOCRAFTER);
        CraftingInput input = CraftingInput.of(2, 2, lock.grid());
        // Integrated Terminals caches lookups per grid for every player; the cached answer is the playerless match.
        Optional<RecipeHolder<CraftingRecipe>> cached = Optional.of(lock.holder());

        Optional<RecipeHolder<CraftingRecipe>> forLocked = LockedRecipes.craftingRecipeFor(locked, input, helper.getLevel(), cached);
        Optional<RecipeHolder<CraftingRecipe>> forUnlocked = LockedRecipes.craftingRecipeFor(unlocked, input, helper.getLevel(), cached);
        Optional<RecipeHolder<CraftingRecipe>> forMachine = LockedRecipes.craftingRecipeFor(machine, input, helper.getLevel(), cached);

        leave(locked);
        leave(unlocked);
        helper.assertTrue(forLocked.isEmpty(), "a locked player gets no recipe, got " + forLocked);
        helper.assertTrue(forUnlocked.equals(cached), "an unlocked player gets the staged recipe, got " + forUnlocked);
        helper.assertTrue(forMachine.equals(cached), "a fake player passes (G1), got " + forMachine);
        helper.succeed();
    }

    private static boolean sameStacks(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.matches(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }
}
