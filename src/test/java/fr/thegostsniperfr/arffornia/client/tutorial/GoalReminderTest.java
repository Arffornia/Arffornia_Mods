package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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

    @Test
    void namesTheBuildStepWhileTheSiteIsUnfinished() {
        assertEquals(TOWER, near(CHOOSE, new GoalReminder.Site(TOWER, List.of(), null)).title());
    }

    @Test
    void namesTheBuildStepWhenTheGoalWasChosenBeforeTheQuayStands() {
        GoalReminder shown = near(GOAL, new GoalReminder.Site(TOWER, List.of(), null));

        assertEquals(TOWER, shown.title());
        assertEquals(List.of(line("at_post")), shown.notes());
    }

    @Test
    void asksForAGoalOnceTheSiteStands() {
        assertEquals(CHOOSE.targetName(), near(CHOOSE, new GoalReminder.Site(null, List.of(), null)).title());
    }

    @Test
    void sendsToTheLaunchPostWhenTheGraphCannotOpen() {
        GoalReminder shown = GoalReminder.of(CHOOSE, false, false, false, new GoalReminder.Site(null, List.of(), null), QUAY);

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
        GoalReminder shown = near(GOAL, new GoalReminder.Site(TOWER, List.of(PAID, SHORT), null));

        assertEquals(SHORT, shown.next());
        assertEquals(List.of(QUAY), shown.notes());
    }

    @Test
    void saysHowToGetAnItemTheBagIsShortOf() {
        GoalReminder shown = near(GOAL, new GoalReminder.Site(null, List.of(new GoalReminder.Share(null, 4, 16, 11)), null));

        assertEquals(List.of(Component.translatable("hud.arffornia.target.how", Component.keybind("key.arffornia.help")), QUAY), shown.notes());
    }

    @Test
    void keepsTheLessonToTakeAheadOfTheUnfinishedSite() {
        GoalReminder shown = near(ClientboundUpdateTargetNamePacket.lesson(Component.literal("Your first line")), new GoalReminder.Site(TOWER, List.of(SHORT), null));

        assertEquals("Your first line", shown.title().getString());
        assertEquals(3, shown.notes().size());
    }

    @Test
    void tellsToLaunchOnceEverythingIsDelivered() {
        assertEquals(List.of(line("launch")), near(GOAL, new GoalReminder.Site(null, List.of(PAID), null)).notes());
    }

    @Test
    void saysWhenTheRocketInFlightIsBack() {
        assertEquals(List.of(line("in_flight"), Component.translatable("gui.arffornia.rocket.back_in", "1:11")),
                near(CHOOSE, new GoalReminder.Site(null, List.of(), "1:11")).notes());
    }

    @Test
    void leavesTheActionToATutorialStepOnScreen() {
        GoalReminder shown = GoalReminder.of(CHOOSE, true, true, true, new GoalReminder.Site(TOWER, List.of(), null), QUAY);

        assertEquals(CHOOSE.targetName(), shown.title());
        assertEquals(List.of(), shown.notes());
    }
}
