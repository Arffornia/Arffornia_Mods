package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FollowedTest {
    private static final Component LAND = Component.literal("Land of your own");

    @AfterEach
    void forget() {
        Followed.follow(null);
    }

    @Test
    void aQuestLeavesTheScreenOnceItIsDone() {
        Followed.follow(new Followed(LAND, null, Show.PATHS, "own_land"));

        Followed.questDone(Component.literal("Land of your own"));

        assertNull(Followed.current());
    }

    @Test
    void anotherQuestDoneLeavesThePickedOne() {
        Followed.follow(new Followed(LAND, null, Show.PATHS, "own_land"));

        Followed.questDone(Component.literal("First grimoire"));

        assertNotNull(Followed.current());
    }

    @Test
    void aGuidePageOrAQuestStaysToBeDoneAMenuDoesNot() {
        assertTrue(Followed.isToBeDone(Show.GUIDE, "getting-started/building.md"));
        assertTrue(Followed.isToBeDone(Show.PATHS, "own_land"));
        assertFalse(Followed.isToBeDone(Show.PATHS, ""));
        assertFalse(Followed.isToBeDone(Show.GOALS, ""));
    }

    @Test
    void anItemToGatherIsKeptWithoutItsAmounts() {
        Component counted = Component.translatable("gui.arffornia.next.get_item", 12, Component.literal("Steel"));

        assertEquals(new Followed(Component.literal("Steel"), null, Show.RECIPE, "arffornia:steel"),
                Followed.picked(counted, Component.literal("5 of 17"), Show.RECIPE, "arffornia:steel"));
    }

    @Test
    void theIdeaOfAnItemAlreadyKeptIsTheSameOne() {
        Followed steel = new Followed(Component.literal("Steel"), null, Show.RECIPE, "arffornia:steel");

        assertTrue(steel.isSameAs(Component.literal("Get 12 more: Steel"), Show.RECIPE, "arffornia:steel"));
    }
}
