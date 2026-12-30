package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.datagen.TutorialPlotProvider;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStep;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** The Workshop barrel of the tour: what a step hands out waits there, one share for each member, and never twice. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialStockGameTests {
    private TutorialStockGameTests() {
    }

    private static BlockPos barrelOf(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).orElseThrow().origin().offset(TutorialPlotProvider.STOCK);
    }

    private static Container barrel(ServerPlayer player) {
        return (Container) player.serverLevel().getBlockEntity(barrelOf(player));
    }

    private static void assertHolds(GameTestHelper helper, ServerPlayer player, Item item, int count) {
        int held = barrel(player).countItem(item);
        helper.assertTrue(held == count, count + " " + item + " in the barrel, got " + held);
    }

    private static boolean isSentToBarrel(ServerPlayer player) {
        return TutorialGuidanceGameTests.outlined(player).equals(List.of(TutorialPlotProvider.STOCK));
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void aStepLeavesItsItemInTheBarrelAndNothingInAFullInventory(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "in the plot"))
                .thenExecute(() -> {
                    for (int slot = 0; slot < 36; slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
                    }
                    Tutorials.goTo(player, "build_smelter");
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    assertHolds(helper, player, ModBlocks.ITEM_OUTPUT_PORT.get().asItem(), 1);
                    helper.assertTrue(player.getInventory().countItem(ModBlocks.ITEM_OUTPUT_PORT.get().asItem()) == 0, "not slipped into the inventory");
                    helper.assertTrue(isSentToBarrel(player), "the barrel is outlined first");
                    barrel(player).clearContent();
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue(!isSentToBarrel(player), "then the Smelter");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void theFirstLineLeavesEveryItemInItsBarrelToo(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "in the plot"))
                .thenIdle(12)
                .thenExecute(() -> {
                    TutorialSession session = Tutorials.sessionOf(player.getUUID()).orElseThrow();
                    Container barrel = (Container) player.serverLevel().getBlockEntity(session.origin().offset(TutorialPlotProvider.LINE_STOCK));
                    List<String> slippedIn = new ArrayList<>();
                    for (TutorialStep step : session.def().steps()) {
                        player.getInventory().clearContent();
                        Tutorials.goTo(player, step.id());
                        boolean hands = step.onEnter().stream().anyMatch(action -> action.type().equals("stock"));
                        if (!player.getInventory().isEmpty() || hands == barrel.isEmpty()) {
                            slippedIn.add(step.id());
                        }
                    }
                    helper.assertTrue(slippedIn.isEmpty(), "every item waits in the barrel, not at " + slippedIn);
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void goingBackToTheClosedPortLeavesTheWrenchThatOpensIt(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "in the plot"))
                .thenIdle(70)
                .thenExecute(() -> {
                    Tutorials.goTo(player, "flow");

                    Tutorials.Rewind rewind = Tutorials.previousStep(player);

                    String step = Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id();
                    helper.assertTrue(rewind == Tutorials.Rewind.DONE && step.equals("open_port"), "went back, got " + rewind + " to " + step);
                    helper.assertTrue(player.getInventory().countItem(ModItems.WRENCH.get()) == 1, "with the Wrench of the step before");
                    leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void whoStaysWithoutAWrenchFindsOneToOpenTheClosedPort(GameTestHelper helper) {
        ServerPlayer leader = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(leader, TutorialUi.FIRST_LINE, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(leader), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.join(friend, Tutorials.sessionOf(leader.getUUID()).orElseThrow());
                    friend.getInventory().add(new ItemStack(ModItems.WRENCH.get()));
                    Tutorials.goTo(leader, "open_port");
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue(!TutorialGuidanceGameTests.outlined(leader).equals(List.of(TutorialPlotProvider.LINE_STOCK)), "the friend holds one: straight to the port");
                    Tutorials.leave(friend, TutorialHooks.LeaveReason.LEAVE);
                })
                .thenIdle(12)
                .thenExecute(() -> {
                    BlockPos stock = Tutorials.sessionOf(leader.getUUID()).orElseThrow().origin().offset(TutorialPlotProvider.LINE_STOCK);
                    int left = ((Container) leader.serverLevel().getBlockEntity(stock)).countItem(ModItems.WRENCH.get());
                    List<BlockPos> outlined = TutorialGuidanceGameTests.outlined(leader);
                    helper.assertTrue(left > 0 && outlined.equals(List.of(TutorialPlotProvider.LINE_STOCK)), "sent to the barrel's Wrench, got " + left + " and " + outlined);
                    leaveServer(friend);
                    leaveServer(leader);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void eachMemberOfAPartyHasAShareAndAFriendWhoJoinsAddsTheirs(GameTestHelper helper) {
        ServerPlayer leader = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(leader, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(leader), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.goTo(leader, "use_smelter");
                    assertHolds(helper, leader, Items.COAL, 2);
                    helper.assertTrue(Tutorials.join(friend, Tutorials.sessionOf(leader.getUUID()).orElseThrow()), "the friend joins");
                    assertHolds(helper, leader, Items.COAL, 4);
                    Tutorials.goTo(leader, "form_smelter");
                    assertHolds(helper, leader, ModItems.WRENCH.get(), 2);
                    assertHolds(helper, leader, Items.COAL, 0);
                    leaveServer(friend);
                    leaveServer(leader);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void whoStaysFindsAShareAgainWhenTheFriendWhoTookItAllLeaves(GameTestHelper helper) {
        ServerPlayer leader = playerOn(helper);
        ServerPlayer friend = playerOn(helper);
        Tutorials.begin(leader, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(leader), "in the plot"))
                .thenExecute(() -> {
                    Tutorials.join(friend, Tutorials.sessionOf(leader.getUUID()).orElseThrow());
                    Tutorials.goTo(leader, "use_smelter");
                    for (int slot = 0; slot < barrel(leader).getContainerSize(); slot++) {
                        friend.getInventory().add(barrel(leader).removeItemNoUpdate(slot));
                    }

                    Tutorials.leave(friend, TutorialHooks.LeaveReason.LEAVE);

                    assertHolds(helper, leader, Items.COAL, 2);
                    assertHolds(helper, leader, Items.CLAY_BALL, 1);
                    helper.assertTrue(friend.getInventory().countItem(Items.COAL) == 0, "nothing goes home");
                    leaveServer(friend);
                    leaveServer(leader);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 900, batch = "tutorial_stock")
    public static void aStepDoneAgainHasItsShareOnceInTheBarrelAndNoneInThePockets(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "in the plot"))
                .thenIdle(70)
                .thenExecute(() -> {
                    Tutorials.goTo(player, "use_smelter");
                    player.getInventory().add(barrel(player).removeItemNoUpdate(0));

                    Tutorials.Rewind rewind = Tutorials.previousStep(player);

                    helper.assertTrue(rewind == Tutorials.Rewind.DONE, "went back, got " + rewind);
                    assertHolds(helper, player, ModItems.WRENCH.get(), 1);
                    assertHolds(helper, player, ModBlocks.ITEM_OUTPUT_PORT.get().asItem(), 0);
                    helper.assertTrue(player.getInventory().countItem(ModItems.WRENCH.get()) == 0, "no second wrench in the pockets");
                    leaveServer(player);
                })
                .thenSucceed();
    }
}
