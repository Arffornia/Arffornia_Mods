package fr.thegostsniperfr.arffornia.progression;

import com.google.gson.Gson;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressionModelNextGoalsTest {
    private static final ProgressionModel MODEL = ProgressionModel.of(new Gson().fromJson("""
            {"version": 1, "milestones": [
              {"key": "tutorial/first", "stage": 1, "requires": [], "unlocks": [{"item": "minecraft:lever"}]},
              {"key": "tutorial/second", "stage": 1, "requires": ["tutorial/first"], "unlocks": [{"item": "#c:gears"}],
               "validation": {"items": [{"item": "minecraft:piston", "count": 2}]}},
              {"key": "create/busy", "stage": 1, "requires": []},
              {"key": "create/after", "stage": 1, "requires": ["create/busy"]},
              {"key": "create/quiet", "stage": 1, "requires": []},
              {"key": "ae2/later", "stage": 2, "requires": []}
            ]}""", ArfforniaApiDtos.ModelDocument.class), "etag");

    private static ProgressionSnapshot team(String target, int openStage, String... done) {
        return new ProgressionSnapshot(1, Set.of(), null, false, Set.of(done), openStage, target);
    }

    @Test
    void whatTheLastGoalOpenedComesFirstThenOneMilestonePerGraph() {
        assertEquals(List.of("tutorial/second", "create/busy", "ae2/later"), MODEL.nextGoals(team("tutorial/first", 2, "tutorial/first"), 3));
    }

    @Test
    void closedStagesFinishedMilestonesAndMissingPrerequisitesAreNeverProposed() {
        assertEquals(List.of("create/busy", "tutorial/second", "create/quiet"), MODEL.nextGoals(team(null, 1, "tutorial/first"), 10));
    }

    @Test
    void nothingIsProposedBeforeTheKeyedStateIsKnownOrOnceTheTeamIsRetired() {
        assertTrue(MODEL.nextGoals(new ProgressionSnapshot(1, Set.of(), null, false), 3).isEmpty());
        assertTrue(MODEL.nextGoals(new ProgressionSnapshot(1, Set.of(), null, true, Set.of(), 1), 3).isEmpty());
    }

    @Test
    void onlyTheGoalsOfTheStageTheTeamCanPickNowAreCounted() {
        assertEquals(3, MODEL.countOpen(1, team(null, 1)));
        assertEquals(2, MODEL.countOpen(1, team(null, 1, "create/busy", "create/quiet")));
        assertEquals(0, MODEL.countOpen(2, team(null, 1)));
    }

    @Test
    void iconIsTheFirstUnlockElseTheFirstDeliveryAndNeverATag() {
        assertEquals("minecraft:lever", MODEL.milestones().get("tutorial/first").icon());
        assertEquals("minecraft:piston", MODEL.milestones().get("tutorial/second").icon());
        assertEquals("", MODEL.milestones().get("create/busy").icon());
    }

    @Test
    void aFinishedMilestoneIsNotAnOpenTarget() {
        assertTrue(team("tutorial/first", 1).hasOpenTarget());
        assertFalse(team("tutorial/first", 1, "tutorial/first").hasOpenTarget());
        assertFalse(new ProgressionSnapshot(1, Set.of(7), 7, false).hasOpenTarget());
        assertFalse(team(null, 1).hasOpenTarget());
    }
}
