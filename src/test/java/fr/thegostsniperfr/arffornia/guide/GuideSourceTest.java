package fr.thegostsniperfr.arffornia.guide;

import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.datagen.GuideMarkdown;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideSourceTest {
    private static final Path GUIDE = Path.of("src/main/resources/assets/arffornia/guides/arffornia/guide");
    private static final List<String[]> LAYERS = List.of(new String[]{"AB", "BB"}, new String[]{"A "});
    private static final Map<Character, String> IDS = Map.of('A', "arffornia:machine_casing", 'B', "minecraft:bricks");

    @Test
    void multiblockPage_listsBlockCountsMostNumerousFirst() {
        String page = GuideMarkdown.multiblockPage(GuideMarkdown.Language.EN, "Test", "arffornia:ctrl", LAYERS, IDS, "");

        assertTrue(page.contains("| <ItemLink id=\"minecraft:bricks\" /> | 3 |\n| <ItemLink id=\"arffornia:machine_casing\" /> | 2 |"), page);
    }

    @Test
    void multiblockPage_hasOneSceneForTheWholeStructureAndOnePerLayer() {
        String page = GuideMarkdown.multiblockPage(GuideMarkdown.Language.EN, "Test", "arffornia:ctrl", LAYERS, IDS, "");

        assertEquals(3, page.split("<GameScene", -1).length - 1);
    }

    @Test
    void multiblockPage_placesEachLayerAtGroundLevelInItsOwnScene() {
        String page = GuideMarkdown.multiblockPage(GuideMarkdown.Language.EN, "Test", "arffornia:ctrl", LAYERS, IDS, "");

        String secondLayer = page.substring(page.indexOf("### Layer 2 of 2"));
        assertTrue(secondLayer.contains("<Block id=\"arffornia:machine_casing\" x=\"0\" y=\"0\" z=\"0\" />"), secondLayer);
    }

    @Test
    void multiblockPage_isTranslated() {
        String page = GuideMarkdown.multiblockPage(GuideMarkdown.Language.FR, "Test", "arffornia:ctrl", LAYERS, IDS, "");

        assertTrue(page.contains("### Couche 2 sur 2"), page);
    }

    @Test
    void multiblockPage_endsWithTheLastStep_wrenchInHandAndRightClickOnTheController() {
        String wrench = "<ItemLink id=\"arffornia:wrench\" />";
        String controller = "<ItemLink id=\"arffornia:ctrl\" />";

        String en = GuideMarkdown.multiblockPage(GuideMarkdown.Language.EN, "Test", "arffornia:ctrl", LAYERS, IDS, "");
        String fr = GuideMarkdown.multiblockPage(GuideMarkdown.Language.FR, "Test", "arffornia:ctrl", LAYERS, IDS, "");

        assertTrue(en.endsWith("### Last step\n\nHold the " + wrench + " and right-click the " + controller + ". The blocks become the machine.\n"), en);
        assertTrue(fr.endsWith("### Dernière étape\n\nPrends la " + wrench + " en main et fais un clic droit sur " + controller + ". Les blocs deviennent la machine.\n"), fr);
    }

    @Test
    void everyMultiblockHasAPageInBothLanguages() throws IOException {
        Path generated = Path.of("src/generated/resources");
        try (Stream<Path> definitions = Files.list(generated.resolve("data/arffornia/multiblock"))) {
            for (Path definition : definitions.toList()) {
                String page = "multiblocks/" + definition.getFileName().toString().replace(".json", ".md");
                Path guide = generated.resolve("assets/arffornia/guides/arffornia/guide");

                assertTrue(Files.exists(guide.resolve(page)) && Files.exists(guide.resolve("_fr_fr").resolve(page)), "missing guide page " + page);
            }
        }
    }

    @Test
    void everyDefaultPageHasAFrenchTranslation() throws IOException {
        try (Stream<Path> pages = Files.walk(GUIDE)) {
            List<Path> handWritten = pages.filter(path -> path.toString().endsWith(".md"))
                    .map(GUIDE::relativize)
                    .filter(path -> !path.startsWith("_fr_fr"))
                    .toList();

            assertTrue(!handWritten.isEmpty());
            for (Path page : handWritten) {
                assertTrue(Files.exists(GUIDE.resolve("_fr_fr").resolve(page)), "missing French page " + page);
            }
        }
    }

    @Test
    void everyPageDeclaresNavigationOrItIsTheRoot() throws IOException {
        Pattern navigation = Pattern.compile("(?s)\\A---\\nnavigation:.*?\\n---\\n");
        try (Stream<Path> pages = Files.walk(GUIDE)) {
            for (Path page : pages.filter(path -> path.toString().endsWith(".md")).toList()) {
                assertTrue(navigation.matcher(Files.readString(page)).find(), "no navigation front matter in " + page);
            }
        }
    }

    /** GuideME 21.1.9, the version of the pack, shows a red error or ignores what is not listed here. */
    private static final Map<String, Set<String>> SUPPORTED = Map.of(
            "ItemLink", Set.of("id"),
            "ItemImage", Set.of("id", "scale"),
            "RecipeFor", Set.of("id"),
            "GameScene", Set.of("zoom"),
            "Block", Set.of("id", "x", "y", "z", "p:facing", "p:axis"),
            "SubPages", Set.of("id", "icons"),
            "CommandLink", Set.of("command", "title", "close"),
            "Row", Set.of("gap"),
            "Column", Set.of("gap"));
    private static final Pattern TAG = Pattern.compile("<([A-Z][A-Za-z]*)((?:\\s+[a-z:]+(?:=(?:\"[^\"]*\"|\\{[^}]*}))?)*)\\s*/?>");
    private static final Pattern ATTRIBUTE = Pattern.compile("([a-z:]+)(?:=(?:\"[^\"]*\"|\\{[^}]*}))?");

    /** Path below the guide folder to text, hand-written and generated. */
    private static Map<String, String> allPages() throws IOException {
        Map<String, String> pages = new TreeMap<>();
        for (Path root : List.of(GUIDE, Path.of("src/generated/resources/assets/arffornia/guides/arffornia/guide"))) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".md")).toList()) {
                    pages.put(root.relativize(file).toString(), Files.readString(file));
                }
            }
        }
        return pages;
    }

    @Test
    void everyTagAndAttributeExistsInThePacksGuideMe() throws IOException {
        List<String> unknown = new ArrayList<>();
        allPages().forEach((page, text) -> TAG.matcher(text).results().forEach(tag -> {
            Set<String> known = SUPPORTED.get(tag.group(1));
            if (known == null) {
                unknown.add(page + ": <" + tag.group(1) + ">");
            } else {
                ATTRIBUTE.matcher(tag.group(2)).results().map(attribute -> attribute.group(1)).filter(name -> !known.contains(name))
                        .forEach(name -> unknown.add(page + ": <" + tag.group(1) + " " + name + ">"));
            }
        }));

        assertEquals(List.of(), unknown);
    }

    @Test
    void everyLinkToAnItemOfOursHasExactlyOnePage() throws IOException {
        Pattern owned = Pattern.compile("(?s)\\A---\\n.*?\\nitem_ids:\\n((?:  - [^\\n]+\\n)+)");
        Pattern link = Pattern.compile("<ItemLink id=\"(arffornia:[^\"]+)\"");
        Map<String, List<String>> owners = new TreeMap<>();
        Set<String> linked = new TreeSet<>();
        allPages().forEach((page, text) -> {
            link.matcher(text).results().forEach(found -> linked.add(found.group(1)));
            if (!page.startsWith("_fr_fr")) {
                owned.matcher(text).results().flatMap(found -> found.group(1).lines()).forEach(line -> owners.computeIfAbsent(line.substring(4), id -> new ArrayList<>()).add(page));
            }
        });

        linked.removeIf(id -> owners.getOrDefault(id, List.of()).size() == 1);
        assertEquals(Set.of(), linked, "GuideME prints an error for a link to an item without a page: name it in the item_ids of one page");
    }

    /** A link to an item the player's pack does not have is an error in red. */
    @Test
    void everyItemOfAnotherModIsInTheSmallPack() throws IOException {
        Set<String> items = new HashSet<>();
        try (var in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(Path.of("src/test/resources/progression/small-pack.registry.json.gz"))), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("items").forEach(item -> items.add(item.getAsString()));
        }
        Pattern id = Pattern.compile("<(?:ItemLink|ItemImage|RecipeFor|Block) id=\"([^\"]+)\"");
        Set<String> missing = new TreeSet<>();
        allPages().forEach((page, text) -> id.matcher(text).results().map(found -> found.group(1))
                .filter(item -> !item.startsWith("arffornia:") && !items.contains(item)).forEach(item -> missing.add(page + ": " + item)));

        assertEquals(Set.of(), missing);
    }
}
