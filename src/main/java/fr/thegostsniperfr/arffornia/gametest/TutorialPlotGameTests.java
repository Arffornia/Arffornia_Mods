package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.TutorialConfig;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.web.TargetMilestones;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.tutorial.PlotAllocator;
import fr.thegostsniperfr.arffornia.tutorial.SavedInventory;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSpaces;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Spec 023 plots on a real server with real players: the inventory is saved before the swap and given back on every
 * way out (leave, disconnect, crash), plots are isolated, the budget holds, an offline plot is freed and reset.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialPlotGameTests {
    private static final AtomicInteger IDS = new AtomicInteger();

    private TutorialPlotGameTests() {
    }

    // ------------------------------------------------------------------ helpers

    static ServerPlayer join(MinecraftServer server, GameProfile profile, ServerLevel level) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    /** A survival player standing in the test structure, with a sword, armour, a shield, cobblestone and 7 XP levels. */
    static ServerPlayer equipped(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "plot" + IDS.getAndIncrement());
        ServerPlayer player = join(helper.getLevel().getServer(), profile, helper.getLevel());
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 3);
        player.getInventory().setItem(0, sword);
        player.getInventory().setItem(5, new ItemStack(Items.COBBLESTONE, 37));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        player.experienceLevel = 7;
        return player;
    }

    private static List<ItemStack> snapshot(ServerPlayer player) {
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            slots.add(player.getInventory().getItem(i).copy());
        }
        return slots;
    }

    private static void assertSameInventory(GameTestHelper helper, List<ItemStack> expected, ServerPlayer player) {
        for (int i = 0; i < expected.size(); i++) {
            ItemStack actual = player.getInventory().getItem(i);
            helper.assertTrue(ItemStack.matches(expected.get(i), actual), "slot " + i + ": expected " + expected.get(i) + ", got " + actual);
        }
        helper.assertTrue(player.experienceLevel == 7, "7 XP levels back, got " + player.experienceLevel);
    }

    static TutorialDef instanced(String steps, String rewards) {
        String id = "arffornia_test:plot_" + IDS.getAndIncrement();
        return TutorialEngineGameTests.register(id, """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Plot"}, "minutes": 1,
                 "space": {"type": "instanced", "template": "arffornia:platform", "party_max": 4},
                 "rewards": REWARDS, "steps": STEPS}
                """.replace("REWARDS", rewards).replace("STEPS", steps));
    }

    static final String WAIT_FOREVER = """
            [{"id": "stay", "objective": {"en": "Stay"}, "complete_when": {"trigger": "place_block", "block": "minecraft:bedrock"},
              "solution": [{"type": "place_block", "pos": [0, 5, 0], "block": "minecraft:bedrock"}]}]
            """;

    static boolean inPlot(ServerPlayer player) {
        return TutorialDimension.isIn(player) && Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false);
    }

    static void leaveServer(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    // ------------------------------------------------------------------ inventory

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void theInventoryIsSavedBeforeThePlotAndGivenBackOnLeave(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        List<ItemStack> before = snapshot(player);
        Vec3 position = player.position();
        TutorialDef def = instanced(WAIT_FOREVER, "[]");

        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    helper.assertTrue(player.getInventory().isEmpty(), "the inventory is swapped for the plot");
                    helper.assertTrue(player.getData(ModAttachments.TUTORIALS).savedInventory().map(SavedInventory::hasItems).orElse(false), "saved");
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    assertSameInventory(helper, before, player);
                    helper.assertTrue(player.level() == helper.getLevel(), "back in the overworld");
                    helper.assertTrue(player.position().distanceTo(position) < 0.01, "back where they stood");
                    helper.assertTrue(player.getData(ModAttachments.TUTORIALS).savedInventory().isEmpty(), "the save is forgotten");
                    helper.assertTrue(Tutorials.progress(player, def.id()).status() == TutorialStatus.PAUSED, "paused");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    private static ItemStack worn(ServerPlayer player) {
        return CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0);
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aWornBackpackStaysOutOfThePlotAndComesBackTheSame(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        ItemStack backpack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("sophisticatedbackpacks:backpack")));
        backpack.set(DataComponents.REPAIR_COST, 3);
        CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio("back", 0, backpack.copy());
        TutorialDef def = instanced(WAIT_FOREVER, "[]");

        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    ItemStack inPlot = worn(player).copy();
                    CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio("back", 0, new ItemStack(backpack.getItem()));

                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    ItemStack home = worn(player).copy();

                    leaveServer(player);
                    helper.assertTrue(!backpack.isEmpty() && inPlot.isEmpty(), "no backpack in the plot, got " + inPlot);
                    helper.assertTrue(ItemStack.matches(backpack, home), "the player's own backpack is back, got " + home);
                })
                .thenSucceed();
    }

    private static final ResourceLocation OPENED_SLOT = ResourceLocation.fromNamespaceAndPath("arffornia_test", "opened_slot");

    /** Full pockets, and a named backpack in a second slot that something else worn has opened, as a Relics belt does. */
    private static ItemStack wearInAnOpenedSlot(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        ItemStack backpack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("sophisticatedbackpacks:backpack")));
        backpack.set(DataComponents.REPAIR_COST, 3);
        var curios = CuriosApi.getCuriosInventory(player).orElseThrow();
        curios.addTransientSlotModifier("back", OPENED_SLOT, 1, AttributeModifier.Operation.ADD_VALUE);
        curios.setEquippedCurio("back", 1, backpack.copy());
        return backpack;
    }

    private static void closeTheOpenedSlot(ServerPlayer player) {
        CuriosApi.getCuriosInventory(player).orElseThrow().removeSlotModifier("back", OPENED_SLOT);
    }

    private static boolean isOnlyThis(ItemStack expected, List<ItemStack> stacks) {
        return stacks.size() == 1 && ItemStack.matches(expected, stacks.getFirst());
    }

    private static List<String> chatKeys(ServerPlayer player) {
        return ClientPackets.vanillaSentTo(player, ClientboundSystemChatPacket.class).map(ClientboundSystemChatPacket::content)
                .map(line -> line.getContents() instanceof TranslatableContents text ? text.getKey() : line.getString()).toList();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void anAccessoryWithoutItsSlotOrRoomWaitsInTheStashAndThePlayerIsTold(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        ItemStack backpack = wearInAnOpenedSlot(player);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");

        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    closeTheOpenedSlot(player);

                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    List<ItemStack> waiting = LootStash.waiting(player);
                    long told = chatKeys(player).stream().filter("chat.arffornia.rewards.stashed"::equals).count();
                    player.getInventory().setItem(0, ItemStack.EMPTY);
                    LootStash.deliver(player);
                    ItemStack claimed = player.getInventory().getItem(0).copy();

                    leaveServer(player);
                    helper.assertTrue(isOnlyThis(backpack, waiting), "the backpack waits in the stash, got " + waiting);
                    helper.assertTrue(told == 1, "told once where it is, got " + told);
                    helper.assertTrue(ItemStack.matches(backpack, claimed), "it comes back once there is room, got " + claimed);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void anAccessoryStashedByADisconnectIsToldAtTheNextLogin(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        GameProfile profile = player.getGameProfile();
        ItemStack backpack = wearInAnOpenedSlot(player);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        AtomicReference<ServerPlayer> back = new AtomicReference<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    closeTheOpenedSlot(player);
                    leaveServer(player);
                    back.set(join(helper.getLevel().getServer(), profile, helper.getLevel()));
                })
                .thenExecute(() -> {
                    List<ItemStack> waiting = LootStash.waiting(back.get());
                    long told = chatKeys(back.get()).stream().filter("chat.arffornia.rewards.stashed"::equals).count();

                    leaveServer(back.get());
                    helper.assertTrue(isOnlyThis(backpack, waiting), "the backpack waits in the saved stash, got " + waiting);
                    helper.assertTrue(told == 1, "told once at login, got " + told);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void anOwnItemThrownInTheTutorialDimensionWithFullPocketsWaitsInTheStash(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    TutorialState state = player.getData(ModAttachments.TUTORIALS);
                    SavedInventory wayHome = state.savedInventory().orElseThrow().giveBack(player);
                    player.setData(ModAttachments.TUTORIALS, state.withSaved(Optional.of(wayHome)));
                    for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
                    }

                    player.drop(new ItemStack(Items.DIAMOND, 5), true);
                    List<ItemStack> waiting = LootStash.waiting(player);

                    leaveServer(player);
                    helper.assertTrue(isOnlyThis(new ItemStack(Items.DIAMOND, 5), waiting), "the diamonds wait in the stash, got " + waiting);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aPlotItemThrownWithFullPocketsDoesNotReachTheStash(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
                    }

                    player.drop(new ItemStack(Items.DIAMOND, 5), true);
                    boolean stashed = LootStash.has(player);

                    leaveServer(player);
                    helper.assertTrue(!stashed, "nothing of the plot goes home through the stash");
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aDisconnectInAPlotGivesTheInventoryBackAndTheNextLoginGoesHome(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        GameProfile profile = player.getGameProfile();
        List<ItemStack> before = snapshot(player);
        Vec3 position = player.position();
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        AtomicReference<ServerPlayer> back = new AtomicReference<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    leaveServer(player);
                    helper.assertTrue(!player.getInventory().isEmpty(), "the items are given back before the player file is saved");
                    back.set(join(helper.getLevel().getServer(), profile, helper.getLevel()));
                })
                .thenExecute(() -> {
                    ServerPlayer again = back.get();
                    assertSameInventory(helper, before, again);
                    helper.assertTrue(!TutorialDimension.isIn(again), "home at login");
                    helper.assertTrue(again.position().distanceTo(position) < 0.01, "where they stood, got " + again.position());
                    helper.assertTrue(again.getData(ModAttachments.TUTORIALS).savedInventory().isEmpty(), "nothing left saved");
                    helper.assertTrue(Tutorials.progress(again, def.id()).status() == TutorialStatus.PAUSED, "paused, to resume from the menu");
                    leaveServer(again);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void leavingThePlotEmptiesTheCraftingGridBeforeGoingHome(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(new ItemStack(Items.STICK, 3));

                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    boolean gridEmpty = player.inventoryMenu.getCraftSlots().isEmpty();
                    int sticks = player.getInventory().countItem(Items.STICK);

                    leaveServer(player);
                    helper.assertTrue(gridEmpty && sticks == 0, "no plot item goes home in the 2x2 grid, grid empty: " + gridEmpty + ", sticks: " + sticks);
                })
                .thenSucceed();
    }

    /** A vanilla client sends no close for the inventory screen, so the server can open a menu over a filled 2x2 grid. */
    private static void openChestOverTheGrid(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory), Component.empty()));
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void enteringAPlotWithAChestOpenKeepsTheCraftingGridItemsHome(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(new ItemStack(Items.STICK, 3));
        openChestOverTheGrid(player);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");

        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    boolean gridEmptyInPlot = player.inventoryMenu.getCraftSlots().isEmpty();
                    int sticksInPlot = player.getInventory().countItem(Items.STICK);
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    int sticksHome = player.getInventory().countItem(Items.STICK);

                    leaveServer(player);
                    helper.assertTrue(gridEmptyInPlot && sticksInPlot == 0 && sticksHome == 3,
                            "the grid's home items stay home, grid empty in the plot: " + gridEmptyInPlot + ", sticks in the plot: " + sticksInPlot
                                    + ", sticks back home: " + sticksHome);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void leavingAPlotWithAChestOpenSendsNoCraftingGridItemHome(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(new ItemStack(Items.STICK, 3));
                    openChestOverTheGrid(player);

                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    boolean gridEmpty = player.inventoryMenu.getCraftSlots().isEmpty();
                    int sticks = player.getInventory().countItem(Items.STICK);

                    leaveServer(player);
                    helper.assertTrue(gridEmpty && sticks == 0, "no plot item goes home in the 2x2 grid, grid empty: " + gridEmpty + ", sticks: " + sticks);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void enteringAPlotWithTheCraftingGridFilledSavesItsItems(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(new ItemStack(Items.STICK, 3));
        TutorialDef def = instanced(WAIT_FOREVER, "[]");

        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    int sticksHome = player.getInventory().countItem(Items.STICK);

                    leaveServer(player);
                    helper.assertTrue(sticksHome == 3, "the grid's home items come back home, got " + sticksHome);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void leavingAPlotWithAFullInventoryAndTheGridFilledBehindAChestSendsNothingHome(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
                    }
                    player.inventoryMenu.getSlot(InventoryMenu.CRAFT_SLOT_START).set(new ItemStack(Items.STICK, 3));
                    openChestOverTheGrid(player);

                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    int sticks = player.getInventory().countItem(Items.STICK);
                    int dirt = player.getInventory().countItem(Items.DIRT);

                    leaveServer(player);
                    helper.assertTrue(sticks == 0 && dirt == 0, "no plot item goes home, sticks: " + sticks + ", dirt: " + dirt);
                })
                .thenSucceed();
    }

    /** A crash after the swap: no logout ran, the player file holds the plot kit and the save. */
    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aCrashAfterTheSwapGivesTheInventoryBackAtTheNextLogin(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        GameProfile profile = player.getGameProfile();
        List<ItemStack> before = snapshot(player);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        AtomicReference<ServerPlayer> back = new AtomicReference<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
                    player.getInventory().add(new ItemStack(Items.STICK));
                    Tutorials.forgetForTests(player.getUUID());
                    PlotAllocator.current().orElseThrow().close(session, false);
                    leaveServer(player);
                    back.set(join(helper.getLevel().getServer(), profile, helper.getLevel()));
                })
                .thenExecute(() -> {
                    assertSameInventory(helper, before, back.get());
                    helper.assertTrue(!TutorialDimension.isIn(back.get()), "home at login");
                    helper.assertTrue(back.get().getData(ModAttachments.TUTORIALS).savedInventory().isEmpty(), "nothing left saved");
                    leaveServer(back.get());
                })
                .thenSucceed();
    }

    /** A crash between the save and the swap: the file holds the inventory and its save; the next login gives it once. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void aCrashBetweenTheSaveAndTheSwapNeitherLosesNorDuplicates(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        GameProfile profile = player.getGameProfile();
        List<ItemStack> before = snapshot(player);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withSaved(Optional.of(SavedInventory.capture(player))));
        leaveServer(player);

        ServerPlayer again = join(helper.getLevel().getServer(), profile, helper.getLevel());

        assertSameInventory(helper, before, again);
        helper.assertTrue(again.getInventory().countItem(Items.COBBLESTONE) == 37, "37 cobblestone, not 74");
        helper.assertTrue(again.getData(ModAttachments.TUTORIALS).savedInventory().isEmpty(), "nothing left saved");
        leaveServer(again);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aPlayerKilledInAPlotRespawnsHomeWithTheirInventory(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        List<ItemStack> before = snapshot(player);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        AtomicReference<ServerPlayer> respawned = new AtomicReference<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    player.kill();
                    respawned.set(player.server.getPlayerList().respawn(player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED));
                })
                .thenExecute(() -> {
                    assertSameInventory(helper, before, respawned.get());
                    helper.assertTrue(!TutorialDimension.isIn(respawned.get()), "home");
                    helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "out of the session");
                    leaveServer(respawned.get());
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ isolation

    @GameTest(template = "platform")
    public static void aNonMemberCannotEnterTheTutorialDimension(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        ServerLevel tutorial = helper.getLevel().getServer().getLevel(TutorialDimension.LEVEL);

        player.teleportTo(tutorial, PlotAllocator.SPACING + 2, 70, 2, 0, 0);

        helper.assertTrue(player.level() == helper.getLevel(), "still in the overworld");
        leaveServer(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aMemberWhoWalksOutOfThePlotIsMovedBackAndCannotLeaveTheDimension(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    player.teleportTo(player.serverLevel(), player.getX() + 300, player.getY(), player.getZ(), 0, 0);
                    player.teleportTo(helper.getLevel(), 0, 100, 0, 0, 0);
                    helper.assertTrue(TutorialDimension.isIn(player), "no way out but the engine");
                })
                .thenWaitUntil(() -> {
                    PlotAllocator.Plot plot = PlotAllocator.current().orElseThrow().plotOf(Tutorials.sessionOf(player.getUUID()).orElseThrow());
                    helper.assertTrue(plot.bounds().contains(player.position()), "back in the plot");
                })
                .thenExecute(() -> {
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void onlyEditableBlocksCanBePlacedInAPlot(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    ServerLevel level = player.serverLevel();
                    BlockPos stone = player.blockPosition().above(2);
                    level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
                    boolean stoneRefused = EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, stone), Direction.UP);
                    BlockPos casing = player.blockPosition().above(3);
                    level.setBlockAndUpdate(casing, ModBlocks.MACHINE_CASING.get().defaultBlockState());
                    boolean casingRefused = EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, casing), Direction.UP);
                    helper.assertTrue(stoneRefused, "stone is not editable");
                    helper.assertTrue(!casingRefused, "a machine casing is");
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void theSandboxProgressionSendsNothingToTheWebsite(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        String key = "sandbox_probe_" + IDS.getAndIncrement();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    helper.assertTrue(TargetMilestones.request(player, key).join(), "targeted in the sandbox");
                    MilestoneResult first = ProgressionEventSender.milestoneCompleted(player, key);
                    MilestoneResult second = ProgressionEventSender.milestoneCompleted(player, key);
                    ProgressionEventOutbox outbox = ProgressionEventOutbox.get(player.server);
                    boolean sent = outbox.progressionIds().stream().anyMatch(id -> outbox.pendingKeys(id).contains(key));
                    helper.assertTrue(first == MilestoneResult.COMPLETED && second == MilestoneResult.ALREADY_DONE, "delivered once, got " + first + ", " + second);
                    helper.assertTrue(!sent, "no progression event for the website");
                    helper.assertTrue(((InMemoryProgressionBackend) ProgressionBackends.get()).targetKeyOf(player.getUUID()) == null, "no target on the website");
                    helper.assertTrue(key.equals(Tutorials.sessionOf(player.getUUID()).orElseThrow().sandboxTarget()), "the session holds the target");
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300, batch = "tutorial_hud_goal")
    public static void theHudFollowsTheTourUntilAGoalIsTargetedAndAgainOnceItIsDelivered(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenWaitUntil(() -> assertHudGoal(helper, player, ClientboundUpdateTargetNamePacket.Kind.TOUR))
                .thenExecute(() -> TargetMilestones.request(player, "tutorial/first_power"))
                .thenWaitUntil(() -> assertHudGoal(helper, player, ClientboundUpdateTargetNamePacket.Kind.MILESTONE))
                .thenExecute(() -> ProgressionEventSender.milestoneCompleted(player, "tutorial/first_power"))
                .thenWaitUntil(() -> assertHudGoal(helper, player, ClientboundUpdateTargetNamePacket.Kind.TOUR))
                .thenExecute(() -> {
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    /** The last goal line the server sent this player. */
    private static void assertHudGoal(GameTestHelper helper, ServerPlayer player, ClientboundUpdateTargetNamePacket.Kind expected) {
        var shown = ClientPackets.sentTo(player, ClientboundUpdateTargetNamePacket.class)
                .reduce((before, after) -> after).map(ClientboundUpdateTargetNamePacket::kind).orElse(null);
        helper.assertValueEqual(shown, expected, "HUD goal in the tour");
    }

    @GameTest(template = "platform", timeoutTicks = 1200)
    public static void theWayHomeLoadsDuringTheLastStepAndNotBefore(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        ServerLevel home = helper.getLevel();
        ChunkPos far = new ChunkPos(new BlockPos(40_000 + 512 * IDS.getAndIncrement(), 0, 40_000));
        player.teleportTo(home, far.getMinBlockX() + 8, 100, far.getMinBlockZ() + 8, 0, 0);
        TutorialDef def = instanced("""
                [{"id": "first", "objective": {"en": "Place"}, "complete_when": {"trigger": "place_block", "block": "arffornia:machine_casing"},
                  "solution": [{"type": "place_block", "pos": [1, 5, 1], "block": "arffornia:machine_casing"}]},
                 {"id": "last", "objective": {"en": "Target"}, "complete_when": {"trigger": "milestone_targeted", "milestone": "tutorial/first_power"},
                  "solution": [{"type": "target_milestone", "milestone": "tutorial/first_power"}]}]
                """, "[]");
        Tutorials.begin(player, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenWaitUntil(() -> helper.assertTrue(home.getChunkSource().getChunkNow(far.x, far.z) == null, "home unloads during the tour"))
                .thenIdle(100)
                .thenExecute(() -> helper.assertTrue(home.getChunkSource().getChunkNow(far.x, far.z) == null, "home stays unloaded before the last step"))
                .thenExecute(() -> TriggerBus.fire(player, TriggerEvent.of("place_block", Map.of("block", "arffornia:machine_casing"))))
                .thenWaitUntil(() -> helper.assertTrue(home.getChunkSource().getChunkNow(far.x, far.z) != null, "home is loaded before the way back"))
                .thenExecute(() -> {
                    helper.assertTrue(inPlot(player), "still in the plot");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ bot and party

    @GameTest(template = "platform", timeoutTicks = 800)
    public static void anInstancedTutorialPassesWithItsSolutionBotAndRewardsAtHome(GameTestHelper helper) {
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced("""
                [{"id": "pick_goal", "objective": {"en": "Target"}, "complete_when": {"trigger": "milestone_targeted", "milestone": "tutorial/first_power"},
                  "on_complete": [{"type": "set_block", "pos": [2, 4, 2], "block": "minecraft:sea_lantern"}],
                  "solution": [{"type": "target_milestone", "milestone": "tutorial/first_power"}]},
                 {"id": "deliver", "objective": {"en": "Deliver"}, "complete_when": {"trigger": "milestone_delivered", "milestone": "tutorial/first_power"},
                  "solution": [{"type": "deliver_milestone", "milestone": "tutorial/first_power"}]},
                 {"id": "build", "objective": {"en": "Build"}, "complete_when": {"trigger": "place_block", "block": "arffornia:machine_casing"},
                  "on_enter": [{"type": "give", "item": "arffornia:machine_casing"}],
                  "solution": [{"type": "place_block", "pos": [1, 5, 1], "block": "arffornia:machine_casing"}]},
                 {"id": "walk", "objective": {"en": "Walk"}, "complete_when": {"trigger": "enter_area", "area": {"from": [0, 5, 0], "to": [1, 6, 1]}},
                  "solution": [{"type": "move_to", "pos": [0, 5, 0]}]}]
                """, "[{\"type\": \"item\", \"item\": \"minecraft:diamond\", \"count\": 1}]");
        List<ItemStack> before = snapshot(player);
        AtomicReference<fr.thegostsniperfr.arffornia.tutorial.TutorialBot.Result> result = new AtomicReference<>();

        fr.thegostsniperfr.arffornia.tutorial.TutorialBot.start(player, def.id(), result::set);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "the bot is playing"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get().passed(), "bot failed at " + result.get().step() + ": " + result.get().reason());
                    helper.assertTrue(!TutorialDimension.isIn(player), "home");
                    helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 1, "the reward reached the real inventory");
                    helper.assertTrue(player.getInventory().countItem(ModBlocks.MACHINE_CASING.get().asItem()) == 0, "nothing from the plot");
                    helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE) == before.get(5).getCount(), "own items back");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void twoMembersFinishingInTheSameTickAreEachRewardedOnce(GameTestHelper helper) {
        ServerPlayer owner = equipped(helper);
        ServerPlayer friend = equipped(helper);
        TutorialDef def = instanced("""
                [{"id": "last", "objective": {"en": "Place"}, "complete_when": {"trigger": "place_block", "block": "arffornia:machine_casing"},
                  "solution": [{"type": "place_block", "pos": [1, 5, 1], "block": "arffornia:machine_casing"}]}]
                """, "[{\"type\": \"item\", \"item\": \"minecraft:diamond\", \"count\": 1}]");
        Tutorials.begin(owner, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(owner), "owner in a plot"))
                .thenExecute(() -> {
                    helper.assertTrue(Tutorials.join(friend, Tutorials.sessionOf(owner.getUUID()).orElseThrow()), "friend invited");
                    helper.assertTrue(inPlot(friend), "friend in the same plot");
                    TriggerEvent placed = TriggerEvent.of("place_block", Map.of("block", "arffornia:machine_casing"));
                    TriggerBus.fire(owner, placed);
                    TriggerBus.fire(friend, placed);
                    helper.assertTrue(owner.getInventory().countItem(Items.DIAMOND) == 1, "owner rewarded once");
                    helper.assertTrue(friend.getInventory().countItem(Items.DIAMOND) == 1, "friend rewarded once");
                    helper.assertTrue(!TutorialDimension.isIn(owner) && !TutorialDimension.isIn(friend), "both home");
                    leaveServer(owner);
                    leaveServer(friend);
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ budget, offline, reset (own allocators)

    private static PlotAllocator ownAllocator(GameTestHelper helper, int row, int maxPlots) {
        PlotAllocator plots = new PlotAllocator(helper.getLevel().getServer(), row, () -> maxPlots, () -> 0);
        Tutorials.useSpaces(plots);
        helper.onEachTick(plots::tick);
        return plots;
    }

    private static void restoreServerAllocator() {
        Tutorials.useSpaces(PlotAllocator.current().map(p -> (TutorialSpaces) p).orElse(TutorialSpaces.NONE));
    }

    // A failed test never reaches its own restore, and a test allocator left installed would fail every later plot test.
    @AfterBatch(batch = "tutorial_budget")
    public static void afterBudget(ServerLevel level) {
        restoreServerAllocator();
    }

    // It takes every room: failing with its players online would fail every later plot test too.
    @AfterBatch(batch = "tutorial_shared_rooms")
    public static void afterSharedRooms(ServerLevel level) {
        List.copyOf(level.getServer().getPlayerList().getPlayers()).forEach(TutorialPlotGameTests::leaveServer);
    }

    @AfterBatch(batch = "tutorial_gone_while_pasting")
    public static void afterGoneWhilePasting(ServerLevel level) {
        restoreServerAllocator();
    }

    @AfterBatch(batch = "tutorial_queue")
    public static void afterQueue(ServerLevel level) {
        restoreServerAllocator();
    }

    @AfterBatch(batch = "tutorial_bot_queue")
    public static void afterBotQueue(ServerLevel level) {
        restoreServerAllocator();
    }

    @AfterBatch(batch = "tutorial_offline")
    public static void afterOffline(ServerLevel level) {
        restoreServerAllocator();
    }

    private static String rooms() {
        return PlotAllocator.current().orElseThrow().plots().stream().map(plot -> plot.state() + (plot.session() == null ? ""
                : " " + plot.session().def().id() + " " + plot.session().online(plot.level().getServer()).stream().map(ServerPlayer::getScoreboardName).toList())).toList().toString();
    }

    /** The rule every other plot test relies on: a test that starts while the rooms are busy gets one when a test ends. */
    @GameTest(template = "platform", timeoutTicks = 1200, batch = "tutorial_shared_rooms")
    public static void aTestPlayerGetsARoomEvenWhenOtherTestsHoldThemAll(GameTestHelper helper) {
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        List<ServerPlayer> holders = new ArrayList<>();
        for (int i = 0; i < TutorialConfig.MAX_PLOTS.get(); i++) {
            holders.add(equipped(helper));
        }
        ServerPlayer late = equipped(helper);
        holders.forEach(player -> Tutorials.begin(player, def.id(), "command"));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(holders.stream().allMatch(TutorialPlotGameTests::inPlot), "every room is taken: " + rooms()))
                .thenExecute(() -> {
                    Tutorials.begin(late, def.id(), "command");
                    holders.forEach(TutorialPlotGameTests::leaveServer);
                })
                .thenWaitUntil(() -> helper.assertTrue(inPlot(late), "the late player is in a room"))
                .thenExecute(() -> leaveServer(late))
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 400, batch = "tutorial_gone_while_pasting")
    public static void aRoomBeingMadeForAPlayerWhoLeavesGoesToTheNextOne(GameTestHelper helper) {
        PlotAllocator plots = ownAllocator(helper, 7, 1);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        ServerPlayer gone = equipped(helper);
        ServerPlayer next = equipped(helper);
        Tutorials.begin(gone, def.id(), "command");
        leaveServer(gone);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(plots.plots().getFirst().state() == PlotAllocator.State.READY, "the room is made"))
                .thenIdle(2)
                .thenExecute(() -> {
                    Tutorials.begin(next, def.id(), "command");
                    helper.assertTrue(inPlot(next), "the only room is free for the next player");
                    leaveServer(next);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 400, batch = "tutorial_budget")
    public static void maxPlotsIsRespectedAndTheNextPlayerQueues(GameTestHelper helper) {
        PlotAllocator plots = ownAllocator(helper, 1, 2);
        List<ServerPlayer> players = List.of(equipped(helper), equipped(helper), equipped(helper));
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        players.forEach(player -> Tutorials.begin(player, def.id(), "command"));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(players.get(0)) && inPlot(players.get(1)), "two players in plots"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(plots.plots().size() == 2, "two plots at most, got " + plots.plots().size());
                    helper.assertTrue(!inPlot(players.get(2)), "the third waits");
                    helper.assertTrue(plots.positionOf(players.get(2).getUUID()) == 1, "first in the queue");
                    Tutorials.leave(players.get(0), TutorialHooks.LeaveReason.LEAVE);
                })
                .thenWaitUntil(() -> helper.assertTrue(plots.plots().stream().anyMatch(p -> p.state() == PlotAllocator.State.READY), "the freed plot is reset"))
                .thenWaitUntil(() -> helper.assertTrue(plots.accept(players.get(2)), "Go now takes the room"))
                .thenExecute(() -> {
                    helper.assertTrue(inPlot(players.get(2)), "the third is in");
                    players.forEach(player -> Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE));
                    players.forEach(TutorialPlotGameTests::leaveServer);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 600, batch = "tutorial_queue")
    public static void aQueuedPlayerKeepsTheirPlaceWhileFirstStepsRunsAndGoesBackToItAfterThePlot(GameTestHelper helper) {
        PlotAllocator plots = ownAllocator(helper, 3, 1);
        ServerPlayer holder = equipped(helper);
        ServerPlayer ahead = equipped(helper);
        ServerPlayer waiting = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(holder, def.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(holder), "the only plot is taken"))
                .thenExecute(() -> {
                    Tutorials.begin(ahead, def.id(), "card");
                    helper.assertTrue(Tutorials.begin(waiting, def.id(), "card").outcome() == Tutorials.Outcome.QUEUED, "second in the queue");
                })
                .thenWaitUntil(() -> helper.assertTrue(sessionIs(waiting, TutorialUi.FIRST_STEPS), "first_steps runs while waiting"))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(plots.positionOf(waiting.getUUID()) == 2, "still second, got " + plots.positionOf(waiting.getUUID()));
                    plots.leaveQueue(ahead.getUUID());
                    Tutorials.leave(holder, TutorialHooks.LeaveReason.LEAVE);
                })
                .thenWaitUntil(() -> helper.assertTrue(plots.accept(waiting), "Go now takes the room"))
                .thenExecute(() -> {
                    helper.assertTrue(inPlot(waiting), "in the plot");
                    helper.assertTrue(Tutorials.progress(waiting, TutorialUi.FIRST_STEPS).status() == TutorialStatus.IN_PROGRESS,
                            "first_steps waits for the plot, got " + Tutorials.progress(waiting, TutorialUi.FIRST_STEPS).status());
                    TriggerBus.fire(waiting, TriggerEvent.of("place_block", Map.of("block", "minecraft:bedrock")));
                })
                .thenWaitUntil(() -> helper.assertTrue(!TutorialDimension.isIn(waiting) && sessionIs(waiting, TutorialUi.FIRST_STEPS),
                        "back home in first_steps"))
                .thenExecute(() -> {
                    List.of(holder, ahead, waiting).forEach(player -> Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE));
                    List.of(holder, ahead, waiting).forEach(TutorialPlotGameTests::leaveServer);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 800, batch = "tutorial_bot_queue")
    public static void theSolutionBotQueuedBehindABusyPlotWaitsThroughFirstStepsAndPasses(GameTestHelper helper) {
        PlotAllocator plots = ownAllocator(helper, 4, 1);
        ServerPlayer holder = equipped(helper);
        ServerPlayer ahead = equipped(helper);
        ServerPlayer bot = equipped(helper);
        TutorialDef busy = instanced(WAIT_FOREVER, "[]");
        TutorialDef played = instanced("""
                [{"id": "build", "objective": {"en": "Build"}, "complete_when": {"trigger": "place_block", "block": "arffornia:machine_casing"},
                  "solution": [{"type": "place_block", "pos": [1, 5, 1], "block": "arffornia:machine_casing"}]}]
                """, "[]");
        AtomicReference<fr.thegostsniperfr.arffornia.tutorial.TutorialBot.Result> result = new AtomicReference<>();
        Tutorials.begin(holder, busy.id(), "command");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(holder), "the only plot is taken"))
                .thenExecute(() -> {
                    Tutorials.begin(ahead, busy.id(), "card");
                    fr.thegostsniperfr.arffornia.tutorial.TutorialBot.start(bot, played.id(), result::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(sessionIs(bot, TutorialUi.FIRST_STEPS), "first_steps runs while the bot waits"))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(result.get() == null, "the bot still waits, got " + result.get());
                    plots.leaveQueue(ahead.getUUID());
                    Tutorials.leave(holder, TutorialHooks.LeaveReason.LEAVE);
                })
                .thenWaitUntil(() -> helper.assertTrue(result.get() != null, "the bot is playing"))
                .thenExecute(() -> {
                    helper.assertTrue(result.get().passed(), "bot failed at " + result.get().step() + ": " + result.get().reason());
                    List.of(holder, ahead, bot).forEach(player -> Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE));
                    List.of(holder, ahead, bot).forEach(TutorialPlotGameTests::leaveServer);
                })
                .thenSucceed();
    }

    private static boolean sessionIs(ServerPlayer player, net.minecraft.resources.ResourceLocation id) {
        return Tutorials.sessionOf(player.getUUID()).map(s -> s.def().id().equals(id)).orElse(false);
    }

    @GameTest(template = "platform", timeoutTicks = 400, batch = "tutorial_offline")
    public static void anOfflinePlotIsFreedAfterItsHoldAndResetToTheTemplate(GameTestHelper helper) {
        PlotAllocator plots = ownAllocator(helper, 2, 1);
        plots.offlineHoldTicks(40);
        ServerPlayer player = equipped(helper);
        TutorialDef def = instanced(WAIT_FOREVER, "[]");
        Tutorials.begin(player, def.id(), "command");
        AtomicReference<PlotAllocator.Plot> plot = new AtomicReference<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(inPlot(player), "in a plot"))
                .thenExecute(() -> {
                    plot.set(plots.plotOf(Tutorials.sessionOf(player.getUUID()).orElseThrow()));
                    ServerLevel level = plot.get().level();
                    level.setBlockAndUpdate(plot.get().origin(), Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(plot.get().origin().offset(20, 3, 20), Blocks.GOLD_BLOCK.defaultBlockState());
                    leaveServer(player);
                    helper.assertTrue(plot.get().state() == PlotAllocator.State.HELD, "held while its member is offline");
                })
                .thenIdle(30)
                .thenExecute(() -> helper.assertTrue(plot.get().state() == PlotAllocator.State.HELD, "still held before the hold ends"))
                .thenWaitUntil(() -> helper.assertTrue(plot.get().state() == PlotAllocator.State.READY, "freed and reset"))
                .thenExecute(() -> {
                    ServerLevel level = plot.get().level();
                    BlockPos fresh = plot.get().origin().offset(0, 0, 200);
                    helper.getLevel().getServer().getStructureManager().get(plot.get().template()).orElseThrow()
                            .placeInWorld(level, fresh, fresh, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
                    for (BlockPos offset : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(4, 3, 4))) {
                        net.minecraft.world.level.block.state.BlockState expected = level.getBlockState(fresh.offset(offset));
                        net.minecraft.world.level.block.state.BlockState actual = level.getBlockState(plot.get().origin().offset(offset));
                        helper.assertTrue(expected.equals(actual), "plot block " + offset + " is " + actual + ", the template has " + expected);
                    }
                    helper.assertTrue(level.getBlockState(plot.get().origin().offset(20, 3, 20)).isAir(), "what was added is cleared");
                })
                .thenSucceed();
    }
}
