package fr.thegostsniperfr.arffornia.lesson;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The files of the lessons; whether the blocks they name exist is for LessonGameTests, which has the pack mods. */
class LessonFilesTest {
    private static final Path LESSONS = Path.of("src/main/resources/assets/arffornia/lessons");

    static Stream<Path> files() throws IOException {
        try (Stream<Path> files = Files.list(LESSONS)) {
            return files.toList().stream();
        }
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    @ParameterizedTest
    @MethodSource("files")
    void everyLessonLoadsAndEveryWordOfItsFileIsUnderstood(Path file) throws IOException {
        JsonObject written = json(file);

        JsonElement read = Lesson.CODEC.encodeStart(JsonOps.INSTANCE, Lesson.parse(written)).getOrThrow();

        assertEquals("", lost(written, read, ""));
    }

    /** The first field of {@code written} that {@code read} does not have: a misspelt optional field is silently left out otherwise. */
    private static String lost(JsonElement written, JsonElement read, String at) {
        if (written instanceof JsonObject object) {
            for (Map.Entry<String, JsonElement> field : object.entrySet()) {
                String name = at + "/" + field.getKey();
                JsonElement known = read.getAsJsonObject().get(field.getKey());
                String inside = known == null ? name : lost(field.getValue(), known, name);
                if (!inside.isEmpty()) {
                    return inside;
                }
            }
        } else if (written instanceof JsonArray array) {
            for (int i = 0; i < array.size(); i++) {
                String inside = lost(array.get(i), read.getAsJsonArray().get(i), at + "/" + i);
                if (!inside.isEmpty()) {
                    return inside;
                }
            }
        }
        return "";
    }

    @ParameterizedTest
    @MethodSource("files")
    void noTextHasALongDash(Path file) throws IOException {
        assertTrue(!Files.readString(file).matches("(?s).*[\u2013\u2014].*"));
    }

    @Test
    void aLessonWithoutItsFrenchIsRefused() throws IOException {
        JsonObject lesson = json(LESSONS.resolve("connect_chests.json"));
        lesson.getAsJsonObject("title").remove("fr");

        assertThrows(JsonParseException.class, () -> Lesson.parse(lesson));
    }

    @Test
    void aLineOfBlocksIsLaidFromItsFirstToItsLast() {
        Lesson.Placed line = new Lesson.Placed(ResourceLocation.parse("minecraft:stone"), Map.of(), new BlockPos(3, 0, 0), Optional.of(new BlockPos(1, 0, 0)));

        assertEquals(List.of(new BlockPos(3, 0, 0), new BlockPos(2, 0, 0), new BlockPos(1, 0, 0)), line.positions());
    }
}
