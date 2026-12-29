package fr.thegostsniperfr.arffornia.client.help;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.client.guide.Lessons;
import fr.thegostsniperfr.arffornia.client.help.HelpSearch.Entry;
import fr.thegostsniperfr.arffornia.lesson.Lesson;
import fr.thegostsniperfr.arffornia.client.help.HelpSearch.Kind;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plain questions, as a newcomer types them, find the shipped topics, pages and recipes. */
class HelpSearchTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/arffornia");
    private static final Path GUIDE = ASSETS.resolve("guides/arffornia/guide");

    private static JsonObject lang(String code) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve("lang/" + code + ".json"))).getAsJsonObject();
    }

    private static List<Path> lessons() throws IOException {
        try (Stream<Path> files = Files.list(ASSETS.resolve("lessons"))) {
            return files.toList();
        }
    }

    private static List<HelpSearch.Indexed> shipped(String code) throws IOException {
        JsonObject lang = lang(code);
        List<Entry> entries = new ArrayList<>();
        for (HelpIndex.Topic topic : HelpIndex.TOPICS) {
            entries.add(new Entry(Kind.TOPIC, lang.get("gui.arffornia.howto." + topic.id()).getAsString(),
                    lang.get("gui.arffornia.howto." + topic.id() + ".words").getAsString(), "", topic.show(), topic.arg()));
        }
        for (Path file : lessons()) {
            entries.add(Lessons.entry("lessons/" + file.getFileName().toString().replace(".json", ""), Lesson.parse(JsonParser.parseString(Files.readString(file))), code));
        }
        Path root = code.equals("en_us") ? GUIDE : GUIDE.resolve("_" + code);
        try (Stream<Path> pages = Files.walk(root)) {
            for (Path page : pages.filter(file -> file.toString().endsWith(".md") && !root.relativize(file).toString().startsWith("_")).sorted().toList()) {
                entries.add(HelpSearch.page(root.relativize(page).toString(), Files.readString(page)));
            }
        }
        lang.entrySet().stream().filter(text -> text.getKey().matches("(item|block)\\.arffornia\\.[a-z0-9_]+"))
                .forEach(text -> entries.add(new Entry(Kind.RECIPE, text.getValue().getAsString(), "", "", Show.RECIPE, text.getKey())));
        return HelpSearch.index(entries);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "fr_fr | Avoir de l'électricité | gui.arffornia.howto.power",
            "fr_fr | comment avoir du courant ? | gui.arffornia.howto.power",
            "fr_fr | electricite | gui.arffornia.howto.power",
            "fr_fr | comment on fait de l'acier | gui.arffornia.howto.steel",
            "fr_fr | protéger ma maison | gui.arffornia.howto.claim",
            "fr_fr | jouer avec mon pote | gui.arffornia.howto.team",
            "fr_fr | j'ai faim | gui.arffornia.howto.food",
            "fr_fr | comment zoomer | gui.arffornia.howto.tidy",
            "fr_fr | finir un objectif | gui.arffornia.howto.deliver",
            "fr_fr | je suis perdu | gui.arffornia.howto.tour",
            "fr_fr | je suis mort, où sont mes affaires | gui.arffornia.howto.grave",
            "fr_fr | mon jeu rame | gui.arffornia.howto.slow",
            "fr_fr | poser un repère sur la carte | gui.arffornia.howto.map",
            "fr_fr | le son est trop fort | gui.arffornia.howto.sound",
            "fr_fr | baisser le son | gui.arffornia.howto.sound",
            "fr_fr | parler à mon équipe | gui.arffornia.howto.chat",
            "en_us | I died where is my stuff | gui.arffornia.howto.grave",
            "en_us | the game is laggy | gui.arffornia.howto.slow",
            "en_us | set a waypoint | gui.arffornia.howto.map",
            "en_us | how do I get power | gui.arffornia.howto.power",
            "en_us | make steel | gui.arffornia.howto.steel",
            "en_us | protect my house | gui.arffornia.howto.claim",
            "en_us | elecricity | gui.arffornia.howto.power",
            "en_us | invite a friend | gui.arffornia.howto.team",
            "fr_fr | rentrer à ma base | gui.arffornia.howto.home",
            "fr_fr | minerai | gui.arffornia.howto.ores",
            "fr_fr | où trouver de l'osmium | gui.arffornia.howto.ores",
            "fr_fr | tourner | gui.arffornia.howto.turning",
            "fr_fr | ma roue à eau ne marche pas | gui.arffornia.howto.turning",
            "fr_fr | câble | gui.arffornia.howto.cables",
            "fr_fr | stockage | gui.arffornia.howto.network",
            "fr_fr | ranger mes coffres | gui.arffornia.howto.network",
            "fr_fr | doubler | gui.arffornia.howto.doubling",
            "fr_fr | absent | gui.arffornia.howto.running",
            "fr_fr | mon usine s'arrête quand je pars | gui.arffornia.howto.running",
            "fr_fr | essence | gui.arffornia.howto.essence",
            "fr_fr | la main verte | gui.arffornia.howto.essence",
            "fr_fr | trier un coffre | gui.arffornia.howto.tidy",
            "en_us | double | gui.arffornia.howto.doubling",
            "en_us | away | gui.arffornia.howto.running",
            "en_us | essence | gui.arffornia.howto.essence",
            "en_us | zoom | gui.arffornia.howto.tidy",
            "en_us | how do I make an item | gui.arffornia.howto.recipe",
            "en_us | teleport to my base | gui.arffornia.howto.home",
            "en_us | ore | gui.arffornia.howto.ores",
            "en_us | where is osmium | gui.arffornia.howto.ores",
            "en_us | turn | gui.arffornia.howto.turning",
            "en_us | cable | gui.arffornia.howto.cables",
            "en_us | storage | gui.arffornia.howto.network"})
    void aPlainQuestionFindsItsTopicFirst(String language, String question, String expected) throws IOException {
        List<Entry> found = HelpSearch.find(question, shipped(language), 5);

        assertEquals(lang(language).get(expected).getAsString(), found.isEmpty() ? "nothing" : found.getFirst().title());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "fr_fr | champ héliostats | multiblocks/heliostat_field.md",
            "en_us | heliostat field | multiblocks/heliostat_field.md"})
    void thePageOfAGuideIsFoundByItsTitle(String language, String question, String page) throws IOException {
        List<Entry> found = HelpSearch.find(question, shipped(language), 5);

        assertEquals(page, found.getFirst().arg());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"fr_fr | tuyau", "fr_fr | relier deux coffres", "fr_fr | vider un coffre", "fr_fr | configurateur", "en_us | pipe", "en_us | chest", "en_us | connect two chests"})
    void aQuestionAboutPipesOpensTheirLessonFirst(String language, String question) throws IOException {
        List<Entry> found = HelpSearch.find(question, shipped(language), 5);

        assertEquals("lessons/connect_chests", found.getFirst().arg());
    }

    /** The longer page also tells of machines and liquids, and stands in for the lesson in a pack that cannot show it. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"fr_fr | tuyau | getting-started/pipes.md", "en_us | pipe | getting-started/pipes.md", "en_us | chest | getting-started/first-network.md"})
    void aLessonDoesNotHideTheOtherPages(String language, String question, String page) throws IOException {
        List<Entry> found = HelpSearch.find(question, shipped(language), 5);

        assertTrue(found.stream().anyMatch(entry -> entry.arg().equals(page)));
    }

    @Test
    void anItemIsFoundByItsNameWithoutAccents() throws IOException {
        String name = lang("fr_fr").get("block.arffornia.settling_tank_casing").getAsString();

        List<Entry> found = HelpSearch.find(name.toLowerCase(java.util.Locale.ROOT), shipped("fr_fr"), 5);

        assertEquals(name, found.getFirst().title());
    }

    @Test
    void aWordWrittenRightDoesNotFindItsLookalikes() {
        List<Entry> entries = List.of(new Entry(Kind.TOPIC, "Make electricity", "power", "", Show.GUIDE, "right"),
                new Entry(Kind.RECIPE, "Blaze Powder", "", "", Show.RECIPE, "powder"), new Entry(Kind.TOPIC, "Space Elevator", "tower", "", Show.GUIDE, "tower"));

        List<Entry> found = HelpSearch.find("power", HelpSearch.index(entries), 5);

        assertEquals(List.of("right"), found.stream().map(Entry::arg).toList());
    }

    @Test
    void theSmallWordsOfAQuestionFindNothingByThemselves() throws IOException {
        List<Entry> found = HelpSearch.find("comment tu fais de l'acier", shipped("fr_fr"), 5);

        assertEquals(List.of(), found.stream().map(Entry::title).filter(title -> title.equals("Faire la visite") || title.equals("Trouver à manger")).toList());
    }

    @Test
    void aQuestionAboutNothingWeKnowFindsNothing() throws IOException {
        assertEquals(List.of(), HelpSearch.find("xyzzy", shipped("en_us"), 5));
    }

    @Test
    void everyPageATopicOpensExistsInBothLanguages() {
        List<String> missing = HelpIndex.TOPICS.stream().filter(topic -> topic.show() == Show.GUIDE)
                .filter(topic -> !Files.exists(GUIDE.resolve(topic.arg())) || !Files.exists(GUIDE.resolve("_fr_fr").resolve(topic.arg()))).map(HelpIndex.Topic::arg).toList();

        assertEquals(List.of(), missing);
        assertTrue(HelpIndex.TOPICS.size() > 10);
    }
}
