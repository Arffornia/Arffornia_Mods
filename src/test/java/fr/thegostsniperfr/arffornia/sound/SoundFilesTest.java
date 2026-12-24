package fr.thegostsniperfr.arffornia.sound;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundFilesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/arffornia");
    /** Layers laid over the near roar, which already has its subtitle. */
    private static final Set<String> LAYERS = Set.of("rocket.roar_deep", "rocket.roar_crackle");

    private static JsonObject json(String file) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve(file))).getAsJsonObject();
    }

    private static Set<String> registered() throws IllegalAccessException {
        Set<String> names = new TreeSet<>();
        for (Field field : ModSounds.class.getDeclaredFields()) {
            field.setAccessible(true);
            Object value = field.get(null);
            if (value instanceof DeferredHolder<?, ?> holder) {
                names.add(holder.getId().getPath());
            } else if (value instanceof ModSounds.Machine machine) {
                Stream.<DeferredHolder<SoundEvent, SoundEvent>>of(machine.idle(), machine.start(), machine.working(), machine.stop())
                        .forEach(holder -> names.add(holder.getId().getPath()));
            }
        }
        return names;
    }

    @Test
    void everyRegisteredSound_hasItsEntryAndNoOther() throws Exception {
        assertEquals(registered(), new TreeSet<>(json("sounds.json").keySet()));
    }

    @Test
    void everyEntry_hasAMonoFileThatIsNotStreamed_andAReasonableDistance() throws IOException {
        Set<String> used = new TreeSet<>();
        for (var entry : json("sounds.json").entrySet()) {
            for (JsonElement sound : entry.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                JsonObject file = sound.getAsJsonObject();
                String name = file.get("name").getAsString().substring("arffornia:".length()) + ".ogg";
                used.add(name);
                byte[] head = Files.readAllBytes(ASSETS.resolve("sounds").resolve(name));
                int vorbis = new String(head, 0, 64, StandardCharsets.ISO_8859_1).indexOf("\u0001vorbis");
                assertEquals(1, head[vorbis + 11], name + ": only a mono sound fades with the distance");
                assertFalse(file.has("stream"), name + ": a streamed loop has a gap");
                int distance = file.get("attenuation_distance").getAsInt();
                assertTrue(distance <= (entry.getKey().startsWith("machine.") ? 16 : 480), entry.getKey() + " carries " + distance + " blocks");
            }
        }
        try (Stream<Path> files = Files.walk(ASSETS.resolve("sounds"))) {
            assertEquals(used, files.filter(Files::isRegularFile).map(path -> ASSETS.resolve("sounds").relativize(path).toString())
                    .collect(Collectors.toCollection(TreeSet::new)));
        }
    }

    @Test
    void everySound_hasASubtitleInBothLanguages() throws IOException {
        JsonObject english = json("lang/en_us.json"), french = json("lang/fr_fr.json");
        for (var entry : json("sounds.json").entrySet()) {
            JsonObject sound = entry.getValue().getAsJsonObject();
            assertEquals(LAYERS.contains(entry.getKey()), !sound.has("subtitle"), entry.getKey());
            if (sound.has("subtitle")) {
                String key = sound.get("subtitle").getAsString();
                assertTrue(english.has(key) && french.has(key), key);
            }
        }
    }
}
