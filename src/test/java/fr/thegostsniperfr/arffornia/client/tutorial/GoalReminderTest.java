package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoalReminderTest {
    private static final ClientboundUpdateTargetNamePacket CHOOSE = ClientboundUpdateTargetNamePacket.choose();
    private static final ClientboundUpdateTargetNamePacket GOAL = ClientboundUpdateTargetNamePacket.milestone(Component.literal("Water power"));
    private static final Component TOWER = Component.literal("Tower 2/3"), QUAY = Component.literal("quay");
    private static final GoalReminder.Share PAID = new GoalReminder.Share(null, 8, 8, 0), SHORT = new GoalReminder.Share(null, 4, 16, 12);

    private static GoalReminder near(ClientboundUpdateTargetNamePacket goal, GoalReminder.Site site) {
        return GoalReminder.of(goal, false, false, true, site, QUAY);
    }

    private static Component line(String key) {
        return Component.translatable("hud.arffornia.target." + key);
    }

    private static Component carried(int count) {
        return Component.translatable("hud.arffornia.target.carried", count);
    }

    @Test
    void countsWhatThePlayerCarriesOnlyUpToWhatIsMissing() {
        assertEquals(List.of(carried(12), QUAY), near(GOAL, new GoalReminder.Site(null, List.of(new GoalReminder.Share(null, 4, 16, 60)), null, null)).notes());
    }

    @Test
    void sendsToTheNoyauTabWhenOnlyTheModuleIsLeft() {
        GoalReminder shown = near(ClientboundUpdateTargetNamePacket.module(), new GoalReminder.Site(null, List.of(), null, null));

        assertEquals(line("module"), shown.title());
        assertEquals(List.of(line("module.where")), shown.notes());
    }

    private static boolean asksForModule(ClientboundUpdateTargetNamePacket goal, boolean isStepShown, boolean holdsKit, GoalReminder.Site site) {
        return GoalReminder.asksForModule(goal, isStepShown, holdsKit, site);
    }

    @Test
    void theModuleIsNextOnlyWhenNothingComesBeforeIt() {
        ClientboundUpdateTargetNamePacket module = ClientboundUpdateTargetNamePacket.module();
        GoalReminder.Site stands = new GoalReminder.Site(null, List.of(), "1:12", "2:00");

        assertTrue(asksForModule(module, false, false, stands), "while the rocket is away too");
        assertTrue(asksForModule(module, false, false, null), "far from the site");
        assertFalse(asksForModule(GOAL, false, false, stands), "a goal is open");
        assertFalse(asksForModule(CHOOSE, false, false, stands), "a goal is to be chosen");
        assertFalse(asksForModule(module, true, false, stands), "a tutorial step asks for something else");
        assertFalse(asksForModule(module, false, true, null), "the kit is to be placed");
        assertFalse(asksForModule(module, false, false, new GoalReminder.Site(TOWER, List.of(), null, null)), "the site is unfinished");
    }

    @Test
    void asksToPlaceTheKitBeforeTheModuleItCannotTakeYet() {
        assertEquals(Component.translatable("gui.arffornia.next.place_elevator"), GoalReminder.of(ClientboundUpdateTargetNamePacket.module(), false, true, true, null, QUAY).title());
    }

    @Test
    void namesTheBuildStepBeforeTheModuleTheSiteCannotTakeYet() {
        assertEquals(TOWER, near(ClientboundUpdateTargetNamePacket.module(), new GoalReminder.Site(TOWER, List.of(), null, null)).title());
    }

    @Test
    void namesTheBuildStepWhileTheSiteIsUnfinished() {
        assertEquals(TOWER, near(CHOOSE, new GoalReminder.Site(TOWER, List.of(), null, null)).title());
    }

    @Test
    void namesTheBuildStepWhenTheGoalWasChosenBeforeTheQuayStands() {
        GoalReminder shown = near(GOAL, new GoalReminder.Site(TOWER, List.of(), null, null));

        assertEquals(TOWER, shown.title());
        assertEquals(List.of(line("at_post")), shown.notes());
    }

    @Test
    void asksForAGoalOnceTheSiteStands() {
        assertEquals(CHOOSE.targetName(), near(CHOOSE, new GoalReminder.Site(null, List.of(), null, null)).title());
    }

    @Test
    void sendsToTheLaunchPostWhenTheGraphCannotOpen() {
        GoalReminder shown = GoalReminder.of(CHOOSE, false, false, false, new GoalReminder.Site(null, List.of(), null, null), QUAY);

        assertFalse(shown.opensGraph());
        assertEquals(List.of(line("at_post")), shown.notes());
    }

    @Test
    void offersNoKeyToAGraphThatCannotOpenAwayFromTheSite() {
        assertFalse(GoalReminder.of(CHOOSE, false, false, false, null, QUAY).opensGraph());
    }

    @Test
    void asksToPlaceTheKitInTheBagBeforeChoosingAGoal() {
        assertEquals(Component.translatable("gui.arffornia.next.place_elevator"), GoalReminder.of(CHOOSE, false, true, true, null, QUAY).title());
    }

    @Test
    void doesNotAskToPlaceASecondKitWhileTheSiteIsTooFarAwayToSee() {
        assertEquals(CHOOSE.targetName(), GoalReminder.of(CHOOSE.withSite(true), false, true, true, null, QUAY).title());
    }

    @Test
    void showsTheFirstItemTheGoalStillWaitsForAndWhere() {
        GoalReminder shown = near(GOAL, new GoalReminder.Site(TOWER, List.of(PAID, SHORT), null, null));

        assertEquals(SHORT, shown.next());
        assertEquals(List.of(carried(12), QUAY), shown.notes());
    }

    @Test
    void saysHowToGetAnItemTheBagIsShortOf() {
        GoalReminder shown = near(GOAL, new GoalReminder.Site(null, List.of(new GoalReminder.Share(null, 4, 16, 11)), null, null));

        assertEquals(List.of(carried(11), Component.translatable("hud.arffornia.target.how", Component.keybind("key.arffornia.help")), QUAY), shown.notes());
    }

    @Test
    void keepsTheLessonToTakeAheadOfTheUnfinishedSite() {
        GoalReminder shown = near(ClientboundUpdateTargetNamePacket.lesson(Component.literal("Your first line")), new GoalReminder.Site(TOWER, List.of(SHORT), null, null));

        assertEquals("Your first line", shown.title().getString());
        assertEquals(3, shown.notes().size());
    }

    @Test
    void tellsToLaunchOnceEverythingIsDelivered() {
        assertEquals(List.of(line("launch")), near(GOAL, new GoalReminder.Site(null, List.of(PAID), null, null)).notes());
    }

    @Test
    void tellsWhenALoadedGoalCanLeaveWhileTheRocketIsAway() {
        assertEquals(List.of(Component.translatable("hud.arffornia.target.ready_in", "1:30")), near(GOAL, new GoalReminder.Site(null, List.of(PAID), "1:11", "1:30")).notes());
    }

    @Test
    void saysWhenTheRocketInFlightIsBack() {
        assertEquals(List.of(line("in_flight"), Component.translatable("gui.arffornia.rocket.back_in", "1:11")),
                near(CHOOSE, new GoalReminder.Site(null, List.of(), "1:11", null)).notes());
    }

    @Test
    void leavesTheActionToATutorialStepOnScreen() {
        GoalReminder shown = GoalReminder.of(CHOOSE, true, true, true, new GoalReminder.Site(TOWER, List.of(), null, null), QUAY);

        assertEquals(CHOOSE.targetName(), shown.title());
        assertEquals(List.of(), shown.notes());
    }

    @Test
    void aGoalToChooseGivesTheKeyThatSaysWhatToDo() {
        assertEquals(List.of(Component.translatable("hud.arffornia.target.what_now", Component.keybind("key.arffornia.help"))),
                GoalReminder.of(CHOOSE, false, false, true, null, QUAY).orHelp(CHOOSE.kind(), false).notes());
    }

    @Test
    void whatThePlayerPickedStaysWithItsHowToTheKeyToReadItAgainAndTheGoal() {
        Component how = Component.literal("Open the map, press C and drag over the squares");

        GoalReminder shown = GoalReminder.following(new Followed(Component.literal("Land of your own"), how, NextStep.Show.PATHS, "own_land"), CHOOSE.targetName());

        assertEquals("Land of your own", shown.title().getString());
        assertEquals(List.of(how, Component.translatable("hud.arffornia.target.read_again", Component.keybind("key.arffornia.help")),
                Component.translatable("hud.arffornia.target.then", CHOOSE.targetName())), shown.notes());
    }
}
