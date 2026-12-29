package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.mekanism.LessonPipes;
import fr.thegostsniperfr.arffornia.lesson.Lesson;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** The lessons of the help against the real pack mods: what a scene shows must be there and be true. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class LessonGameTests {
    private static final String PLATFORM = "platform_wide";
    private static final BlockPos ORIGIN = new BlockPos(1, 2, 2);
    private static final BlockPos EMPTIED = new BlockPos(4, 0, 0);
    private static final BlockPos FILLED = new BlockPos(0, 0, 0);
    private static final int JOINED_AFTER = 10;

    private LessonGameTests() {
    }

    private static Map<String, Lesson> shipped() {
        Path folder = ModList.get().getModFileById(Arffornia.MODID).getFile().findResource("assets", Arffornia.MODID, Lesson.FOLDER);
        Map<String, Lesson> lessons = new TreeMap<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.toList()) {
                lessons.put(file.getFileName().toString(), Lesson.parse(JsonParser.parseString(Files.readString(file))));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return lessons;
    }

    private static Lesson connectChests() {
        return shipped().get("connect_chests.json");
    }

    private static List<BlockPos> place(GameTestHelper helper, Lesson lesson) {
        List<BlockPos> all = new ArrayList<>();
        lesson.steps().stream().flatMap(step -> step.place().stream()).forEach(placed -> placed.positions().forEach(pos -> {
            helper.getLevel().setBlock(helper.absolutePos(ORIGIN.offset(pos)), placed.blockState().orElseThrow(), Block.UPDATE_ALL);
            all.add(pos);
        }));
        return all;
    }

    private static List<Lesson.PipeEnd> ends(Lesson lesson) {
        return lesson.steps().stream().flatMap(step -> step.pipeEnds().stream()).toList();
    }

    private static void configure(GameTestHelper helper, Lesson lesson) {
        ends(lesson).forEach(end -> LessonPipes.configure(helper.getLevel(), helper.absolutePos(ORIGIN.offset(end.at())), end.side(), end.end()));
    }

    @GameTest(template = PLATFORM)
    public static void everyLessonNamesModsBlocksAndItemsThatExist(GameTestHelper helper) {
        Map<String, Lesson> lessons = shipped();

        helper.assertFalse(lessons.isEmpty(), "No lesson was found");
        lessons.forEach((file, lesson) -> {
            helper.assertTrue(lesson.mods().stream().allMatch(ModList.get()::isLoaded), file + " is about a mod the pack does not have: " + lesson.mods());
            helper.assertTrue(lesson.unknown().isEmpty(), file + " names what the pack does not have: " + lesson.unknown());
        });
        helper.succeed();
    }

    /** The scene has no server to join its pipes: what it works out must be what a server says of the same blocks. */
    @GameTest(template = PLATFORM)
    public static void thePipesOfALessonTakeTheShapeTheyHaveInAWorld(GameTestHelper helper) {
        Lesson lesson = connectChests();
        List<BlockPos> blocks = place(helper, lesson);

        helper.startSequence().thenIdle(JOINED_AFTER).thenExecute(() -> configure(helper, lesson)).thenIdle(JOINED_AFTER).thenExecute(() -> {
            List<BlockPos> placed = blocks.stream().map(pos -> helper.absolutePos(ORIGIN.offset(pos))).toList();
            Map<BlockPos, Map<Direction, String>> inTheWorld = shapes(helper, placed);
            List<Lesson.PipeEnd> ends = ends(lesson).stream().map(end -> new Lesson.PipeEnd(helper.absolutePos(ORIGIN.offset(end.at())), end.side(), end.end())).toList();
            helper.assertTrue(inTheWorld.values().stream().anyMatch(shape -> shape.containsValue("PULL")), "No end is set to Pull in the world: " + inTheWorld);

            LessonPipes.separate(helper.getLevel(), placed);
            helper.assertFalse(shapes(helper, placed).equals(inTheWorld), "The pipes are still joined, the test would prove nothing");

            LessonPipes.join(helper.getLevel(), placed, ends);

            helper.assertValueEqual(shapes(helper, placed), inTheWorld, "the shapes of the scene");
        }).thenSucceed();
    }

    private static Map<BlockPos, Map<Direction, String>> shapes(GameTestHelper helper, List<BlockPos> placed) {
        Map<BlockPos, Map<Direction, String>> shapes = new TreeMap<>();
        placed.forEach(pos -> shapes.put(pos, LessonPipes.shape(helper.getLevel(), pos)));
        return shapes;
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void doingWhatTheLessonSaysMovesTheItems(GameTestHelper helper) {
        Lesson lesson = connectChests();
        place(helper, lesson);
        chest(helper, EMPTIED).setItem(0, new ItemStack(Items.RAW_IRON, 1));

        helper.startSequence().thenIdle(JOINED_AFTER).thenExecute(() -> configure(helper, lesson))
                .thenWaitUntil(() -> helper.assertTrue(chest(helper, FILLED).countItem(Items.RAW_IRON) == 1, "The item has not reached the second chest")).thenSucceed();
    }

    private static ChestBlockEntity chest(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(ORIGIN.offset(pos));
    }

    @GameTest(template = PLATFORM)
    public static void pullIsTwoClicksOfTheConfiguratorAway(GameTestHelper helper) {
        helper.assertValueEqual(LessonPipes.clicksTo(Lesson.End.PULL), 2, "the clicks the lesson asks for");
        helper.succeed();
    }
}
