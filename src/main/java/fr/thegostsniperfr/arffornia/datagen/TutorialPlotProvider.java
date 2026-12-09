package fr.thegostsniperfr.arffornia.datagen;

import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The plot of the {@code new_player} tour (spec 023 item 7), {@code structure/tutorial/factory_v1.nbt}: a small
 * half-built factory on a floating island around an empty Space Elevator pad. It also ships Create's Water Wheel recipe
 * behind the {@code tutorial/first_power} lock, the unlock the tour crafts, so the tour works without the website pack. The
 * plot is code, so a change is a reviewable diff; {@code PlotMarkers} documents the data markers it places.
 */
public final class TutorialPlotProvider implements DataProvider {
    public static final int SIZE_X = 35;
    public static final int SIZE_Y = 20;
    public static final int SIZE_Z = 31;
    /** The deck: players walk on top of this layer. */
    static final int DECK = 4;
    /** The pad's dais; the Space Elevator goes on top of it. */
    public static final BlockPos ELEVATOR = new BlockPos(17, DECK + 2, 13);
    /** The workshop's crafting table, where the tour crafts its first unlock. */
    public static final BlockPos WORKSHOP_TABLE = new BlockPos(7, DECK + 1, 7);
    /** The unlock's ingredients, in front of the table on the arrival side. */
    public static final BlockPos WORKSHOP_BARREL = new BlockPos(9, DECK + 1, 9);
    /** The Smelter's controller, at the front (south) of the 3x3x3 structure whose west corner is x 26. */
    public static final BlockPos SMELTER_CONTROLLER = new BlockPos(27, DECK + 2, 8);
    public static final BlockPos SMELTER_OUTPUT = new BlockPos(28, DECK + 2, 7);

    private final PackOutput output;
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private final Map<BlockPos, String> markers = new LinkedHashMap<>();

    public TutorialPlotProvider(PackOutput output) {
        this.output = output;
    }

    @Override
    public String getName() {
        return "Arffornia tutorial plot";
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        build();
        Path packs = output.getOutputFolder(PackOutput.Target.DATA_PACK);
        Path data = packs.resolve(Arffornia.MODID);
        return CompletableFuture.allOf(
                CompletableFuture.runAsync(() -> writeNbt(cache, data.resolve("structure/tutorial/factory_v1.nbt"), template())),
                DataProvider.saveStable(cache, waterWheelRecipe(), packs.resolve("create/recipe/crafting/kinetics/water_wheel.json")));
    }

    // ------------------------------------------------------------------ the island

    private void build() {
        blocks.clear();
        markers.clear();
        island();
        deck();
        railing();
        pad();
        craftingCorner();
        workshop();
        smelterBay();
        silos();
        cargoYards();
        pathLanterns();
        markers.put(new BlockPos(17, DECK + 1, 27), "spawn:180");
    }

    /** Deck footprint: x 1..33, z 1..29 with the corners cut. */
    private static boolean onDeck(int x, int z, int inset) {
        int minX = 1 + inset;
        int maxX = SIZE_X - 2 - inset;
        int minZ = 1 + inset;
        int maxZ = SIZE_Z - 2 - inset;
        if (x < minX || x > maxX || z < minZ || z > maxZ) {
            return false;
        }
        int dx = Math.min(x - minX, maxX - x);
        int dz = Math.min(z - minZ, maxZ - z);
        return dx + dz >= 3;
    }

    private static boolean isEdge(int x, int z) {
        return onDeck(x, z, 0) && (!onDeck(x + 1, z, 0) || !onDeck(x - 1, z, 0) || !onDeck(x, z + 1, 0) || !onDeck(x, z - 1, 0));
    }

    private void island() {
        int[] insets = {9, 6, 3, 1};
        Block[] rock = {Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.DEEPSLATE, Blocks.POLISHED_TUFF};
        for (int y = 0; y < DECK; y++) {
            for (int x = 0; x < SIZE_X; x++) {
                for (int z = 0; z < SIZE_Z; z++) {
                    if (onDeck(x, z, insets[y])) {
                        int noise = Math.floorMod(x * 7 + z * 13 + y * 5 + (x * z) % 3, rock.length);
                        put(x, y, z, rock[noise].defaultBlockState());
                    }
                }
            }
        }
    }

    private void deck() {
        for (int x = 0; x < SIZE_X; x++) {
            for (int z = 0; z < SIZE_Z; z++) {
                if (!onDeck(x, z, 0)) {
                    continue;
                }
                Block floor = isEdge(x, z) ? Blocks.WAXED_OXIDIZED_CUT_COPPER
                        : (x % 6 == 5 || z % 6 == 1) ? Blocks.DEEPSLATE_TILES : Blocks.POLISHED_DEEPSLATE;
                if (x >= 16 && x <= 18 && z >= 18 && z <= 28 && !isEdge(x, z)) {
                    floor = x == 17 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.SMOOTH_STONE;
                }
                put(x, DECK, z, floor.defaultBlockState());
            }
        }
    }

    private void railing() {
        int post = 0;
        for (int x = 0; x < SIZE_X; x++) {
            for (int z = 0; z < SIZE_Z; z++) {
                if (!isEdge(x, z)) {
                    continue;
                }
                if ((x + z) % 8 == 0) {
                    markers.put(new BlockPos(x, DECK + 1, z), "power:factory");
                    post++;
                } else {
                    put(x, DECK + 1, z, Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState());
                }
            }
        }
        if (post == 0) {
            throw new IllegalStateException("the railing has no lamp post");
        }
    }

    /** A 7x7 ring around a raised 3x3 dais, under a gantry of two pylons, lamps on the ring and up the pylons. */
    private void pad() {
        int cx = ELEVATOR.getX();
        int cz = ELEVATOR.getZ();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean ring = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                put(cx + dx, DECK, cz + dz, (ring ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.WAXED_OXIDIZED_COPPER_GRATE).defaultBlockState());
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                    put(cx + dx, DECK + 1, cz + dz, (dx == 0 && dz == 0 ? Blocks.LODESTONE : Blocks.POLISHED_BLACKSTONE).defaultBlockState());
                }
            }
        }
        for (int dx : new int[]{-3, 3}) {
            for (int dz : new int[]{-3, 3}) {
                markers.put(new BlockPos(cx + dx, DECK + 1, cz + dz), "power:elevator_lights");
            }
        }
        int top = SIZE_Y - 2;
        for (int side : new int[]{-4, 4}) {
            for (int y = DECK + 1; y < top; y++) {
                if ((y - DECK) % 4 == 3) {
                    markers.put(new BlockPos(cx + side, y, cz), "power:launch");
                } else {
                    put(cx + side, y, cz, Blocks.DEEPSLATE_TILE_WALL.defaultBlockState());
                }
                put(cx + side, y, cz - 1, Blocks.CHAIN.defaultBlockState());
                put(cx + side, y, cz + 1, Blocks.CHAIN.defaultBlockState());
            }
            put(cx + side, DECK + 1, cz - 1, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            put(cx + side, DECK + 1, cz + 1, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        }
        for (int dx = -4; dx <= 4; dx++) {
            put(cx + dx, top, cz, Blocks.WAXED_OXIDIZED_CUT_COPPER.defaultBlockState());
            put(cx + dx, top + 1, cz, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            if (Math.abs(dx) == 2) {
                for (int y = top - 1; y >= top - 4; y--) {
                    put(cx + dx, y, cz, Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y));
                }
            }
        }
    }

    /** Where step 1 happens: the Space Elevator's ingredients and a crafting table, beside the path from the arrival. */
    private void craftingCorner() {
        put(14, DECK + 1, 21, Blocks.CRAFTING_TABLE.defaultBlockState());
        markers.put(new BlockPos(13, DECK + 1, 21), "ingredients:" + Arffornia.MODID + ":space_elevator");
        put(13, DECK + 1, 22, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB.defaultBlockState());
        markers.put(new BlockPos(20, DECK + 1, 21), "deliver:tutorial/first_power");
        put(21, DECK + 1, 21, Blocks.BARREL.defaultBlockState());
        put(21, DECK + 1, 22, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB.defaultBlockState());
    }

    /** After the first delivery: a crafting table, the Water Wheel's ingredients, a furnace bay and a smoking chimney. */
    private void workshop() {
        floor(4, 4, 10, 10, Blocks.POLISHED_BLACKSTONE);
        put(WORKSHOP_TABLE.getX(), WORKSHOP_TABLE.getY(), WORKSHOP_TABLE.getZ(), Blocks.CRAFTING_TABLE.defaultBlockState());
        markers.put(WORKSHOP_BARREL, "ingredients:create:water_wheel");
        put(5, DECK + 1, 7, Blocks.BLAST_FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        put(9, DECK + 1, 7, Blocks.SMOKER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        markers.put(new BlockPos(4, DECK + 1, 4), "power:workshop");
        markers.put(new BlockPos(10, DECK + 1, 4), "power:workshop");
        chimney(5, 5, 6);
    }

    /** The Smelter steps: a Smelter missing its item output port, which the player places, then forms with the Wrench. */
    private void smelterBay() {
        floor(24, 4, 30, 10, Blocks.POLISHED_BLACKSTONE);
        String[][] layers = {
                {"CCC", "CCC", "CCC"},
                {"BEB", "I#O", "BKB"},
                {"BBB", "BBB", "BBB"},
        };
        for (int y = 0; y < layers.length; y++) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 3; x++) {
                    BlockPos pos = new BlockPos(26 + x, DECK + 1 + y, 6 + z);
                    if (pos.equals(SMELTER_OUTPUT)) {
                        continue;
                    }
                    put(pos.getX(), pos.getY(), pos.getZ(), switch (layers[y][z].charAt(x)) {
                        case 'C' -> ModBlocks.MACHINE_CASING.get().defaultBlockState();
                        case 'B' -> Blocks.BRICKS.defaultBlockState();
                        case '#' -> Blocks.MAGMA_BLOCK.defaultBlockState();
                        case 'I' -> ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState();
                        case 'E' -> ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState();
                        case 'K' -> ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH);
                        default -> throw new IllegalStateException("smelter key " + layers[y][z].charAt(x));
                    });
                }
            }
        }
        markers.put(new BlockPos(24, DECK + 1, 10), "power:smelter");
        markers.put(new BlockPos(30, DECK + 1, 10), "power:smelter");
        markers.put(new BlockPos(27, DECK + 4, 7), "power:smelter");
        chimney(30, 7, 5);
    }

    /** Two copper silos behind the pad. */
    private void silos() {
        for (int cx : new int[]{12, 22}) {
            int cz = 4;
            for (int y = DECK + 1; y <= DECK + 7; y++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean band = y == DECK + 3 || y == DECK + 6;
                        put(cx + dx, y, cz + dz, (band ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.WAXED_COPPER_BLOCK).defaultBlockState());
                    }
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    put(cx + dx, DECK + 8, cz + dz, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB.defaultBlockState());
                }
            }
            markers.put(new BlockPos(cx, DECK + 4, cz + 1), "power:factory");
        }
    }

    /** Cargo containers and stacked barrels on both sides of the arrival path, so the deck reads as a working dock. */
    private void cargoYards() {
        container(5, 19, Blocks.WAXED_COPPER_BLOCK, Blocks.WAXED_CUT_COPPER);
        container(5, 23, Blocks.WAXED_OXIDIZED_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER);
        container(26, 20, Blocks.WAXED_OXIDIZED_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER);
        put(29, DECK + 4, 21, Blocks.WAXED_CUT_COPPER.defaultBlockState());
        container(25, 24, Blocks.WAXED_COPPER_BLOCK, Blocks.WAXED_CUT_COPPER);
        for (int[] stack : new int[][]{{10, 19, 2}, {10, 20, 1}, {9, 25, 2}, {23, 19, 1}, {23, 23, 2}, {24, 23, 1}}) {
            for (int y = 0; y < stack[2]; y++) {
                put(stack[0], DECK + 1 + y, stack[1], Blocks.BARREL.defaultBlockState());
            }
        }
        floor(4, 18, 11, 27, Blocks.DEEPSLATE_TILES);
        floor(23, 18, 30, 27, Blocks.DEEPSLATE_TILES);
    }

    /** A 4 x 2 x 2 shipping container: a metal body with a band at each end. */
    private void container(int x, int z, Block body, Block band) {
        for (int dx = 0; dx < 4; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                for (int dy = 1; dy <= 2; dy++) {
                    put(x + dx, DECK + dy, z + dz, (dx == 0 || dx == 3 ? band : body).defaultBlockState());
                }
            }
        }
    }

    /** Teal lanterns on posts along the arrival path. */
    private void pathLanterns() {
        for (int z : new int[]{17, 23}) {
            for (int x : new int[]{15, 19}) {
                put(x, DECK + 1, z, Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState());
                put(x, DECK + 2, z, Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState());
                put(x, DECK + 3, z, Blocks.SOUL_LANTERN.defaultBlockState());
            }
        }
    }

    private void chimney(int x, int z, int height) {
        for (int y = DECK + 1; y <= DECK + height; y++) {
            put(x, y, z, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
        }
        put(x, DECK + height + 1, z, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
    }

    private void floor(int x1, int z1, int x2, int z2, Block block) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (onDeck(x, z, 0) && !isEdge(x, z)) {
                    put(x, DECK, z, block.defaultBlockState());
                }
            }
        }
    }

    private void put(int x, int y, int z, BlockState state) {
        if (x < 0 || y < 0 || z < 0 || x >= SIZE_X || y >= SIZE_Y || z >= SIZE_Z) {
            throw new IllegalStateException("outside the plot: " + x + " " + y + " " + z);
        }
        BlockPos pos = new BlockPos(x, y, z);
        markers.remove(pos);
        blocks.put(pos, state);
    }

    // ------------------------------------------------------------------ files

    private CompoundTag template() {
        List<BlockState> palette = new ArrayList<>();
        ListTag blockList = new ListTag();
        Map<BlockPos, BlockState> all = new LinkedHashMap<>(blocks);
        markers.keySet().forEach(pos -> all.put(pos, Blocks.STRUCTURE_BLOCK.defaultBlockState()));
        for (Map.Entry<BlockPos, BlockState> entry : all.entrySet()) {
            if (!palette.contains(entry.getValue())) {
                palette.add(entry.getValue());
            }
            CompoundTag block = new CompoundTag();
            BlockPos pos = entry.getKey();
            block.put("pos", ints(pos.getX(), pos.getY(), pos.getZ()));
            block.putInt("state", palette.indexOf(entry.getValue()));
            String metadata = markers.get(pos);
            if (metadata != null) {
                CompoundTag nbt = new CompoundTag();
                nbt.putString("id", "minecraft:structure_block");
                nbt.putString("mode", "DATA");
                nbt.putString("metadata", metadata);
                block.put("nbt", nbt);
            }
            blockList.add(block);
        }
        ListTag paletteTag = new ListTag();
        palette.forEach(state -> paletteTag.add(NbtUtils.writeBlockState(state)));
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        tag.put("size", ints(SIZE_X, SIZE_Y, SIZE_Z));
        tag.put("palette", paletteTag);
        tag.put("blocks", blockList);
        tag.put("entities", new ListTag());
        return tag;
    }

    /**
     * Create's own Water Wheel recipe behind the First power lock, at the path of Create's file so it replaces it. The
     * website datapack writes the same file from the progression model and, loaded last, wins.
     */
    private static JsonObject waterWheelRecipe() {
        JsonObject json = new JsonObject();
        JsonArray conditions = new JsonArray();
        JsonObject create = new JsonObject();
        create.addProperty("type", "neoforge:mod_loaded");
        create.addProperty("modid", "create");
        conditions.add(create);
        json.add("neoforge:conditions", conditions);
        json.addProperty("type", Arffornia.MODID + ":staged");
        json.addProperty("gate", Stages.milestoneStage("tutorial/first_power"));
        JsonObject title = new JsonObject();
        title.addProperty("en", "First power");
        title.addProperty("fr", "Première énergie");
        json.add("title", title);
        JsonObject recipe = new JsonObject();
        recipe.addProperty("type", "minecraft:crafting_shaped");
        recipe.addProperty("category", "misc");
        JsonObject key = new JsonObject();
        key.add("C", ingredient("item", "create:shaft"));
        key.add("S", ingredient("tag", "minecraft:planks"));
        recipe.add("key", key);
        JsonArray pattern = new JsonArray();
        pattern.add("SSS");
        pattern.add("SCS");
        pattern.add("SSS");
        recipe.add("pattern", pattern);
        JsonObject result = new JsonObject();
        result.addProperty("count", 1);
        result.addProperty("id", "create:water_wheel");
        recipe.add("result", result);
        json.add("recipe", recipe);
        return json;
    }

    private static JsonObject ingredient(String kind, String id) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty(kind, id);
        return ingredient;
    }

    private static void writeNbt(CachedOutput cache, Path path, CompoundTag tag) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tag, bytes);
            byte[] content = bytes.toByteArray();
            cache.writeIfNeeded(path, content, Hashing.sha1().hashBytes(content));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ListTag ints(int... values) {
        ListTag list = new ListTag();
        for (int value : values) {
            list.add(IntTag.valueOf(value));
        }
        return list;
    }
}
