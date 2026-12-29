package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialParserTest {
    private static final ResourceLocation ID = ResourceLocation.parse("arffornia:new_player");

    private static String refusal(Consumer<JsonObject> change) {
        JsonObject file = TutorialFiles.valid();
        change.accept(file);
        return assertThrows(TutorialFormatException.class, () -> TutorialParser.parse(ID, file)).getMessage();
    }

    @Test
    void theSpecExampleLoadsWithItsSteps() throws TutorialFormatException {
        TutorialDef def = TutorialParser.parse(ID, TutorialFiles.valid());

        assertEquals(2, def.steps().size());
        assertEquals("pick_goal", def.steps().get(1).id());
        assertTrue(def.space().isInstanced());
        assertEquals(1, def.rewards().size());
    }

    @Test
    void anUnknownTriggerIsRefusedWithItsPath() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonObject("complete_when").addProperty("trigger", "milestone_wished"));

        assertEquals("steps[1].complete_when.trigger: unknown trigger 'milestone_wished'", message);
    }

    @Test
    void anUnknownActionIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").get(0).getAsJsonObject().addProperty("type", "explode"));

        assertEquals("steps[1].on_enter[0].type: unknown action 'explode'", message);
    }

    @Test
    void aHighlightTurnWithAnUnknownConditionIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").add(JsonParser.parseString(
                "{\"type\": \"highlight\", \"target\": {\"block\": [1, 2, 3]}, \"when\": [{\"type\": \"moon_phase\"}]}")));

        assertTrue(message.endsWith(".when[0]: unknown condition type 'moon_phase'"), message);
    }

    @Test
    void aTeamBlockOtherThanTheSpaceElevatorIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").add(JsonParser.parseString(
                "{\"type\": \"highlight\", \"target\": {\"team_block\": \"minecraft:chest\"}}")));

        assertTrue(message.endsWith(".target.team_block: only arffornia:space_elevator is known per team"), message);
    }

    @Test
    void aTurnOnAHighlightThatIsNoBlockIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").add(JsonParser.parseString(
                "{\"type\": \"highlight\", \"target\": {\"widget\": \"launch\"}, \"when\": [{\"type\": \"in_team\"}]}")));

        assertTrue(message.endsWith(": 'when' and 'text' are for a highlighted block or area"), message);
    }

    @Test
    void aPlaceToStandForAHighlightThatIsNoBlockIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").add(JsonParser.parseString(
                "{\"type\": \"highlight\", \"target\": {\"widget\": \"launch\", \"stand\": [1, 2, 3]}}")));

        assertTrue(message.endsWith(".target.stand: only with a highlighted block or area"), message);
    }

    @Test
    void aPlaceToStandThatIsNoPositionIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").add(JsonParser.parseString(
                "{\"type\": \"highlight\", \"target\": {\"block\": [1, 2, 3], \"stand\": [1, 2]}}")));

        assertTrue(message.contains(".target.stand"), message);
    }

    @Test
    void aPlaceToPutABlockOutsideAPlotIsRefused() {
        String message = refusal(file -> {
            file.add("space", JsonParser.parseString("{\"type\": \"world\"}"));
            TutorialFiles.step(file, 0).add("complete_when", JsonParser.parseString(
                    "{\"trigger\": \"place_block\", \"block\": \"minecraft:stone\", \"pos\": [1, 2, 3]}"));
        });

        assertEquals("steps[0].complete_when.pos: only in a tutorial plot, with the 'block' to place there", message);
    }

    @Test
    void aPlaceForATagIsRefusedSinceOnlyOneBlockCanBeAskedForThere() {
        String message = refusal(file -> {
            file.add("space", JsonParser.parseString("{\"type\": \"instanced\", \"template\": \"arffornia:tutorial/new_player\"}"));
            TutorialFiles.step(file, 0).add("complete_when", JsonParser.parseString(
                    "{\"trigger\": \"place_block\", \"block\": \"#minecraft:planks\", \"pos\": [1, 2, 3]}"));
        });

        assertEquals("steps[0].complete_when.pos: needs one block, not a tag", message);
    }

    @Test
    void ingredientsOfSeveralItemsAreRefused() {
        String message = refusal(file -> file.add("requires", JsonParser.parseString("[{\"type\": \"has_ingredients\", \"item\": [\"minecraft:stone\", \"minecraft:dirt\"]}]")));

        assertEquals("requires[0]: condition 'has_ingredients' needs one item id", message);
    }

    @Test
    void ingredientsOfATagAreRefused() {
        String message = refusal(file -> file.add("requires", JsonParser.parseString("[{\"type\": \"has_ingredients\", \"item\": \"#minecraft:planks\"}]")));

        assertEquals("requires[0]: condition 'has_ingredients' needs one item id", message);
    }

    @Test
    void anUnknownConditionIsRefused() {
        String message = refusal(file -> file.add("requires", JsonParser.parseString("[{\"type\": \"moon_phase\"}]")));

        assertEquals("requires[0]: unknown condition type 'moon_phase'", message);
    }

    @Test
    void aStepWithoutSolutionIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).remove("solution"));

        assertEquals("steps[1].solution: required", message);
    }

    @Test
    void aTriggerArgumentItDoesNotHaveIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonObject("complete_when").addProperty("milestones", "first_power"));

        assertEquals("steps[1].complete_when.milestones: trigger 'milestone_targeted' has no argument 'milestones'", message);
    }

    @Test
    void aFileWhoseIdDoesNotMatchItsPathIsRefused() {
        String message = refusal(file -> file.addProperty("id", "arffornia:other"));

        assertTrue(message.startsWith("id:"), message);
    }

    @Test
    void anActionThatChangesThePlotIsRefusedInTheRealWorld() {
        String message = refusal(file -> file.add("space", JsonParser.parseString("{\"type\": \"world\"}")));

        assertEquals("steps[1].on_complete[0]: action 'power_on' only runs inside a tutorial plot", message);
    }

    @Test
    void aClientReportCannotCompleteTheLastStepOfARewardedTutorial() {
        String message = refusal(file -> TutorialFiles.step(file, 1).add("complete_when", JsonParser.parseString("{\"trigger\": \"confirm\"}")));

        assertTrue(message.contains("cannot be completed by a client report"), message);
    }

    @Test
    void refusesARewardOnlyTheWebsiteCanGive() {
        String message = refusal(file -> file.add("rewards", JsonParser.parseString("[{\"type\": \"cosmetic\", \"key\": \"arffornia:title/tinkerer\"}]")));

        assertEquals("rewards[0]: cosmetic: only the website gives it", message);
    }

    @Test
    void anInvalidRewardIsRefused() {
        String message = refusal(file -> file.add("rewards", JsonParser.parseString("[{\"type\": \"key\", \"crate\": \"arffornia:streak\", \"count\": 0}]")));

        assertEquals("rewards[0]: key: invalid crate or count", message);
    }

    @Test
    void anAbsoluteAreaIsRequiredOutsideAPlot() {
        String message = refusal(file -> {
            file.add("space", JsonParser.parseString("{\"type\": \"world\"}"));
            file.add("rewards", new JsonArray());
            JsonObject step = TutorialFiles.step(file, 1);
            step.remove("on_complete");
            step.add("complete_when", JsonParser.parseString("{\"trigger\": \"enter_area\", \"area\": {\"from\": [0, 0, 0], \"to\": [1, 1, 1]}}"));
        });

        assertEquals("steps[1].complete_when.area.relative: an area outside a plot is absolute, set \"relative\": false", message);
    }

    @Test
    void aTipNeedsACategory() {
        String message = refusal(file -> {
            file.add("space", JsonParser.parseString("{\"type\": \"tips\"}"));
            file.add("rewards", new JsonArray());
            TutorialFiles.step(file, 1).remove("on_complete");
        });

        assertEquals("steps[0].category: required in a tips tutorial", message);
    }

    @Test
    void aFreeTextNeedsEnglish() {
        String message = refusal(file -> TutorialFiles.step(file, 1).add("hint", JsonParser.parseString("{\"fr\": \"Appuie sur G\"}")));

        assertEquals("steps[1].hint.en: a free text needs English, the fallback", message);
    }

    @Test
    void twoStepsWithTheSameIdAreRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).addProperty("id", "arrival"));

        assertEquals("steps[1].id: 'arrival' is used twice", message);
    }

    private static JsonObject tour(int shots, int seconds) {
        JsonArray list = new JsonArray();
        for (int i = 0; i < shots; i++) {
            list.add(JsonParser.parseString("{\"points\": [[0, 6, 0], [4, 6, 4]], \"seconds\": " + seconds + ", \"caption\": \"tutorial.arffornia.new_player.preview.pad\"}"));
        }
        JsonObject args = new JsonObject();
        args.addProperty("type", "camera_tour");
        args.add("shots", list);
        return args;
    }

    @Test
    void aCameraTourLoadsWithCaptionedShots() throws TutorialFormatException {
        JsonObject file = TutorialFiles.valid();
        TutorialFiles.step(file, 1).getAsJsonArray("on_enter").set(0, tour(4, 8));

        TutorialDef def = TutorialParser.parse(ID, file);

        assertEquals("camera_tour", def.steps().get(1).onEnter().get(0).type());
    }

    @Test
    void aCameraTourLongerThanFortySecondsIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").set(0, tour(5, 9)));

        assertEquals("steps[1].on_enter[0].shots: the shots last 45.0 s, more than 40 s", message);
    }

    private static JsonObject tourNaming(String target) {
        JsonObject tour = tour(1, 5);
        tour.getAsJsonArray("shots").get(0).getAsJsonObject().add("target", JsonParser.parseString(target));
        return tour;
    }

    @Test
    void aShotMayNameOneBoxOfThePlot() throws TutorialFormatException {
        JsonObject file = TutorialFiles.valid();
        TutorialFiles.step(file, 1).getAsJsonArray("on_enter").set(0, tourNaming("{\"from\": [1, 5, 1], \"to\": [3, 7, 3]}"));

        assertEquals("camera_tour", TutorialParser.parse(ID, file).steps().get(1).onEnter().get(0).type());
    }

    @Test
    void aShotTargetWithoutItsTwoCornersIsRefused() {
        String message = refusal(file -> TutorialFiles.step(file, 1).getAsJsonArray("on_enter").set(0, tourNaming("{\"from\": [1, 5, 1]}")));

        assertEquals("steps[1].on_enter[0].shots[0].target: 'from' and 'to', two corners of the thing the shot's caption names", message);
    }
}
