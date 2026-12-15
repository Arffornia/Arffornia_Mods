package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;

/** Spec 023 work item 5 on the server: the welcome card is sent once and its answers are checked against the state. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialUiGameTests {
    private TutorialUiGameTests() {
    }

    @GameTest(template = "platform")
    public static void firstLoginMarksTheWelcomeCardShownAndShowsTheChipUntilClosed(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "newcomer");

        TutorialUi.onLogin(player, Optional.empty());

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue(TutorialUi.WELCOME_SHOWN.equals(state.welcomeChoice()), "welcome shown, got " + state.welcomeChoice());
        helper.assertTrue(state.chipUntil() == TutorialUi.CHIP_UNTIL_CLOSED, "chip with no timer, got " + state.chipUntil());
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theBuildChoiceTurnsBuilderTipsOnAndFactoryTipsOff(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "builder");
        TutorialUi.onLogin(player, Optional.empty());

        TutorialUi.request(player, Request.WELCOME, "build");

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue("build".equals(state.welcomeChoice()), "choice recorded, got " + state.welcomeChoice());
        helper.assertTrue(state.categoryOn("builder") && !state.categoryOn("factory"), "builder on, factory off");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aLaterChoiceFromTheStartTabActsButTheFirstAnswerStaysRecorded(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "twice");
        TutorialUi.onLogin(player, Optional.empty());
        TutorialUi.request(player, Request.WELCOME, "rules");

        TutorialUi.request(player, Request.WELCOME, "build");

        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        helper.assertTrue("rules".equals(state.welcomeChoice()), "first answer kept, got " + state.welcomeChoice());
        helper.assertTrue(state.categoryOn("builder") && !state.categoryOn("factory"), "the build choice still applies");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aChoiceAfterClosingTheCardIsRecordedAndCloseIsNotRepeated(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "closer");
        TutorialUi.onLogin(player, Optional.empty());
        TutorialUi.request(player, Request.WELCOME, "closed");

        TutorialUi.request(player, Request.WELCOME, "build");
        TutorialUi.request(player, Request.WELCOME, "closed");

        helper.assertTrue("build".equals(player.getData(ModAttachments.TUTORIALS).welcomeChoice()),
                "the choice made after reopening the welcome card, got " + player.getData(ModAttachments.TUTORIALS).welcomeChoice());
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void startingATutorialFromTheMenuClosesTheChip(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "starter");
        TutorialUi.onLogin(player, Optional.empty());

        TutorialUi.request(player, Request.BEGIN, TutorialUi.FIRST_STEPS.toString());

        helper.assertTrue(player.getData(ModAttachments.TUTORIALS).chipUntil() == 0, "chip closed");
        fr.thegostsniperfr.arffornia.tutorial.Tutorials.leave(player, fr.thegostsniperfr.arffornia.tutorial.TutorialHooks.LeaveReason.LEAVE);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void anUnknownWelcomeChoiceIsIgnored(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "forger");
        TutorialUi.onLogin(player, Optional.empty());

        TutorialUi.request(player, Request.WELCOME, "give_me_everything");

        helper.assertTrue(TutorialUi.WELCOME_SHOWN.equals(player.getData(ModAttachments.TUTORIALS).welcomeChoice()), "still waiting for an answer");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theTipsLogListsTheNewestTipFirst(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "reader");
        TutorialEngineGameTests.register("arffornia_test:ui_tips", """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Tips"}, "minutes": 1, "space": {"type": "tips"},
                 "steps": [
                   {"id": "one", "objective": {"en": "First tip"}, "category": "factory", "complete_when": {"trigger": "team_joined"},
                    "solution": [{"type": "wait", "seconds": 0.1}]},
                   {"id": "two", "objective": {"en": "Second tip"}, "category": "team", "complete_when": {"trigger": "team_joined"},
                    "solution": [{"type": "wait", "seconds": 0.1}]}
                 ]}
                """);
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS)
                .withTipShown("arffornia_test:ui_tips/one", 1).withTipShown("arffornia_test:ui_tips/two", 2));

        ClientboundTutorialMenuPacket menu = TutorialUi.menuPacket(player, "tips");

        helper.assertTrue(menu.tips().size() == 2 && "team".equals(menu.tips().getFirst().category()), "newest first: " + menu.tips());
        helper.assertTrue(menu.categories().stream().anyMatch(c -> c.id().equals("factory")), "categories listed");
        helper.succeed();
    }
}
