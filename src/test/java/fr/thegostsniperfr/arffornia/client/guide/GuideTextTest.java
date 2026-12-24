package fr.thegostsniperfr.arffornia.client.guide;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shipped pages, in both languages, as a player of the full pack and one of the small pack read them. */
class GuideTextTest {
    /** No recipe runs in these machines yet, so {@code MachineWork.useful} leaves them out. */
    private static final Set<String> IDLE = Set.of("arffornia:injector_controller", "arffornia:spectrometer_core", "arffornia:calorimeter_core",
            "arffornia:quantum_trap_core", "arffornia:void_analyser_core");

    private static Map<String, String> pages() throws IOException {
        Map<String, String> pages = new TreeMap<>();
        for (String source : List.of("main", "generated")) {
            Path root = Path.of("src/" + source + "/resources/assets/arffornia/guides/arffornia/guide");
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".md")).toList()) {
                    pages.put(root.relativize(file).toString(), Files.readString(file));
                }
            }
        }
        return pages;
    }

    private static Set<String> smallPackMods() throws IOException {
        try (var in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(Path.of("src/test/resources/progression/small-pack.registry.json.gz"))), StandardCharsets.UTF_8)) {
            JsonObject registry = JsonParser.parseReader(in).getAsJsonObject();
            return registry.getAsJsonArray("items").asList().stream().map(item -> item.getAsString().split(":")[0]).collect(Collectors.toSet());
        }
    }

    private static String inSmallPack(String page) throws IOException {
        return GuideText.forPack(page, smallPackMods()::contains, id -> !IDLE.contains(id));
    }

    @Test
    void nothingChangesInAPackThatHasEveryModAndMachine() throws IOException {
        pages().forEach((name, text) -> assertEquals(text, GuideText.forPack(text, mod -> true, id -> true), name));
    }

    @Test
    void theSmallPackReadsNothingAboutAModItDoesNotHave() throws IOException {
        Set<String> mods = smallPackMods();
        List<String> absent = GuideText.OPTIONAL_MODS.entrySet().stream().filter(mod -> !mods.contains(mod.getValue())).map(Map.Entry::getKey).toList();
        assertTrue(absent.contains("Oritech"), absent::toString);

        List<String> named = new ArrayList<>();
        for (Map.Entry<String, String> page : pages().entrySet()) {
            String text = inSmallPack(page.getValue());
            absent.stream().filter(text::contains).forEach(mod -> named.add(page.getKey() + ": " + mod));
        }

        assertEquals(List.of(), named);
    }

    @Test
    void aPageThatStaysNeverLinksToAMachineThatIsLeftOut() throws IOException {
        List<String> links = new ArrayList<>();
        for (Map.Entry<String, String> page : pages().entrySet()) {
            boolean isLeftOut = IDLE.stream().anyMatch(id -> page.getValue().contains("\n  - " + id + "\n"));
            if (!isLeftOut) {
                String text = inSmallPack(page.getValue());
                IDLE.stream().filter(id -> text.contains("<ItemLink id=\"" + id)).forEach(id -> links.add(page.getKey() + ": " + id));
                assertTrue(!text.contains("Injector") && !text.contains("Injecteur"), page.getKey());
            }
        }

        assertEquals(List.of(), links);
    }

    @Test
    void theRestOfTheParagraphStays() throws IOException {
        for (String page : List.of("components/stage-2.md", "_fr_fr/components/stage-2.md")) {
            String before = pages().get(page);
            String after = inSmallPack(before);

            assertTrue(after.contains("1812).\n"), page);
            assertEquals(before.lines().count(), after.lines().count(), page);
        }
    }

    @Test
    void everyModASentenceStartsWithIsKnown() throws IOException {
        Pattern start = Pattern.compile("\\. (?:With|Avec) (\\p{Lu}[^,]*?)(?:,| (?:and|et) )");
        Set<String> known = Stream.concat(GuideText.OPTIONAL_MODS.keySet().stream(), Stream.of("Create")).collect(Collectors.toSet());

        List<String> unknown = pages().entrySet().stream().flatMap(page -> start.matcher(page.getValue()).results().map(found -> found.group(1))
                .filter(mod -> !known.contains(mod)).map(mod -> page.getKey() + ": " + mod)).toList();

        assertEquals(List.of(), unknown);
    }
}
