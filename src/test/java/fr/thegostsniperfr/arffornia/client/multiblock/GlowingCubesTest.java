package fr.thegostsniperfr.arffornia.client.multiblock;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlowingCubesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final Path OURS = ASSETS.resolve("arffornia");

    private record Holes(BufferedImage image) implements GlowingCubes.Mask {
        @Override
        public int width() {
            return image.getWidth();
        }

        @Override
        public int height() {
            return image.getHeight();
        }

        /** Under a tenth, the shader draws nothing. */
        @Override
        public boolean isLit(int x, int y) {
            return image.getRGB(x, y) >>> 24 < 26;
        }
    }

    private record Picture(BufferedImage image) implements GlowingCubes.Mask {
        @Override
        public int width() {
            return image.getWidth();
        }

        @Override
        public int height() {
            return image.getHeight();
        }

        @Override
        public boolean isLit(int x, int y) {
            return image.getRGB(x, y) >>> 24 != 0;
        }
    }

    private static BakedGeoModel model(String machine) throws IOException {
        Model raw = KeyFramesAdapter.GEO_GSON.fromJson(Files.readString(OURS.resolve("geo/block/" + machine + ".geo.json")), Model.class);
        return BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(raw));
    }

    private static Stream<GeoCube> cubes(List<GeoBone> bones) {
        return bones.stream().flatMap(bone -> Stream.concat(bone.getCubes().stream(), cubes(bone.getChildBones())));
    }

    @ParameterizedTest
    @CsvSource({"smelter, 22", "assembler, 12"})
    void theGlowLayerKeepsOnlyTheCubesThatShowALitPixel(String machine, int expected) throws IOException {
        BufferedImage mask = ImageIO.read(OURS.resolve("textures/block/" + machine + "_glowmask.png").toFile());

        Set<GeoCube> glowing = GlowingCubes.of(model(machine).topLevelBones(), new Picture(mask));

        assertEquals(expected, glowing.size());
    }

    /** {@link MultiblockMachineRenderer} leaves out the faces turned away, which a hole in a skin or a cube without thickness would show. */
    @ParameterizedTest
    @ValueSource(strings = {"smelter", "assembler"})
    void noFaceTurnedAwayShowsThroughAMachineSkin(String machine) throws IOException {
        List<GeoBone> bones = model(machine).topLevelBones();
        BufferedImage skin = ImageIO.read(OURS.resolve("textures/block/" + machine + ".png").toFile());

        assertEquals(Set.of(), GlowingCubes.of(bones, new Holes(skin)));
        assertTrue(cubes(bones).allMatch(cube -> cube.size().x > 0 && cube.size().y > 0 && cube.size().z > 0));
    }

    @Test
    void aFullyLitMaskKeepsEveryCube() throws IOException {
        BufferedImage mask = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        mask.setRGB(0, 0, -1);
        List<GeoBone> bones = model("smelter").topLevelBones();

        assertEquals(cubes(bones).count(), GlowingCubes.of(bones, new Picture(mask)).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"smelter", "assembler"})
    void aMachineSkinStaysOutOfTheBlockAtlasWhichNeverDrawsIt(String machine) throws IOException {
        var pattern = JsonParser.parseString(Files.readString(ASSETS.resolve("minecraft/atlases/blocks.json"))).getAsJsonObject()
                .getAsJsonArray("sources").get(0).getAsJsonObject().getAsJsonObject("pattern");
        Pattern path = Pattern.compile(pattern.get("path").getAsString());

        assertTrue(Pattern.compile(pattern.get("namespace").getAsString()).matcher("arffornia").find());
        assertTrue(path.matcher("block/" + machine).find());
        assertTrue(path.matcher("block/" + machine + "_glowmask").find());
        assertFalse(path.matcher("block/" + machine + "_controller_b").find());
    }

    @Test
    void noBlockOrItemModelUsesATextureLeftOutOfTheBlockAtlas() throws IOException {
        Pattern skin = Pattern.compile("\"arffornia:block/(assembler|smelter)(_glowmask)?\"");
        try (Stream<Path> models = Stream.of(OURS, Path.of("src/generated/resources/assets/arffornia")).flatMap(GlowingCubesTest::models)) {
            assertEquals(List.of(), models.filter(file -> skin.matcher(read(file)).find()).toList());
        }
    }

    private static Stream<Path> models(Path assets) {
        try {
            Path folder = assets.resolve("models");
            return Files.isDirectory(folder) ? Files.walk(folder).filter(file -> file.toString().endsWith(".json")) : Stream.empty();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
