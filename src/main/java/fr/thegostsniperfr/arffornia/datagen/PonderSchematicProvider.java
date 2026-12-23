package fr.thegostsniperfr.arffornia.datagen;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Writes the schematics of the Arffornia Ponder scenes ({@code client/ponder}) to {@code assets/arffornia/ponder/}, in the
 * layer format of {@link MultiblockStructureProvider}. Layer 0 is the base plate; the Smelter layers are the real
 * structure template, so the scene always shows what the server accepts.
 */
public final class PonderSchematicProvider implements DataProvider {
    private final PackOutput output;

    public PonderSchematicProvider(PackOutput output) {
        this.output = output;
    }

    static Map<String, String[][]> layers() {
        return Map.of(
                "space_elevator", new String[][] {
                        plate(5, 5),
                        {"     ", "     ", "  E  ", "     ", "T    "},
                        {"     ", "     ", "  e  ", "     ", "     "},
                },
                "stage_band", new String[][] {
                        plate(12, 5),
                        {"            ", " gggggggggg ", "            ", "          E ", "            "},
                        {"            ", "            ", "            ", "          e ", "            "},
                },
                "smelter", smelter(),
                "assembler", assembler());
    }

    private static String[][] smelter() {
        String[][] structure = MultiblockStructureProvider.SMELTER_LAYERS;
        String[][] layers = new String[structure.length + 1][];
        layers[0] = plate(5, 5);
        for (int y = 0; y < structure.length; y++) {
            layers[y + 1] = new String[5];
            layers[y + 1][0] = "     ";
            layers[y + 1][4] = "     ";
            for (int z = 0; z < 3; z++) {
                layers[y + 1][z + 1] = " " + structure[y][z] + " ";
            }
        }
        return layers;
    }

    /** The Assembler on a 5x5 plate, its front row at z 1; its controller is 'A' here, since 'K' is the Smelter's. */
    private static String[][] assembler() {
        String[][] structure = MultiblockStructureProvider.ASSEMBLER_LAYERS;
        String[][] layers = new String[structure.length + 1][];
        layers[0] = plate(7, 7);
        for (int y = 0; y < structure.length; y++) {
            layers[y + 1] = new String[]{"       ", "       ", " " + structure[y][0].replace('K', 'A') + " ", " " + structure[y][1] + " ", "       ", "       ", "       "};
        }
        return layers;
    }

    /** A checkerboard, as Ponder's own scenes use. */
    private static String[] plate(int width, int depth) {
        String[] rows = new String[depth];
        for (int z = 0; z < depth; z++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < width; x++) {
                row.append((x + z) % 2 == 0 ? 'p' : 'q');
            }
            rows[z] = row.toString();
        }
        return rows;
    }

    static Map<Character, BlockState> keys() {
        Map<Character, BlockState> keys = new HashMap<>(MultiblockStructureProvider.smelterKeys());
        MultiblockStructureProvider.assemblerKeys().forEach((key, state) -> {
            if (key != 'K') {
                keys.putIfAbsent(key, state);
            }
        });
        keys.put('A', ModBlocks.ASSEMBLER_CONTROLLER.get().defaultBlockState());
        keys.put('p', Blocks.SNOW_BLOCK.defaultBlockState());
        keys.put('q', Blocks.WHITE_CONCRETE.defaultBlockState());
        keys.put('E', ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
        keys.put('e', ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState());
        keys.put('T', Blocks.CRAFTING_TABLE.defaultBlockState());
        keys.put('g', Blocks.GRAY_CONCRETE.defaultBlockState());
        return keys;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        Path ponder = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK).resolve(Arffornia.MODID).resolve("ponder");
        Map<Character, BlockState> keys = keys();
        List<CompletableFuture<?>> writes = new ArrayList<>();
        layers().forEach((name, layers) -> {
            Map<Character, BlockState> used = new HashMap<>();
            for (String[] layer : layers) {
                for (String row : layer) {
                    row.chars().filter(c -> c != ' ').forEach(c -> used.put((char) c, keys.get((char) c)));
                }
            }
            writes.add(CompletableFuture.runAsync(() -> MultiblockStructureProvider.writeNbt(cache, ponder.resolve(name + ".nbt"),
                    MultiblockStructureProvider.template(layers, MultiblockStructureProvider.portsOutwards(layers, used)))));
        });
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "Arffornia Ponder schematics";
    }
}
