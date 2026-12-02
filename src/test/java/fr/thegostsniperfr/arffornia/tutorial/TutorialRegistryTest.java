package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorialRegistryTest {
    private static final ResourceLocation ID = ResourceLocation.parse("arffornia:new_player");

    @BeforeEach
    void empty() {
        TutorialRegistry.apply(Map.of());
    }

    private static JsonObject version(int version) {
        JsonObject file = TutorialFiles.valid();
        file.addProperty("version", version);
        return file;
    }

    @Test
    void aBadFileIsRefusedWithItsPathAndThePreviousVersionStays() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))));
        JsonObject broken = version(2);
        broken.remove("steps");

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.<JsonElement, String>left(broken)));

        assertEquals("data/arffornia/arffornia_tutorial/new_player.json: steps: required", errors.getFirst().toString());
        assertEquals(1, TutorialRegistry.get(ID).orElseThrow().version());
    }

    @Test
    void aFileThatIsNotJsonKeepsThePreviousVersion() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))));

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.right("not valid JSON: line 3")));

        assertEquals("data/arffornia/arffornia_tutorial/new_player.json: not valid JSON: line 3", errors.getFirst().toString());
        assertTrue(TutorialRegistry.get(ID).isPresent());
    }

    @Test
    void aNewVersionReplacesTheOldOne() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))));

        TutorialRegistry.apply(Map.of(ID, Either.left(version(2))));

        assertEquals(2, TutorialRegistry.get(ID).orElseThrow().version());
    }

    @Test
    void aRemovedFileRemovesTheTutorial() {
        TutorialRegistry.apply(Map.of(ID, Either.left(version(1))));

        TutorialRegistry.apply(Map.of());

        assertTrue(TutorialRegistry.get(ID).isEmpty());
    }

    @Test
    void aBadNewFileIsRefusedWithoutAnythingToKeep() {
        JsonObject broken = version(1);
        broken.addProperty("format", "arffornia.tutorial/9");

        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(Map.of(ID, Either.<JsonElement, String>left(broken)));

        assertEquals(1, errors.size());
        assertTrue(TutorialRegistry.get(ID).isEmpty());
    }
}
