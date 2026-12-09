package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsJoin;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedRecipeSerializer;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;


/**
 * The milestone lock (L2, machines plan v2): an {@code arffornia:staged} crafting recipe refuses a player whose team has
 * not passed its gate, in the crafting table, and lets every craft without a player through (decision G1).
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class StagedCraftingGameTests {
    static final String PLATFORM = "platform";
    private static final String WATER_WHEEL_BATCH = "staged_water_wheel";
    private static final BlockPos TABLE = new BlockPos(2, 1, 2);
    private static final GameProfile AUTOCRAFTER = new GameProfile(UUID.fromString("5f1d7a1e-0c2b-4f43-9a51-7e0d3c2b9a10"), "arffornia_autocrafter");
    static final String MILESTONE_KEY = "test/staged_lock";
    private static final ResourceLocation MILESTONE_RECIPE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/staged_milestone");
    private static final ResourceLocation STAGE_RECIPE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/staged_stage");
    /** Shapeless: two dead bushes and a poisonous potato make an emerald once the team has done {@link #MILESTONE_KEY}. */
    static final List<ItemStack> MILESTONE_GRID = List.of(new ItemStack(Items.DEAD_BUSH), new ItemStack(Items.DEAD_BUSH),
            new ItemStack(Items.POISONOUS_POTATO));
    /** Shaped: a row of three poisonous potatoes makes a gold nugget from stage 2. */
    private static final List<ItemStack> STAGE_GRID = List.of(new ItemStack(Items.POISONOUS_POTATO), new ItemStack(Items.POISONOUS_POTATO),
            new ItemStack(Items.POISONOUS_POTATO));

    private StagedCraftingGameTests() {
    }

    static void installTestRecipes(MinecraftServer server) {
        StagedCraftingRecipe milestone = StagedCraftingRecipe.of(Stages.milestoneStage(MILESTONE_KEY), Map.of("en", "Test lock", "fr", "Verrou de test"),
                new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.EMERALD),
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.DEAD_BUSH), Ingredient.of(Items.DEAD_BUSH), Ingredient.of(Items.POISONOUS_POTATO))));
        StagedCraftingRecipe stage = StagedCraftingRecipe.of(Stages.stage(2), Map.of(),
                new ShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(Map.of('p', Ingredient.of(Items.POISONOUS_POTATO)), "ppp"),
                        new ItemStack(Items.GOLD_NUGGET)));
        replace(server, Map.of(MILESTONE_RECIPE, milestone, STAGE_RECIPE, stage));
    }

    static void replace(MinecraftServer server, Map<ResourceLocation, CraftingRecipe> byId) {
        RecipeManager manager = server.getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> byId.containsKey(holder.id()));
        byId.forEach((id, recipe) -> recipes.add(new RecipeHolder<>(id, recipe)));
        manager.replaceRecipes(recipes);
    }

    static ServerPlayer join(GameTestHelper helper, long progressionId) {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "staged" + GameTestIds.next());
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

    static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    static long progression(MinecraftServer server, int openStage, String... completedKeys) {
        long id = GameTestIds.next();
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(completedKeys), openStage));
        return id;
    }

    static CraftingMenu fillTable(GameTestHelper helper, Player player, List<ItemStack> grid) {
        CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(TABLE)));
        for (int slot = 0; slot < grid.size(); slot++) {
            menu.getSlot(1 + slot).set(grid.get(slot).copy());
        }
        return menu;
    }

    /** What the crafting table's output slot shows for {@code player} with {@code grid} laid out left to right, top to bottom. */
    private static ItemStack craftByHand(GameTestHelper helper, Player player, List<ItemStack> grid) {
        return fillTable(helper, player, grid).getSlot(0).getItem();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_refusesPlayer_whenTeamHasNotDoneMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));

        ItemStack output = craftByHand(helper, player, MILESTONE_GRID);

        leave(player);
        helper.assertTrue(output.isEmpty(), "a locked recipe gives nothing in the crafting table, got " + output);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_craftsForPlayer_onceTeamHasDoneMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));

        ItemStack output = craftByHand(helper, player, MILESTONE_GRID);

        leave(player);
        helper.assertTrue(output.is(Items.EMERALD), "the milestone is done, so the crafting table gives an emerald, got " + output);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_unlocksForEveryTeamMember_whenTheTeamDidTheMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        long team = progression(server, 1);
        ServerPlayer owner = join(helper, team);
        ServerPlayer mate = join(helper, team);
        FTBTeamsJoin.Result joined = FTBTeamsJoin.join(owner, mate);
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(MILESTONE_KEY), 1));

        ItemStack mateOutput = craftByHand(helper, mate, MILESTONE_GRID);

        leave(owner);
        leave(mate);
        helper.assertTrue(joined == FTBTeamsJoin.Result.JOINED, "party joined, got " + joined);
        helper.assertTrue(mateOutput.is(Items.EMERALD), "a team member crafts with the team's milestone, got " + mateOutput);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_refusesPlayer_inTheInventoryGrid(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));

        for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
            player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START + slot).set(MILESTONE_GRID.get(slot).copy());
        }
        ItemStack output = player.inventoryMenu.getSlot(InventoryMenu.RESULT_SLOT).getItem();

        leave(player);
        helper.assertTrue(output.isEmpty(), "the 2x2 grid is locked too, got " + output);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_shiftClickOnLockedOutput_givesNothing(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1));
        CraftingMenu menu = fillTable(helper, player, MILESTONE_GRID);

        ItemStack moved = menu.quickMoveStack(player, 0);
        boolean anyEmerald = player.getInventory().contains(new ItemStack(Items.EMERALD));

        leave(player);
        helper.assertTrue(moved.isEmpty() && !anyEmerald, "shift-click crafts nothing while locked, got " + moved);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_openGridShowsTheResult_whenTheTeamDeliversTheMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        long team = progression(server, 1);
        ServerPlayer player = join(helper, team);
        CraftingMenu menu = fillTable(helper, player, MILESTONE_GRID);
        player.containerMenu = menu;

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(MILESTONE_KEY), 1));
        ItemStack output = menu.getSlot(0).getItem();

        player.containerMenu = player.inventoryMenu;
        leave(player);
        helper.assertTrue(output.is(Items.EMERALD), "the open table re-matches on unlock, got " + output);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_takingAResultAfterLosingAccess_takesNothingAndKeepsTheGrid(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        List<ItemStack> fullStacks = MILESTONE_GRID.stream().map(stack -> stack.copyWithCount(64)).toList();
        CraftingMenu menu = fillTable(helper, player, fullStacks);
        // No re-match: the output still shows the emerald matched while the player had access.
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression(server, 1));

        menu.clicked(0, 0, ClickType.PICKUP, player);
        ItemStack carried = menu.getCarried().copy();
        List<Integer> counts = new ArrayList<>();
        for (int slot = 0; slot < fullStacks.size(); slot++) {
            counts.add(menu.getSlot(1 + slot).getItem().getCount());
        }

        leave(player);
        // The result slot refuses the pickup (#187), so neither a free craft nor a doubled grid (#180 review) can happen.
        helper.assertTrue(carried.isEmpty() && counts.stream().allMatch(count -> count == 64),
                "a locked player takes nothing and keeps every ingredient, got carried " + carried + ", grid " + counts);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_openTableEmpties_whenTheTeamLosesTheMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        long team = progression(server, 1, MILESTONE_KEY);
        ServerPlayer player = join(helper, team);
        CraftingMenu menu = fillTable(helper, player, MILESTONE_GRID);
        player.containerMenu = menu;
        boolean shownBefore = menu.getSlot(0).getItem().is(Items.EMERALD);

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        ItemStack output = menu.getSlot(0).getItem();

        player.containerMenu = player.inventoryMenu;
        leave(player);
        helper.assertTrue(shownBefore && output.isEmpty(), "the open table re-matches on a loss, got " + output + " (shown before: " + shownBefore + ")");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void stagedRecipe_openTableEmpties_whenThePlayerMovesToAnotherProgression(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        // A ticking player closes a crafting menu out of reach of its table, which would empty the grid on its own.
        helper.setBlock(TABLE, Blocks.CRAFTING_TABLE);
        ServerPlayer player = join(helper, progression(server, 1, MILESTONE_KEY));
        BlockPos standing = helper.absolutePos(TABLE.east());
        player.teleportTo(helper.getLevel(), standing.getX() + 0.5, standing.getY(), standing.getZ() + 0.5, 0, 0);
        CraftingMenu menu = fillTable(helper, player, MILESTONE_GRID);
        player.containerMenu = menu;
        boolean shownBefore = menu.getSlot(0).getItem().is(Items.EMERALD);
        // The website names the new progression but cannot be read for it, so no store() runs: only the player refresh can re-match.
        long other = GameTestIds.next();
        ProgressionBackends.fake().linkPlayer(player.getUUID(), other).forgetProgression(other);

        AtomicReference<ItemStack> afterRefresh = new AtomicReference<>();

        Progressions.refreshPlayer(player).thenRun(() -> afterRefresh.set(menu.getSlot(0).getItem().copy()));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(afterRefresh.get() != null, "the refresh has not finished"))
                .thenExecute(() -> {
                    player.containerMenu = player.inventoryMenu;
                    leave(player);
                    helper.assertTrue(shownBefore && afterRefresh.get().isEmpty(), "the open table re-matches on a team change, got " + afterRefresh.get() + " (shown before: " + shownBefore + ")");
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_inventoryGridEmpties_whenAccessIsLostWithAnotherMenuOpen(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        long team = progression(server, 1, MILESTONE_KEY);
        ServerPlayer player = join(helper, team);
        for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
            player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START + slot).set(MILESTONE_GRID.get(slot).copy());
        }
        boolean shownBefore = player.inventoryMenu.getSlot(InventoryMenu.RESULT_SLOT).getItem().is(Items.EMERALD);
        player.containerMenu = ChestMenu.threeRows(1, player.getInventory());

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        ItemStack output = player.inventoryMenu.getSlot(InventoryMenu.RESULT_SLOT).getItem();

        player.containerMenu = player.inventoryMenu;
        leave(player);
        helper.assertTrue(shownBefore && output.isEmpty(), "the 2x2 grid re-matches behind another menu, got " + output + " (shown before: " + shownBefore + ")");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void stagedRecipe_inventoryGridShowsTheResult_whenTheSandboxDeliversTheMilestone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer player = TutorialPlotGameTests.equipped(helper);
        Tutorials.begin(player, TutorialPlotGameTests.instanced(TutorialPlotGameTests.WAIT_FOREVER, "[]").id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialPlotGameTests.inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    for (int slot = 0; slot < MILESTONE_GRID.size(); slot++) {
                        player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START + slot).set(MILESTONE_GRID.get(slot).copy());
                    }
                    boolean lockedBefore = player.inventoryMenu.getSlot(InventoryMenu.RESULT_SLOT).getItem().isEmpty();

                    TutorialSandbox.deliver(player, MILESTONE_KEY);
                    ItemStack output = player.inventoryMenu.getSlot(InventoryMenu.RESULT_SLOT).getItem();

                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    TutorialPlotGameTests.leaveServer(player);
                    helper.assertTrue(lockedBefore && output.is(Items.EMERALD), "a sandbox delivery re-matches the grid, got " + output + " (locked before: " + lockedBefore + ")");
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_staysLockedForAnotherTeam(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer done = join(helper, progression(server, 1, MILESTONE_KEY));
        ServerPlayer other = join(helper, progression(server, 1));

        ItemStack otherOutput = craftByHand(helper, other, MILESTONE_GRID);

        leave(done);
        leave(other);
        helper.assertTrue(otherOutput.isEmpty(), "another team's milestone does not unlock it, got " + otherOutput);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_passes_whenNoPlayerCrafts(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        CraftingInput input = CraftingInput.of(3, 1, MILESTONE_GRID.stream().map(ItemStack::copy).toList());

        var crafterBlock = CrafterBlock.getPotentialResults(helper.getLevel(), input);
        var lookup = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        ItemStack fakePlayerOutput = craftByHand(helper, FakePlayerFactory.get(helper.getLevel(), AUTOCRAFTER), MILESTONE_GRID);

        helper.assertTrue(crafterBlock.map(RecipeHolder::id).filter(MILESTONE_RECIPE::equals).isPresent(),
                "the vanilla Crafter (no player) crafts a staged recipe, got " + crafterBlock);
        helper.assertTrue(lookup.map(RecipeHolder::id).filter(MILESTONE_RECIPE::equals).isPresent(),
                "a lookup without a player (Create mechanical crafter, AE2) matches, got " + lookup);
        helper.assertTrue(fakePlayerOutput.is(Items.EMERALD), "a fake player is a machine and passes, got " + fakePlayerOutput);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_refusesPlayer_whileItsStageIsClosed(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        installTestRecipes(server);
        ServerPlayer early = join(helper, progression(server, 1, MILESTONE_KEY));
        ServerPlayer later = join(helper, progression(server, 2));

        ItemStack earlyOutput = craftByHand(helper, early, STAGE_GRID);
        ItemStack laterOutput = craftByHand(helper, later, STAGE_GRID);

        leave(early);
        leave(later);
        helper.assertTrue(earlyOutput.isEmpty(), "a stage 2 keystone stays locked at stage 1, got " + earlyOutput);
        helper.assertTrue(laterOutput.is(Items.GOLD_NUGGET), "stage 2 open: crafted, got " + laterOutput);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stagedRecipe_roundTripsThroughItsJsonCodec(GameTestHelper helper) {
        installTestRecipes(helper.getLevel().getServer());
        var json = JsonParser.parseString("""
                {"type": "arffornia:staged", "gate": "arffornia:milestone/tutorial/first_power",
                 "title": {"en": "First power", "fr": "Première énergie"},
                 "recipe": {"type": "minecraft:crafting_shaped", "pattern": ["pp"], "key": {"p": {"item": "minecraft:oak_planks"}},
                            "result": {"id": "minecraft:stick", "count": 3}}}""");
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);

        var decoded = StagedRecipeSerializer.CODEC.codec().parse(ops, json.getAsJsonObject()).getOrThrow();
        var refused = StagedRecipeSerializer.CODEC.codec().parse(ops, JsonParser.parseString(
                "{\"gate\": \"arffornia:everything\", \"recipe\": {\"type\": \"minecraft:crafting_shapeless\", \"ingredients\": [{\"item\": \"minecraft:dirt\"}], \"result\": {\"id\": \"minecraft:stick\"}}}"));

        helper.assertTrue(decoded instanceof ShapedRecipe shaped && shaped.getWidth() == 2, "a shaped inner recipe stays shaped for the recipe book, got " + decoded);
        helper.assertTrue(decoded.gate().equals("arffornia:milestone/tutorial/first_power"), "gate kept, got " + decoded.gate());
        helper.assertTrue(refused.error().isPresent(), "an unknown gate is refused at load");
        helper.succeed();
    }

    /** The owner's example: Create's own Water Wheel recipe, locked by First power, made by hand once the team delivered it. */
    @GameTest(template = PLATFORM, batch = WATER_WHEEL_BATCH)
    public static void waterWheel_craftsByHand_onlyAfterFirstPower(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Item waterWheel = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "water_wheel"));
        RecipeHolder<CraftingRecipe> original = server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> holder.value().getResultItem(helper.getLevel().registryAccess()).is(waterWheel))
                .filter(holder -> holder.value() instanceof ShapedRecipe)
                .findFirst().orElseThrow(() -> new IllegalStateException("Create's water wheel recipe is missing"));
        ShapedRecipe shaped = (ShapedRecipe) original.value();
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        for (int row = 0; row < shaped.getHeight(); row++) {
            for (int column = 0; column < shaped.getWidth(); column++) {
                Ingredient ingredient = shaped.getIngredients().get(row * shaped.getWidth() + column);
                grid.set(row * 3 + column, ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copy());
            }
        }
        replace(server, Map.of(original.id(), StagedCraftingRecipe.of(Stages.milestoneStage("tutorial/first_power"),
                Map.of("en", "First power", "fr", "Première énergie"), shaped)));
        ServerPlayer player = join(helper, progression(server, 1));
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);

        ItemStack before;
        ItemStack after;
        try {
            before = craftByHand(helper, player, grid);
            Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of("tutorial/first_power"), 1));
            after = craftByHand(helper, player, grid);
        } finally {
            leave(player);
            replace(server, Map.of(original.id(), original.value()));
        }
        helper.assertTrue(before.isEmpty(), "no Water Wheel before First power, got " + before);
        helper.assertTrue(after.is(waterWheel), "the Water Wheel is crafted by hand after First power, got " + after);
        helper.succeed();
    }
}
