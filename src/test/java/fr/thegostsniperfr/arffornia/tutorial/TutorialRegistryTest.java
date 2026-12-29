package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialRegistryTest {
    private static final ResourceLocation ID = ResourceLocation.parse("arffornia:new_player");
    private static final TutorialRegistry.Content ALL = content(Set.of(), Set.of());

    private static TutorialRegistry.Content content(Set<String> missingItems, Set<String> missingMilestones) {
        return content(missingItems, Set.of(), missingMilestones);
    }

    /** Everything is loaded except the listed items, blocks and sandbox milestones. */
    private static TutorialRegistry.Content content(Set<String> missingItems, Set<String> missingBlocks, Set<String> missingMilestones) {
        return new TutorialRegistry.Content() {
            @Override
            public boolean item(ResourceLocation id) {
                return !missingItems.contains(id.toString());
            }

            @Override
            public boolean block(ResourceLocation id) {
                return !missingBlocks.contains(id.toString());
            }

            @Override
            public boolean sandboxMilestone(String key) {
                return !missingMilestones.contains(key);
            }
        };
    }

    @BeforeEach
    void empty() {
        TutorialRegistry.apply(Map.of(), ALL);
    }

    private static JsonObject version(int version) {
        JsonObject file = TutorialFiles.valid();
        file.addProperty("version", version);
        return file;
    }

    @Test
    void aBadFileIsRefusedWithItsPathAndThePreviousVersionStays() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))), ALL);
        JsonObject broken = version(2);
        broken.remove("steps");

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.<JsonElement, String>left(broken)), ALL);

        assertEquals("data/arffornia/arffornia_tutorial/new_player.json: steps: required", errors.getFirst().toString());
        assertEquals(1, TutorialRegistry.get(ID).orElseThrow().version());
    }

    @Test
    void aFileThatIsNotJsonKeepsThePreviousVersion() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))), ALL);

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.right("not valid JSON: line 3")), ALL);

        assertEquals("data/arffornia/arffornia_tutorial/new_player.json: not valid JSON: line 3", errors.getFirst().toString());
        assertTrue(TutorialRegistry.get(ID).isPresent());
    }

    @Test
    void aNewVersionReplacesTheOldOne() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))), ALL);

        TutorialRegistry.apply(Map.of(ID, Either.left(version(2))), ALL);

        assertEquals(2, TutorialRegistry.get(ID).orElseThrow().version());
    }

    @Test
    void aRemovedFileRemovesTheTutorial() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))), ALL);

        TutorialRegistry.apply(Map.of(), ALL);

        assertTrue(TutorialRegistry.get(ID).isEmpty());
    }

    @Test
    void aBadNewFileIsRefusedWithoutAnythingToKeep() {
        JsonObject broken = version(1);
        broken.addProperty("format", "arffornia.tutorial/9");

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.<JsonElement, String>left(broken)), ALL);

        assertEquals(1, errors.size());
        assertTrue(TutorialRegistry.get(ID).isEmpty());
    }

    @Test
    void aPlotTutorialWhoseSandboxMilestoneIsMissingIsRefusedAndNoPreviousVersionStays() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))), ALL);

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.left(version(2))), content(Set.of(), Set.of("first_power")));

        assertEquals(List.of("data/arffornia/arffornia_tutorial/new_player.json: needs content that did not load: sandbox milestone first_power"),
                errors.stream().map(Object::toString).toList());
        assertTrue(TutorialRegistry.get(ID).isEmpty());
    }

    @Test
    void aTutorialNamingABlockThatIsNotLoadedIsRefused() {
        JsonObject file = version(1);
        TutorialFiles.step(file, 0).add("solution", com.google.gson.JsonParser.parseString(
                "[{\"type\": \"client_report\", \"trigger\": \"cinematic_done\"}, {\"type\": \"place_block\", \"pos\": [0, 1, 0], \"block\": \"create:shaft\"}]"));

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.left(file)), content(Set.of(), Set.of("create:shaft"), Set.of()));

        assertEquals(List.of("data/arffornia/arffornia_tutorial/new_player.json: needs content that did not load: block create:shaft"),
                errors.stream().map(Object::toString).toList());
    }

    @Test
    void aMissingIconOrAnEmptyTagStrandsNoOneSoTheTutorialLoads() {
        JsonObject file = version(1);
        TutorialFiles.step(file, 0).add("complete_when", com.google.gson.JsonParser.parseString(
                "{\"trigger\": \"place_block\", \"block\": \"#create:casings\"}"));
        TutorialFiles.step(file, 0).add("solution", com.google.gson.JsonParser.parseString(
                "[{\"type\": \"place_block\", \"pos\": [0, 1, 0], \"block\": \"minecraft:stone\"}]"));

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.left(file)), content(Set.of("arffornia:space_elevator"), Set.of()));

        assertEquals(List.of(), errors);
    }

    @Test
    void theFieldGuideKeepsItsTipsWhenAnItemOfOneIsMissing() {
        JsonObject file = version(1);
        file.add("space", com.google.gson.JsonParser.parseString("{\"type\": \"tips\"}"));
        file.add("rewards", new com.google.gson.JsonArray());
        file.add("steps", com.google.gson.JsonParser.parseString("""
                [{"id": "crank", "objective": {"en": "Turn it"}, "category": "factory", "priority": "normal",
                  "complete_when": {"trigger": "item_crafted", "item": "create:hand_crank"},
                  "on_complete": [{"type": "toast", "text": {"en": "Turn it"}}], "solution": [{"type": "wait", "seconds": 1}]}]
                """));

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.left(file)), content(Set.of("create:hand_crank"), Set.of()));

        assertEquals(List.of(), errors);
        assertTrue(TutorialRegistry.get(ID).isPresent());
    }

    @Test
    void aBrokenFileWhoseKeptVersionLacksContentCountsOnce() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))), ALL);

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.right("not valid JSON: line 3")), content(Set.of(), Set.of("first_power")));

        assertEquals(1, errors.size());
        assertTrue(TutorialRegistry.get(ID).isEmpty());
    }

    @Test
    void aWorldTutorialNamesTheWebsiteMilestonesSoTheSandboxIsNotAsked() {
        JsonObject world = version(1);
        world.add("space", com.google.gson.JsonParser.parseString("{\"type\": \"world\"}"));
        TutorialFiles.step(world, 1).remove("on_complete");

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.left(world)), content(Set.of(), Set.of("first_power")));

        assertEquals(List.of(), errors);
    }
}
