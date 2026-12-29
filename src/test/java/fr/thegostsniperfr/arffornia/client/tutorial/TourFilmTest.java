package fr.thegostsniperfr.arffornia.client.tutorial;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The player's view is theirs during the steps, and the opening film shows what it talks about. */
class TourFilmTest {
    private static final double LEAST_SHOWN = 0.6;
    private static final Path TUTORIALS = Path.of("src/main/resources/data/arffornia/arffornia_tutorial");
    private static final Path PLOT = Path.of("src/generated/resources/data/arffornia/structure/tutorial/factory_v1.nbt");
    /** How close to its subject a view line may meet a block: the subject itself. */
    private static final double SUBJECT_RADIUS = 3;

    /** The usual reading speed of subtitles for adults. */
    private static final int CHARACTERS_PER_SECOND = 15;

    private static JsonObject tutorial(String id) throws IOException {
        return JsonParser.parseString(Files.readString(TUTORIALS.resolve(id + ".json"))).getAsJsonObject();
    }

    private static Vec3 centre(JsonElement pos) {
        JsonArray at = pos.getAsJsonArray();
        return new Vec3(at.get(0).getAsInt() + 0.5, at.get(1).getAsInt() + 0.5, at.get(2).getAsInt() + 0.5);
    }

    private static Set<BlockPos> plotBlocks() throws IOException {
        CompoundTag plot = NbtIo.readCompressed(PLOT, NbtAccounter.unlimitedHeap());
        Set<BlockPos> blocks = new HashSet<>();
        for (Tag tag : plot.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) tag;
            ListTag pos = block.getList("pos", Tag.TAG_INT);
            boolean emptyMarker = block.getCompound("nbt").getString("metadata").matches("(spawn|tower).*");
            if (!emptyMarker) {
                blocks.add(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)));
            }
        }
        return blocks;
    }

    @ParameterizedTest
    @ValueSource(strings = {"new_player", "first_steps", "first_line", "first_line_home", "field_guide"})
    void noStepTakesTheCameraFromThePlayer(String id) throws IOException {
        List<String> forced = new ArrayList<>();

        for (JsonElement element : tutorial(id).getAsJsonArray("steps")) {
            JsonObject step = element.getAsJsonObject();
            for (String list : List.of("on_enter", "on_complete")) {
                if (step.has(list)) {
                    step.getAsJsonArray(list).forEach(action -> {
                        String type = action.getAsJsonObject().get("type").getAsString();
                        if (type.startsWith("camera_") || type.equals("teleport")) {
                            forced.add(step.get("id").getAsString() + ": " + type);
                        }
                    });
                }
            }
        }

        assertEquals(List.of(), forced);
    }

    @Test
    void nothingStandsBetweenTheCameraAndWhatAShotShows() throws IOException {
        Set<BlockPos> blocks = plotBlocks();
        Set<String> blocked = new TreeSet<>();

        JsonArray shots = tutorial("new_player").getAsJsonObject("preview").getAsJsonArray("shots");
        for (int i = 0; i < shots.size(); i++) {
            JsonObject shot = shots.get(i).getAsJsonObject();
            Vec3 subject = centre(shot.get("look_at"));
            CameraPath path = new CameraPath(shot.getAsJsonArray("points").asList().stream().map(TourFilmTest::centre).toList(), subject);
            for (double u = 0; u <= 1; u += 0.05) {
                Vec3 eye = path.at(u);
                Vec3 view = subject.subtract(eye);
                for (double along = 0; along < view.length() - SUBJECT_RADIUS; along += 0.2) {
                    BlockPos at = BlockPos.containing(eye.add(view.normalize().scale(along)));
                    if (blocks.contains(at)) {
                        blocked.add("shot " + i + " at " + Math.round(u * 100) + " %: " + at.toShortString());
                    }
                }
            }
        }

        assertEquals(Set.of(), blocked);
    }

    private static AABB target(JsonObject shot) {
        JsonObject target = shot.getAsJsonObject("target");
        return new AABB(centre(target.get("from")), centre(target.get("to"))).inflate(0.5);
    }

    @Test
    void theFilmNamesTheFinishedSpaceElevatorBehindTheFactory() throws IOException {
        JsonArray shots = tutorial("new_player").getAsJsonObject("preview").getAsJsonArray("shots");

        List<AABB> behind = shots.asList().stream().map(JsonElement::getAsJsonObject).filter(shot -> shot.has("target")).map(TourFilmTest::target)
                .filter(box -> box.maxZ < 0).toList();

        assertEquals(1, behind.size());
    }

    private static double surface(List<FilmCallout.Point> outline) {
        double twice = 0;
        for (int i = 0; i < outline.size(); i++) {
            FilmCallout.Point a = outline.get(i);
            FilmCallout.Point b = outline.get((i + 1) % outline.size());
            twice += a.x() * (double) b.y() - b.x() * (double) a.y();
        }
        return Math.abs(twice) / 2;
    }

    /** From the first frame to the last, most of the named thing is clear of the bars and the caption, in the usual windows. */
    @ParameterizedTest
    @CsvSource({"640, 360", "427, 240", "320, 240"})
    void whatACaptionNamesStaysOnScreenForTheWholeShot(int width, int height) throws IOException {
        int bar = Math.round(height * 0.11F);
        FilmCallout.Area area = new FilmCallout.Area(6, bar + 6, width - 6, height - bar - 8 - 2 * 14 - 4 - 12);
        List<String> lost = new ArrayList<>();

        JsonArray shots = tutorial("new_player").getAsJsonObject("preview").getAsJsonArray("shots");
        for (int i = 0; i < shots.size(); i++) {
            JsonObject shot = shots.get(i).getAsJsonObject();
            if (!shot.has("target")) {
                continue;
            }
            CameraPath path = new CameraPath(shot.getAsJsonArray("points").asList().stream().map(TourFilmTest::centre).toList(), centre(shot.get("look_at")));
            for (double u = 0; u <= 1; u += 0.05) {
                Vec3 eye = path.at(u);
                float[] turn = CameraPath.rotation(eye, path.focus(u));
                Matrix4f lens = new Matrix4f().perspective((float) Math.toRadians(70), width / (float) height, 0.05F, 1000)
                        .rotateX((float) Math.toRadians(turn[1])).rotateY((float) Math.toRadians(turn[0] + 180));
                FilmCallout.Area everywhere = new FilmCallout.Area(-1e5F, -1e5F, 1e5F, 1e5F);
                double share = surface(FilmCallout.outline(lens, eye, target(shot), width, height, area))
                        / surface(FilmCallout.outline(lens, eye, target(shot), width, height, everywhere));
                if (share < LEAST_SHOWN) {
                    lost.add("shot " + i + " at " + Math.round(u * 100) + " %: " + Math.round(share * 100) + " % shown");
                }
            }
        }

        assertEquals(List.of(), lost);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void everyShotHasACaptionThatReadsInItsTime(String language) throws IOException {
        JsonObject texts = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/arffornia/lang/" + language + ".json"))).getAsJsonObject();
        List<String> tooLong = new ArrayList<>();

        for (JsonElement element : tutorial("new_player").getAsJsonObject("preview").getAsJsonArray("shots")) {
            JsonObject shot = element.getAsJsonObject();
            String caption = texts.get(shot.get("caption").getAsString()).getAsString();
            if (caption.length() > shot.get("seconds").getAsFloat() * CHARACTERS_PER_SECOND) {
                tooLong.add(caption);
            }
        }

        assertEquals(List.of(), tooLong);
    }
}
