package fr.thegostsniperfr.arffornia.client.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A connected model with a face without {@code cullface}, or a texture that is not shipped, only fails once the client loads it. */
class ShippedConnectedModelsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/arffornia");

    static List<Path> models() throws IOException {
        List<Path> found = new ArrayList<>();
        try (Stream<Path> files = Files.list(ASSETS.resolve("models/block"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                JsonElement loader = read(file).get("loader");
                if (loader != null && loader.getAsString().equals("arffornia:connected")) {
                    found.add(file);
                }
            }
        }
        return found;
    }

    @ParameterizedTest
    @MethodSource("models")
    void everyFaceIsCulledAndEveryTextureIsShipped(Path file) throws IOException {
        List<String> problems = new ArrayList<>();
        JsonObject model = read(file);

        check(model, problems);
        if (model.has("model")) {
            check(model.getAsJsonObject("model"), problems);
        } else {
            model.getAsJsonArray("tiles").forEach(tile -> tile.getAsJsonArray().forEach(quarter -> check(quarter.getAsJsonObject(), problems)));
        }

        assertEquals(List.of(), problems);
    }

    private static void check(JsonObject part, List<String> problems) {
        if (part.has("textures")) {
            part.getAsJsonObject("textures").entrySet().forEach(texture -> {
                String id = texture.getValue().getAsString();
                if (id.startsWith("arffornia:") && !Files.exists(ASSETS.resolve("textures/" + id.substring("arffornia:".length()) + ".png"))) {
                    problems.add("no texture " + id);
                }
            });
        }
        if (part.has("elements")) {
            part.getAsJsonArray("elements").forEach(element -> element.getAsJsonObject().getAsJsonObject("faces").entrySet().forEach(face -> {
                if (!face.getValue().getAsJsonObject().has("cullface")) {
                    problems.add("no cullface on " + face.getKey() + " of " + element);
                }
            }));
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
