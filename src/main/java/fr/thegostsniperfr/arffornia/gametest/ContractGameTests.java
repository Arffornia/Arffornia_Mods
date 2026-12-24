package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.contract.Contracts;
import fr.thegostsniperfr.arffornia.contract.ContractsClient;
import fr.thegostsniperfr.arffornia.contract.InMemoryContractsClient;
import fr.thegostsniperfr.arffornia.contract.InMemoryContractsClient.Trouble;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.paths.QuestOutbox;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** The contract of the week: only what a player does by hand counts, and each share reaches the website once. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ContractGameTests {
    private static final String BATCH = "contracts";
    static final String BREAD = "{\"trigger\": \"item_crafted\", \"item\": \"minecraft:bread\", \"count\": true}";
    private static final String PAPER = "{\"trigger\": \"item_crafted\", \"item\": \"minecraft:paper\", \"count\": true}";
    static final String ZOMBIES = "{\"trigger\": \"entity_killed\", \"entity\": \"minecraft:zombie\", \"count\": true}";

    private ContractGameTests() {
    }

    static InMemoryContractsClient website() {
        return (InMemoryContractsClient) Contracts.client();
    }

    /** A contract of 20 shares, 10 at most for one player. */
    static ServerPlayer playerWith(GameTestHelper helper, String criteria, int target) {
        open(helper, 20, target, criteria);
        return playerOn(helper);
    }

    private static void open(GameTestHelper helper, int goal, int target, String criteria) {
        website().reset();
        website().open(GameTestIds.next(), goal, target, criteria);
        comeBack(helper.getLevel().getServer());
    }

    /** The website falls silent, then answers: what waited leaves at once. */
    private static void comeBack(MinecraftServer server) {
        website().behave(Trouble.DOWN);
        Contracts.refresh(server);
        website().behave(Trouble.NONE);
        Contracts.refresh(server);
    }

    static void close(GameTestHelper helper, ServerPlayer... players) {
        closeContract(helper.getLevel());
        Arrays.stream(players).forEach(player -> leaveServer(player));
    }

    @AfterBatch(batch = BATCH)
    public static void closeContract(ServerLevel level) {
        website().reset();
        comeBack(level.getServer());
        Contracts.onRewardWaiting(player -> {
        });
    }

    private static void bake(ServerPlayer player, int loaves) {
        TriggerBus.fire(player, TriggerEvent.of("item_crafted", Map.of("item", "minecraft:bread")).withAmount(loaves));
    }

    static long counted(ServerPlayer player) {
        return QuestOutbox.get(player.server).tally(player.getUUID()).count();
    }

    static int sent(ServerPlayer player) {
        return website().received(player.getUUID()).size();
    }

    private static List<QuestOutbox.Entry> unsent(ServerPlayer player) {
        return QuestOutbox.get(player.server).of(player.getUUID());
    }

    private static List<UUID> numbers(ServerPlayer player) {
        return website().received(player.getUUID()).stream().map(ContractsClient.Delivery::id).toList();
    }

    private static List<String> toasts(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundAchievementToastPacket.class).filter(toast -> toast.kind() == ClientboundAchievementToastPacket.Kind.CONTRACT)
                .map(toast -> toast.title().getString()).toList();
    }

    private static List<String> chat(ServerPlayer player) {
        player.connection.getConnection().flushChannel();
        return ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().stream()
                .filter(ClientboundSystemChatPacket.class::isInstance).map(packet -> ((ClientboundSystemChatPacket) packet).content().getString())
                .filter(line -> line.startsWith("Contract of the week")).toList();
    }

    // ------------------------------------------------------------------ counting

    @GameTest(template = "platform", batch = BATCH)
    public static void twoCraftsThatReachTheTargetMakeOneShare(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);

        bake(player, 15);
        int early = sent(player);
        bake(player, 1);

        ContractsClient.Delivery share = website().received(player.getUUID()).getFirst();
        int shares = website().sharesOf(player.getUUID());
        close(helper, player);
        helper.assertTrue(early == 0, "15 of 16 is no share");
        helper.assertTrue(shares == 1 && share.player().equals(player.getUUID()), "16 of 16 is one, got " + shares);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void whatIsLeftAfterAShareCountsForTheNextOne(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);

        bake(player, 20);
        long kept = counted(player);
        bake(player, 44);

        int shares = website().sharesOf(player.getUUID());
        int numbers = Set.copyOf(numbers(player)).size();
        close(helper, player);
        helper.assertTrue(kept == 4, "20 loaves leave 4, got " + kept);
        helper.assertTrue(shares == 4 && numbers == 4, "64 loaves are 4 shares, each with its number, got " + shares + " and " + numbers);
        helper.succeed();
    }

    private static CraftingMenu tableWith(GameTestHelper helper, ServerPlayer player, Item ingredient) {
        CraftingMenu menu = StagedCraftingGameTests.fillTable(helper, player, Collections.nCopies(3, new ItemStack(ingredient, 20)));
        player.containerMenu = menu;
        return menu;
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aShiftClickOnTheCraftingTableCountsExactlyWhatItMakes(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, PAPER, 1000);
        player.getInventory().clearContent();
        CraftingMenu table = tableWith(helper, player, Items.SUGAR_CANE);

        table.clicked(0, 0, ClickType.QUICK_MOVE, player);
        int made = player.getInventory().countItem(Items.PAPER);
        long counted = counted(player);

        player.containerMenu = player.inventoryMenu;
        close(helper, player);
        helper.assertTrue(made == 60 && counted == made, "20 crafts of 3 sheets, got " + made + " made and " + counted + " counted");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aShiftClickThatOverflowsTheInventoryCountsOneCraft(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, PAPER, 1000);
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        player.getInventory().setItem(0, new ItemStack(Items.PAPER, 62));
        CraftingMenu table = tableWith(helper, player, Items.SUGAR_CANE);

        table.clicked(0, 0, ClickType.QUICK_MOVE, player);
        table.clicked(0, 0, ClickType.QUICK_MOVE, player);
        long counted = counted(player);
        int left = table.getSlot(1).getItem().getCount();

        player.containerMenu = player.inventoryMenu;
        close(helper, player);
        helper.assertTrue(left == 19 && counted == 3, "one craft of 3 sheets, one of them dropped, got " + counted + " counted and " + left + " canes left");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void takingTheResultByHandOrWithAHotbarKeyCountsEachCraft(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, PAPER, 1000);
        player.getInventory().clearContent();
        CraftingMenu table = tableWith(helper, player, Items.SUGAR_CANE);

        table.clicked(0, 0, ClickType.PICKUP, player);
        table.clicked(0, 1, ClickType.PICKUP, player);
        table.clicked(0, 4, ClickType.SWAP, player);
        int made = table.getCarried().getCount() + player.getInventory().countItem(Items.PAPER);
        long counted = counted(player);

        player.containerMenu = player.inventoryMenu;
        close(helper, player);
        helper.assertTrue(made == 9 && counted == made, "three crafts of 3 sheets, got " + made + " made and " + counted + " counted");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void theAe2CraftingTerminalCountsExactlyWhatItMakes(GameTestHelper helper) {
        Ae2GridScenarios.contractCountsWhatTheTerminalMakes(helper);
    }

    // ------------------------------------------------------------------ what must not count

    @GameTest(template = "platform", batch = BATCH)
    public static void aDeployerThatActsForAPlayerHereMakesNoShare(GameTestHelper helper) {
        CreateContractScenarios.aDeployerMakesNoShare(helper);
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void anAe2AssemblerMakesNoShare(GameTestHelper helper) {
        Ae2GridScenarios.autocraftingMakesNoShare(helper);
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void whatIsDoneInATutorialPlotMakesNoShare(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        ServerLevel plots = player.server.getLevel(TutorialDimension.LEVEL);
        // Travelling there is refused outside a tutorial.
        player.setServerLevel(plots);
        boolean inPlots = TutorialDimension.isIn(player);

        bake(player, 16);

        int sent = sent(player);
        player.setServerLevel(helper.getLevel());
        close(helper, player);
        helper.assertTrue(inPlots && sent == 0, "nothing from a plot, got " + sent);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aCreativePlayerMakesNoShare(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        player.setGameMode(GameType.CREATIVE);

        bake(player, 16);

        int sent = sent(player);
        close(helper, player);
        helper.assertTrue(sent == 0, "nothing in creative, got " + sent);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aPlayerBelowTheStageOfTheContractNeitherCountsNorSeesIt(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD.replace("}", ", \"conditions\": [{\"type\": \"stage_at_least\", \"n\": 2}]}"), 16);

        bake(player, 16);
        Contracts.onJoin(player);

        int sent = sent(player);
        boolean shown = Contracts.standing(player).isPresent() || !chat(player).isEmpty();
        boolean running = Contracts.current().isPresent();
        close(helper, player);
        helper.assertTrue(running && sent == 0 && !shown, "stage 2 only, got " + sent + " sent, shown: " + shown);
        helper.succeed();
    }

    /** One item dropped and picked up again, one block placed and broken again, one machine counted for a whole team. */
    @GameTest(template = "platform", batch = BATCH)
    public static void aContractThatOnePlayerCouldFarmIsNotCounted(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Map<String, String> farms = Map.of("item_obtained", "\"item\": \"minecraft:bread\"", "place_block", "\"block\": \"minecraft:stone\"",
                "break_block", "\"block\": \"minecraft:stone\"", "machine_output", "\"machine\": \"arffornia:smelter\"");
        StringBuilder accepted = new StringBuilder();
        farms.forEach((trigger, argument) -> {
            open(helper, 20, 1, "{\"trigger\": \"%s\", %s, \"count\": true}".formatted(trigger, argument));
            if (Contracts.current().isPresent()) {
                accepted.append(trigger).append(' ');
            }
        });
        open(helper, 20, 1, "{\"trigger\": \"item_crafted\", \"count\": true}");
        if (Contracts.current().isPresent()) {
            accepted.append("any craft");
        }

        close(helper, player);
        helper.assertTrue(accepted.isEmpty(), "none of them, got " + accepted);
        helper.succeed();
    }

    /** The items of the website's eight contracts that this server has. */
    @GameTest(template = "platform", batch = BATCH)
    public static void noContractItemCanBeTakenApartAndCraftedAgain(GameTestHelper helper) {
        List<String> loops = List.of("minecraft:bread", "minecraft:paper", "create:cogwheel", "create:fluid_pipe", "create:mechanical_crafter").stream()
                .filter(id -> isLoop(helper.getLevel(), id)).toList();
        boolean alloyIsALoop = isLoop(helper.getLevel(), "create:andesite_alloy");

        helper.assertTrue(alloyIsALoop, "setup: the alloy goes to its block and back");
        helper.assertTrue(loops.isEmpty(), "crafted, undone and crafted again: " + loops);
        helper.succeed();
    }

    /** Whether something made from the item can be crafted back into it. */
    private static boolean isLoop(ServerLevel level, String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        List<RecipeHolder<?>> recipes = List.copyOf(level.getRecipeManager().getRecipes());
        Set<Item> madeFromIt = recipes.stream().map(RecipeHolder::value).filter(recipe -> uses(recipe, item))
                .map(recipe -> recipe.getResultItem(level.registryAccess()).getItem()).filter(made -> made != item && made != Items.AIR).collect(Collectors.toSet());
        return recipes.stream().map(RecipeHolder::value).filter(recipe -> recipe.getType() == RecipeType.CRAFTING && recipe instanceof CraftingRecipe)
                .filter(recipe -> recipe.getResultItem(level.registryAccess()).is(item)).anyMatch(recipe -> madeFromIt.stream().anyMatch(made -> uses(recipe, made)));
    }

    private static boolean uses(Recipe<?> recipe, Item item) {
        return recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty()).map(Ingredient::getItems).flatMap(Arrays::stream).anyMatch(stack -> stack.is(item));
    }

    // ------------------------------------------------------------------ sending

    @GameTest(template = "platform", batch = BATCH)
    public static void aShareDoneDuringAnOutageSurvivesARestartAndCountsOnce(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().behave(Trouble.DOWN);

        bake(player, 20);
        QuestOutbox outbox = QuestOutbox.get(player.server);
        boolean written = !outbox.isDirty();
        QuestOutbox reloaded = QuestOutbox.load(outbox.save(new CompoundTag(), player.registryAccess()), player.registryAccess());
        List<QuestOutbox.Entry> waiting = unsent(player);
        comeBack(player.server);

        int shares = website().sharesOf(player.getUUID());
        int numbers = Set.copyOf(numbers(player)).size();
        int left = unsent(player).size();
        close(helper, player);
        helper.assertTrue(written, "on disk before it leaves");
        helper.assertTrue(waiting.size() == 1 && reloaded.of(player.getUUID()).equals(waiting) && reloaded.tally(player.getUUID()).count() == 4,
                "the world keeps the share and the 4 loaves after it, got " + reloaded.of(player.getUUID()));
        helper.assertTrue(shares == 1 && numbers == 1 && left == 0, "sent under one number, got " + numbers + ", counted " + shares);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aShareWhoseAnswerWasLostIsSentUnderTheSameNumber(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().behave(Trouble.ANSWER_LOST);
        bake(player, 16);
        int toldEarly = toasts(player).size();

        comeBack(player.server);

        List<UUID> numbers = numbers(player);
        int shares = website().sharesOf(player.getUUID());
        int told = toasts(player).size();
        close(helper, player);
        helper.assertTrue(numbers.size() == 2 && numbers.get(0).equals(numbers.get(1)), "the same number twice, got " + numbers);
        helper.assertTrue(shares == 1 && toldEarly == 0 && told == 1, "counted and told once, got " + shares + " and " + told);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aSilentWebsiteIsLeftAloneForAWhile(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().behave(Trouble.DOWN);

        bake(player, 16);
        bake(player, 16);
        bake(player, 16);

        int asked = sent(player);
        int waiting = unsent(player).size();
        close(helper, player);
        helper.assertTrue(asked == 1 && waiting == 3, "one try, then a pause, got " + asked + " tries and " + waiting + " waiting");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aShareIsSentAgainUnderANewNumberOnceTheWebsiteKnowsThePlayer(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().forgetPlayers();
        bake(player, 16);
        boolean written = !QuestOutbox.get(player.server).isDirty();

        comeBack(player.server);

        int numbers = Set.copyOf(numbers(player)).size();
        int shares = website().sharesOf(player.getUUID());
        close(helper, player);
        helper.assertTrue(written, "the new number is on disk before it leaves");
        helper.assertTrue(numbers == 2 && shares == 1, "two numbers, one share, got " + numbers + " and " + shares);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aNewContractStartsFromZeroAndKeepsTheSharesOfTheLastOne(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        long first = Contracts.current().orElseThrow().number();
        website().behave(Trouble.DOWN);
        bake(player, 20);
        website().open(GameTestIds.next(), 20, 16, BREAD);
        List<ServerPlayer> paid = new ArrayList<>();
        Contracts.onRewardWaiting(paid::add);

        comeBack(player.server);
        long left = counted(player);
        bake(player, 12);

        List<Long> contracts = website().received(player.getUUID()).stream().map(ContractsClient.Delivery::contract).distinct().toList();
        close(helper, player);
        helper.assertTrue(left == 0, "the 4 loaves of the last contract are gone, got " + left);
        helper.assertTrue(contracts.equals(List.of(first)), "the finished share goes to its own contract, got " + contracts);
        helper.assertTrue(paid.equals(List.of(player)), "its reward is announced, got " + paid.size());
        helper.succeed();
    }

    /** A zombie farm or a second player who does everything: half of the goal, then nothing more leaves. */
    @GameTest(template = "platform", batch = BATCH)
    public static void aPlayerWhoDidTheirHalfIsToldOnceAndSendsNothingMore(GameTestHelper helper) {
        open(helper, 4, 16, BREAD);
        ServerPlayer player = playerOn(helper);

        bake(player, 32);
        bake(player, 640);

        int shares = website().sharesOf(player.getUUID());
        int sent = sent(player);
        List<String> told = toasts(player);
        close(helper, player);
        helper.assertTrue(shares == 2 && sent == 2, "two of four, then nothing leaves, got " + shares + " of " + sent);
        helper.assertTrue(told.equals(List.of("Reward earned! You can do one more share.", "That was your last share. Now the others!")), "told once, got " + told);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aFirstShareStillCountsOnceTheGoalIsReached(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().addShares(20);
        website().evening(true);
        Contracts.refresh(player.server);
        List<ServerPlayer> paid = new ArrayList<>();
        Contracts.onRewardWaiting(paid::add);

        bake(player, 32);
        bake(player, 16);

        int shares = website().sharesOf(player.getUUID());
        int sent = sent(player);
        List<String> told = toasts(player);
        close(helper, player);
        helper.assertTrue(shares == 1 && sent == 2 && paid.equals(List.of(player)), "one share of the two, paid once, got " + shares + " of " + sent + " sent");
        helper.assertTrue(told.equals(List.of("Share done: reward earned!")), "got " + told);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aShareTheOthersMadeUselessIsRefusedAndToldOnce(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        bake(player, 16);
        website().addShares(20);

        bake(player, 16);
        bake(player, 16);

        int sent = sent(player);
        List<String> told = toasts(player);
        close(helper, player);
        helper.assertTrue(sent == 2 && told.equals(List.of("Reward earned! You can do one more share.", "The goal is reached. Nothing left to do!")), "got " + sent + " and " + told);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void sharesThatFailWhileTheContractReadsFineKeepTheirPause(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().behave(Trouble.SHARES_DOWN);
        bake(player, 16);

        Contracts.refresh(player.server);
        Contracts.refresh(player.server);

        int asked = sent(player);
        close(helper, player);
        helper.assertTrue(asked == 1, "reading does not end the pause, got " + asked + " tries");
        helper.succeed();
    }

    // ------------------------------------------------------------------ showing

    @GameTest(template = "platform", batch = BATCH)
    public static void aWebsiteWithoutContractsShowsNothingAndCountsNothing(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        bake(player, 8);
        website().behave(Trouble.OFF);
        Contracts.refresh(player.server);

        bake(player, 16);
        Contracts.onJoin(player);

        boolean shown = Contracts.standing(player).isPresent() || !chat(player).isEmpty() || !toasts(player).isEmpty();
        int sent = sent(player);
        close(helper, player);
        helper.assertTrue(!shown && sent == 0, "nothing at all, got " + sent + " sent, shown: " + shown);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aShareThatWaitedWhileContractsWereOffLeavesWhenTheyAreBack(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().behave(Trouble.OFF);
        bake(player, 16);
        int waiting = unsent(player).size();

        comeBack(player.server);

        int shares = website().sharesOf(player.getUUID());
        close(helper, player);
        helper.assertTrue(waiting == 1 && shares == 1, "kept, then counted, got " + waiting + " and " + shares);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void joiningTellsOneLineThatFollowsWhatThePlayerDid(GameTestHelper helper) {
        ServerPlayer helped = playerWith(helper, BREAD, 16);
        ServerPlayer late = playerOn(helper);
        Contracts.onJoin(helped);
        bake(helped, 16);
        website().addShares(19);
        website().evening(true);
        Contracts.refresh(helped.server);
        int before = chat(helped).size();

        Contracts.onJoin(helped);
        Contracts.onJoin(late);

        List<String> toHelped = chat(helped);
        String toLate = chat(late).getLast();
        close(helper, helped, late);
        helper.assertTrue(toHelped.getFirst().equals("Contract of the week: 0 of 20 shares done together. One share: Craft bread."), "got " + toHelped.getFirst());
        helper.assertTrue(toHelped.size() == before + 1 && toHelped.getLast().endsWith("complete, thanks to you too! The next one opens soon."), "got " + toHelped);
        helper.assertTrue(toLate.endsWith("complete! You can still earn the reward with one share: Craft bread."), "got " + toLate);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void anEveningStepIsToldOnceToEveryoneHere(GameTestHelper helper) {
        ServerPlayer one = playerWith(helper, BREAD, 16);
        ServerPlayer other = playerOn(helper);
        bake(one, 16);
        website().addShares(4);
        Contracts.refresh(one.server);
        int early = chat(one).size();
        website().evening(false);

        Contracts.refresh(one.server);
        Contracts.refresh(one.server);
        bake(one, 16);

        List<String> toOne = chat(one);
        List<String> toOther = chat(other);
        close(helper, one, other);
        helper.assertTrue(early == 0, "nothing before the evening");
        helper.assertTrue(toOne.equals(List.of("Contract of the week: one more step done! 5 of 20 shares are locked in.")) && toOther.equals(toOne), "one line each, got " + toOne);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void aFinishedShareShowsTheCommonCountOnce(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        website().addShares(7);

        bake(player, 16);
        bake(player, 32);

        List<Component> details = ClientPackets.sentTo(player, ClientboundAchievementToastPacket.class)
                .filter(toast -> toast.kind() == ClientboundAchievementToastPacket.Kind.CONTRACT).map(ClientboundAchievementToastPacket::detail).toList();
        close(helper, player);
        helper.assertTrue(details.stream().map(Component::getString).toList().equals(List.of("Together 8 / 20", "Together 10 / 20")), "one notice for each craft, got " + details);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = BATCH)
    public static void thePathScreenShowsTheContract(GameTestHelper helper) {
        ServerPlayer player = playerWith(helper, BREAD, 16);
        PathMeeting.choose(player, "workshop");
        bake(player, 20);

        PathMeeting.open(player);

        ClientboundPathsPacket.Contract shown = PathMeetingGameTests.shown(player).flatMap(ClientboundPathsPacket::contract).orElseThrow();
        close(helper, player);
        helper.assertTrue(shown.icon().is(Items.BREAD) && shown.progress() == 4 && shown.target() == 16 && shown.delivered() == 1 && shown.goal() == 20, "got " + shown);
        helper.succeed();
    }
}
