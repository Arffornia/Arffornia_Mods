package fr.thegostsniperfr.arffornia.datagen;

import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShape;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShapes;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Writes each multiblock from a readable layer pattern: the structure template the server matches (and GuideME can
 * import), its definition and its guide page. Layers go bottom to top; in a layer, rows go from the front (north) to
 * the back and characters from west to east. The formed model is a GeckoLib asset from Arffornia_Assets.
 */
public final class MultiblockStructureProvider implements DataProvider {
    private record Multiblock(String id, String trigger, String master, String[][] layers, Map<Character, BlockState> keys,
                              JsonArray substitutes, Map<GuideMarkdown.Language, String> notes) {
        Multiblock(String id, String trigger, String master, String[][] layers, Map<Character, BlockState> keys) {
            this(id, trigger, master, layers, keys, new JsonArray(), Map.of());
        }

        Multiblock {
            keys = portsOutwards(layers, keys);
        }
    }

    private final PackOutput output;

    public MultiblockStructureProvider(PackOutput output) {
        this.output = output;
    }

    /**
     * The tier-0 Smelter, a coal-fired kiln laid out like its model (Arffornia_Assets {@code smelter_beehive_s3}): the
     * firebox (H) in the middle of the front's foot, the item output port low in the middle of the tap and mould side,
     * the item input port in the middle of the top layer, sunk in the crown.
     */
    static final String[][] SMELTER_LAYERS = {
            {"CHC", "OCC", "CCC"},
            {"BKB", "B#B", "BBB"},
            {"BBB", "BIB", "BBB"},
    };

    static Map<Character, BlockState> smelterKeys() {
        return Map.of(
                'C', ModBlocks.MACHINE_CASING.get().defaultBlockState(),
                'B', Blocks.BRICKS.defaultBlockState(),
                '#', Blocks.MAGMA_BLOCK.defaultBlockState(),
                'K', ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState(),
                'I', ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState(),
                'O', ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState(),
                'H', ModBlocks.FIREBOX.get().defaultBlockState());
    }

    /** An Alloy Furnace kiln keeps the Smelter's earlier layout, with a drive at its energy port (spec 022, spec 028). */
    static final String[][] KILN_LAYERS = {
            {"CCC", "CCC", "CCC"},
            {"BKB", "O#I", "BEB"},
            {"BBB", "BBB", "BBB"},
    };

    static Map<Character, BlockState> kilnKeys() {
        return Map.of(
                'C', ModBlocks.MACHINE_CASING.get().defaultBlockState(),
                'B', Blocks.BRICKS.defaultBlockState(),
                '#', Blocks.MAGMA_BLOCK.defaultBlockState(),
                'K', ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState(),
                'I', ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState(),
                'O', ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState(),
                'E', ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState());
    }

    /**
     * Spec 028: a firebox or, with Create, a kinetic input port may drive a machine in place of its energy port; the
     * Alloy Furnace kilns and the Assembler take the same drive blocks. Without Create the port's id is dropped when the
     * definition loads.
     */
    private static JsonObject drivesForEnergyPort() {
        JsonObject json = substitute("arffornia:energy_input_port", "arffornia:firebox");
        json.getAsJsonArray("with").add("arffornia:kinetic_input_port");
        return json;
    }

    /**
     * Spec 028: the tier-0 Smelter burns fuel in its hatch and takes no FE; with Create a kinetic input port
     * may stand in the hatch instead. It keeps what it distils (wood tar) in a fluid output port set in place of one
     * brick of its middle layer.
     */
    private static JsonArray smelterSubstitutes() {
        JsonArray substitutes = new JsonArray();
        substitutes.add(substitute("arffornia:firebox", "arffornia:kinetic_input_port"));
        JsonObject port = substitute("minecraft:bricks", "arffornia:fluid_output_port");
        port.addProperty("layer", 1);
        port.addProperty("max", 1);
        substitutes.add(port);
        JsonObject gas = substitute("minecraft:bricks", "arffornia:gas_input_port");
        gas.getAsJsonArray("with").add("arffornia:gas_output_port");
        gas.addProperty("layer", 1);
        gas.addProperty("max", 2);
        substitutes.add(gas);
        return substitutes;
    }

    /** Spec 035: with Mekanism, a gas input port fits where a fixed structure has its fluid input port. */
    private static JsonObject gasForFluidPort() {
        return substitute("arffornia:fluid_input_port", "arffornia:gas_input_port");
    }

    private static JsonArray injectorSubstitutes() {
        JsonArray substitutes = new JsonArray();
        substitutes.add(gasForFluidPort());
        return substitutes;
    }

    private static JsonObject substitute(String block, String with) {
        JsonObject json = new JsonObject();
        json.addProperty("block", block);
        JsonArray accepted = new JsonArray();
        accepted.add(with);
        json.add("with", accepted);
        return json;
    }

    private static final Map<GuideMarkdown.Language, String> SMELTER_NOTES = Map.of(
            GuideMarkdown.Language.EN, """
                    The Smelter burns coal or any furnace fuel: put it in the Firebox, at the foot of the front, by \
                    hand or with a hopper. The ingredients go in through the Item Input Port in the middle of the top: a \
                    hopper set on it feeds it. The result comes out of the Item Output Port, low on \
                    the tap side. It takes no electricity. With Create, a Kinetic Input Port turned at 32 RPM or more may take the \
                    Firebox's place.

                    One brick of the middle layer may be a Fluid Output Port. The Smelter needs it to keep wood tar: \
                    empty it with a bucket or a pipe.""",
            GuideMarkdown.Language.FR, """
                    La Fonderie brûle du charbon ou n'importe quel combustible de four : mets-le dans le Foyer, au pied de \
                    la façade, à la main ou avec un entonnoir. Les ingrédients entrent par le Port d'entrée d'objets au \
                    milieu du sommet : un entonnoir posé dessus l'alimente. Le résultat sort par le Port de \
                    sortie d'objets, en bas du côté du bec de coulée. Elle n'utilise pas d'électricité. Avec Create, un Port d'entrée \
                    cinétique tourné à 32 tr/min ou plus peut prendre la place du Foyer.

                    Une brique de la couche du milieu peut être un Port de sortie de fluide. La Fonderie en a besoin pour \
                    garder le goudron de bois : vide-le avec un seau ou un tuyau.""");

    /**
     * Spec 028: the Assembler, 5 wide, 2 deep, 3 high, laid out like its model (Arffornia_Assets {@code assembler}). From
     * the front the line runs left to right: the item input port (I) high at the left end over the drive (D) at the back,
     * the item output port (O) low at the right end with the fluid input port (F) behind it.
     */
    static final String[][] ASSEMBLER_LAYERS = {
            {"OCKCC", "FCCCD"},
            {"CCCCC", "CCCCC"},
            {"CCCCI", "CCCCC"},
    };

    static Map<Character, BlockState> assemblerKeys() {
        return Map.of(
                'C', ModBlocks.MACHINE_CASING.get().defaultBlockState(),
                'K', ModBlocks.ASSEMBLER_CONTROLLER.get().defaultBlockState(),
                'I', ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState(),
                'O', ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState(),
                'D', ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState(),
                // the model has its valve at the back, the corner could open at the end too
                'F', PortBlock.of(PortKind.FLUID_INPUT, Direction.SOUTH));
    }

    private static JsonArray assemblerSubstitutes() {
        JsonArray substitutes = new JsonArray();
        substitutes.add(drivesForEnergyPort());
        substitutes.add(gasForFluidPort());
        return substitutes;
    }

    private static final Map<GuideMarkdown.Language, String> ASSEMBLER_NOTES = Map.of(
            GuideMarkdown.Language.EN, """
                    The Assembler joins up to four items and one fluid into one part, one part at a time. Put the items \
                    into the Item Input Port, at the top of the left end, and wood tar into the Fluid Input Port, behind the \
                    right end, with a bucket or a pipe. The parts go down the line and come out of the Item Output Port, at \
                    the bottom right of the front.

                    The drive block, at the bottom of the left end, powers it. Pick one: the Energy Input Port (any mod's electricity, 2,000 FE \
                    a part), a Firebox (furnace fuel, one coal for eight parts) or, with Create, a Kinetic Input Port turned \
                    by a shaft at 32 RPM or more. All three work at the same speed. Without fuel, power or rotation the \
                    Assembler waits.""",
            GuideMarkdown.Language.FR, """
                    L'Assembleuse réunit jusqu'à quatre objets et un fluide en une pièce, une pièce à la fois. Mets les \
                    objets dans le Port d'entrée d'objets, en haut à gauche, et le goudron de bois dans le Port d'entrée de \
                    fluide, derrière l'extrémité droite, avec un seau ou un tuyau. Les pièces avancent sur la ligne et \
                    sortent par le Port de sortie d'objets, en bas à droite de la façade.

                    Le bloc moteur, en bas de l'extrémité gauche, l'alimente. Choisis-en un : le Port d'entrée d'énergie (l'électricité de \
                    n'importe quel mod, 2 000 FE par pièce), un Foyer (du combustible de four, un charbon pour huit pièces) \
                    ou, avec Create, un Port d'entrée cinétique tourné par un axe à 32 tr/min ou plus. Les trois vont à la \
                    même vitesse. Sans combustible, énergie ni rotation, l'Assembleuse attend.""");

    /** The Particle Accelerator's Injector (spec 022): the beam starts and ends at its controller, in the front face. */
    private static final String[][] INJECTOR_LAYERS = {
            {"CCC", "CCC", "CCC"},
            {"CKC", "ICE", "CCC"},
            {"CCC", "CFC", "CCC"},
    };

    /**
     * A detector (spec 022): a 5x5x5 shell with a beam hole through its front and back, its core in the middle on the
     * beam line, an output port and an energy port in the side walls.
     */
    private static final String[][] DETECTOR_LAYERS = {
            {"CCCCC", "CCCCC", "CCCCC", "CCCCC", "CCCCC"},
            {"CCCCC", "C   C", "C   C", "C   C", "CCCCC"},
            {"CC CC", "C   C", "O K E", "C   C", "CC CC"},
            {"CCCCC", "C   C", "C   C", "C   C", "CCCCC"},
            {"CCCCC", "CCCCC", "CCCCC", "CCCCC", "CCCCC"},
    };

    private static Map<Character, BlockState> injectorKeys() {
        return Map.of(
                'C', ModBlocks.MACHINE_CASING.get().defaultBlockState(),
                'K', ModBlocks.INJECTOR_CONTROLLER.get().defaultBlockState(),
                'I', ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState(),
                'E', ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState(),
                'F', ModBlocks.FLUID_INPUT_PORT.get().defaultBlockState());
    }

    private static Map<Character, BlockState> detectorKeys(Block core) {
        return Map.of(
                'C', ModBlocks.MACHINE_CASING.get().defaultBlockState(),
                'K', core.defaultBlockState(),
                'O', ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState(),
                'E', ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState());
    }

    private static List<Multiblock> multiblocks() {
        return List.of(
                new Multiblock("smelter", "arffornia:smelter_controller", "arffornia:smelter", SMELTER_LAYERS, smelterKeys(),
                        smelterSubstitutes(), SMELTER_NOTES),
                new Multiblock("assembler", "arffornia:assembler_controller", "arffornia:assembler", ASSEMBLER_LAYERS, assemblerKeys(),
                        assemblerSubstitutes(), ASSEMBLER_NOTES),
                new Multiblock("particle_injector", "arffornia:injector_controller", "arffornia:particle_injector", INJECTOR_LAYERS, injectorKeys(),
                        injectorSubstitutes(), Map.of()),
                new Multiblock("spectrometer", "arffornia:spectrometer_core", "arffornia:spectrometer", DETECTOR_LAYERS, detectorKeys(ModBlocks.SPECTROMETER_CORE.get())),
                new Multiblock("calorimeter", "arffornia:calorimeter_core", "arffornia:calorimeter", DETECTOR_LAYERS, detectorKeys(ModBlocks.CALORIMETER_CORE.get())),
                new Multiblock("quantum_trap", "arffornia:quantum_trap_core", "arffornia:quantum_trap", DETECTOR_LAYERS, detectorKeys(ModBlocks.QUANTUM_TRAP_CORE.get())),
                new Multiblock("void_analyser", "arffornia:void_analyser_core", "arffornia:void_analyser", DETECTOR_LAYERS, detectorKeys(ModBlocks.VOID_ANALYSER_CORE.get())));
    }

    /** The Alloy Furnace (spec 022): two or three unformed Smelters whose fronts open onto channels to its crucible. */
    private static JsonObject alloyFurnace() {
        JsonObject unit = new JsonObject();
        JsonArray layers = new JsonArray();
        for (String[] layer : KILN_LAYERS) {
            JsonArray rows = new JsonArray();
            for (String row : layer) {
                rows.add(row);
            }
            layers.add(rows);
        }
        unit.add("layers", layers);
        JsonObject key = new JsonObject();
        kilnKeys().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> key.addProperty(entry.getKey().toString(), BuiltInRegistries.BLOCK.getKey(entry.getValue().getBlock()).toString()));
        unit.add("key", key);
        JsonObject shape = new JsonObject();
        shape.addProperty("type", "arffornia:linked_units");
        shape.add("unit", unit);
        shape.addProperty("unit_trigger", "arffornia:smelter_controller");
        JsonArray link = new JsonArray();
        link.add("arffornia:molten_channel");
        shape.add("link", link);
        JsonObject units = new JsonObject();
        units.addProperty("min", 2);
        units.addProperty("max", 4);
        shape.add("units", units);
        // Gunmetal, the first alloy, has three metals and each kiln melts one
        shape.addProperty("planned_units", 3);
        shape.addProperty("max_links", 16);
        JsonArray substitutes = new JsonArray();
        substitutes.add(drivesForEnergyPort());
        shape.add("substitutes", substitutes);
        JsonObject json = new JsonObject();
        json.add("shape", shape);
        json.addProperty("trigger", "arffornia:alloy_crucible");
        json.addProperty("master", "arffornia:alloy_furnace");
        return json;
    }

    private static final Map<GuideMarkdown.Language, String> ALLOY_FURNACE_NOTES = Map.of(
            GuideMarkdown.Language.EN, """
                    The Alloy Furnace is a crucible fed by two to four kilns. Run Molten Channels, all at the crucible's height \
                    and 16 at most, from the crucible to each kiln. A Smelter Controller stands in the middle of each kiln's \
                    front, against its channel. Leave the kilns unformed: use the Wrench on the crucible only.

                    Each kiln melts one metal. The Gunmetal Ingot takes three: copper, tin and zinc. Build three kilns, as drawn \
                    below. With two, the screen says the machine is too small.

                    A kiln is not laid out like a Smelter: follow the layers below. Its Energy Input Port may be a Firebox or, \
                    with Create, a Kinetic Input Port.""",
            GuideMarkdown.Language.FR, """
                    Le Four à alliage est un creuset alimenté par deux à quatre fours. Pose des Rigoles de métal fondu, toutes à la \
                    hauteur du creuset et 16 au plus, du creuset jusqu'à chaque four. Un Contrôleur de fonderie se place au \
                    milieu de l'avant de chaque four, contre sa rigole. Ne forme pas les fours : utilise la clé sur le creuset \
                    seulement.

                    Chaque four fond un seul métal. Le Lingot de bronze à canon en demande trois : cuivre, étain et zinc. Bâtis \
                    trois fours, comme sur le plan. Avec deux, l'écran dit que la machine est trop petite.

                    Un four n'a pas la même disposition qu'une Fonderie : suis les couches ci-dessous. Son Port d'entrée \
                    d'énergie peut être un Foyer ou, avec Create, un Port d'entrée cinétique.""");

    /** The guide page of the Alloy Furnace draws the plan of its shape, the one the hologram and JEI show. */
    private static void writeAlloyFurnacePage(CachedOutput cache, Path assets, GuideMarkdown.Language language) {
        MultiblockShape shape = MultiblockShapes.CODEC.parse(JsonOps.INSTANCE, alloyFurnace().get("shape")).getOrThrow();
        MultiblockPlan plan = MultiblockPlan.of(new MultiblockDefinition(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "alloy_furnace"),
                shape, ModBlocks.ALLOY_CRUCIBLE.get(), ModBlocks.ALLOY_FURNACE.get(), Optional.empty()));
        char[][][] cells = new char[plan.height()][plan.span(Direction.Axis.Z)][plan.span(Direction.Axis.X)];
        for (char[][] layer : cells) {
            for (char[] row : layer) {
                Arrays.fill(row, ' ');
            }
        }
        Map<BlockState, Character> keys = new LinkedHashMap<>();
        for (BlockPlacement block : plan.blocks()) {
            char key = keys.computeIfAbsent(block.state(), state -> (char) ('A' + keys.size()));
            cells[block.pos().getY()][block.pos().getZ()][block.pos().getX()] = key;
        }
        String[][] layers = Arrays.stream(cells).map(layer -> Arrays.stream(layer).map(String::new).toArray(String[]::new)).toArray(String[][]::new);
        Map<Character, BlockState> states = new LinkedHashMap<>();
        keys.forEach((state, key) -> states.put(key, state));
        writeGuidePage(cache, assets, "alloy_furnace", "arffornia:alloy_crucible", layers, states, ALLOY_FURNACE_NOTES.get(language), language);
    }

    /**
     * The Settling Tank (spec 022): a hollow box of tank casing from 3x3x3 to 9x9x9, glass allowed inside its faces.
     * Its guide page shows the smallest tank; the notes say how size sets the capacity.
     */
    private static JsonObject settlingTank() {
        JsonObject shape = new JsonObject();
        shape.addProperty("type", "arffornia:cuboid");
        JsonArray frame = new JsonArray();
        frame.add("arffornia:settling_tank_casing");
        shape.add("frame", frame);
        JsonArray windows = new JsonArray();
        windows.add("minecraft:glass");
        windows.add("minecraft:tinted_glass");
        shape.add("windows", windows);
        shape.addProperty("interior", "hollow");
        shape.add("min", size(3, 3, 3));
        shape.add("max", size(9, 9, 9));
        JsonObject ports = new JsonObject();
        ports.add("fluid_input", range(1, 2));
        ports.add("fluid_output", range(1, 2));
        ports.add("item_output", range(1, 1));
        ports.add("gas_input", range(0, 1));
        ports.add("gas_output", range(0, 1));
        shape.add("ports", ports);
        JsonObject json = new JsonObject();
        json.add("shape", shape);
        json.addProperty("trigger", "arffornia:settling_tank_controller");
        json.addProperty("master", "arffornia:settling_tank");
        return json;
    }

    private static final String[][] SETTLING_TANK_EXAMPLE = {
            {"CCC", "CCC", "CCC"},
            {"CKC", "F O", "CDC"},
            {"CCC", "CGC", "CCC"},
    };

    private static Map<Character, BlockState> settlingTankKeys() {
        return Map.of(
                'C', ModBlocks.SETTLING_TANK_CASING.get().defaultBlockState(),
                'K', ModBlocks.SETTLING_TANK_CONTROLLER.get().defaultBlockState(),
                'F', ModBlocks.FLUID_INPUT_PORT.get().defaultBlockState(),
                'D', ModBlocks.FLUID_OUTPUT_PORT.get().defaultBlockState(),
                'O', ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState(),
                'G', Blocks.GLASS.defaultBlockState());
    }

    private static final Map<GuideMarkdown.Language, String> SETTLING_TANK_NOTES = Map.of(
            GuideMarkdown.Language.EN, """
                    Any hollow box of Settling Tank Casing from 3x3x3 to 9x9x9 works. Glass may replace casing inside a face, \
                    never on an edge. It needs one or two Fluid Input Ports, one or two Fluid Output Ports and one Item \
                    Output Port for the slag.

                    Every block of air inside holds 16 buckets: a 3x3x3 tank holds 16 buckets, a 9x9x9 tank 5,488. Lava left \
                    in the tank settles out slag every 10 seconds, up to 4 pieces at a time.""",
            GuideMarkdown.Language.FR, """
                    N'importe quelle boîte creuse de Carcasse de bassin de décantation, de 3x3x3 à 9x9x9, convient. Le verre \
                    peut remplacer la carcasse au milieu d'une face, jamais sur une arête. Il faut un ou deux Ports d'entrée \
                    de fluide, un ou deux Ports de sortie de fluide et un Port de sortie d'objets pour les scories.

                    Chaque bloc d'air à l'intérieur contient 16 seaux : un bassin de 3x3x3 contient 16 seaux, un bassin de \
                    9x9x9 en contient 5 488. La lave laissée dans le bassin dépose des scories toutes les 10 secondes, jusqu'à \
                    4 à la fois.""");

    /**
     * The Tunnel Kiln (spec 022): an entry, 3 to 24 segments of tunnel casing around an open centre, then an exit.
     * Its guide page shows the shortest tunnel with glass in the side of its segments, to watch the items ride.
     */
    private static JsonObject tunnelKiln() {
        JsonObject shape = new JsonObject();
        shape.addProperty("type", "arffornia:line");
        JsonArray casing = new JsonArray();
        casing.add("arffornia:tunnel_kiln_casing");
        shape.add("casing", casing);
        JsonArray windows = new JsonArray();
        windows.add("minecraft:glass");
        windows.add("minecraft:tinted_glass");
        shape.add("windows", windows);
        shape.addProperty("exit", "arffornia:tunnel_kiln_exit");
        shape.add("segments", range(3, 24));
        JsonObject entryPorts = new JsonObject();
        entryPorts.add("item_input", range(1, 2));
        entryPorts.add("energy_input", range(1, 2));
        shape.add("entry_ports", entryPorts);
        JsonObject exitPorts = new JsonObject();
        exitPorts.add("item_output", range(1, 2));
        shape.add("exit_ports", exitPorts);
        JsonObject json = new JsonObject();
        json.add("shape", shape);
        json.addProperty("trigger", "arffornia:tunnel_kiln_entry");
        json.addProperty("master", "arffornia:tunnel_kiln");
        return json;
    }

    private static final String[][] TUNNEL_KILN_EXAMPLE = {
            {"CCC", "CCC", "CCC", "CCC", "CCC"},
            {"IKE", "C G", "C G", "C G", "OXC"},
            {"CCC", "CCC", "CCC", "CCC", "CCC"},
    };

    private static Map<Character, BlockState> tunnelKilnKeys() {
        return Map.of(
                'C', ModBlocks.TUNNEL_KILN_CASING.get().defaultBlockState(),
                'K', ModBlocks.TUNNEL_KILN_ENTRY.get().defaultBlockState(),
                'X', ModBlocks.TUNNEL_KILN_EXIT.get().defaultBlockState(),
                'I', ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState(),
                'E', ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState(),
                'O', ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState(),
                'G', Blocks.GLASS.defaultBlockState());
    }

    private static final Map<GuideMarkdown.Language, String> TUNNEL_KILN_NOTES = Map.of(
            GuideMarkdown.Language.EN, """
                    The tunnel runs straight back from the entry, through 3 to 24 segments, to the Tunnel Kiln Exit. Each \
                    segment is a ring of eight Tunnel Kiln Casing around an open centre; glass may replace casing in a \
                    segment. The ring around the entry holds the Item Input and Energy Input Ports, the ring around the exit \
                    the Item Output Port.

                    Every item spends its recipe's time inside the tunnel. A segment holds one item at a time, so a longer \
                    tunnel fires more items at once: 24 segments fire eight times as many as 3. The kiln pauses while part of \
                    it is in a chunk that is not loaded and active.""",
            GuideMarkdown.Language.FR, """
                    Le tunnel part tout droit derrière l'entrée, traverse 3 à 24 segments et finit sur la Sortie de four \
                    tunnel. Chaque segment est un anneau de huit Carcasses de four tunnel autour d'un centre vide ; le verre \
                    peut remplacer la carcasse dans un segment. L'anneau autour de l'entrée porte les Ports d'entrée \
                    d'objets et d'énergie, celui autour de la sortie le Port de sortie d'objets.

                    Chaque objet passe le temps de sa recette dans le tunnel. Un segment porte un objet à la fois : un tunnel \
                    plus long cuit plus d'objets en même temps, 24 segments huit fois plus que 3. Le four se met en pause \
                    quand une partie est dans un chunk qui n'est pas chargé et actif.""");

    private static JsonArray size(int width, int height, int depth) {
        JsonArray array = new JsonArray();
        array.add(width);
        array.add(height);
        array.add(depth);
        return array;
    }

    private static JsonObject range(int min, int max) {
        JsonObject range = new JsonObject();
        range.addProperty("min", min);
        range.addProperty("max", max);
        return range;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        List<CompletableFuture<?>> writes = new ArrayList<>();
        Path data = output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(Arffornia.MODID);
        Path assets = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK).resolve(Arffornia.MODID);
        writes.add(DataProvider.saveStable(cache, alloyFurnace(), data.resolve("multiblock/alloy_furnace.json")));
        writes.add(DataProvider.saveStable(cache, settlingTank(), data.resolve("multiblock/settling_tank.json")));
        writes.add(DataProvider.saveStable(cache, tunnelKiln(), data.resolve("multiblock/tunnel_kiln.json")));
        for (GuideMarkdown.Language language : GuideMarkdown.Language.values()) {
            writes.add(CompletableFuture.runAsync(() -> writeGuidePage(cache, assets, "tunnel_kiln", "arffornia:tunnel_kiln_entry",
                    TUNNEL_KILN_EXAMPLE, portsOutwards(TUNNEL_KILN_EXAMPLE, tunnelKilnKeys()), TUNNEL_KILN_NOTES.get(language), language)));
        }
        for (GuideMarkdown.Language language : GuideMarkdown.Language.values()) {
            writes.add(CompletableFuture.runAsync(() -> writeGuidePage(cache, assets, "settling_tank", "arffornia:settling_tank_controller",
                    SETTLING_TANK_EXAMPLE, portsOutwards(SETTLING_TANK_EXAMPLE, settlingTankKeys()), SETTLING_TANK_NOTES.get(language), language)));
        }
        for (GuideMarkdown.Language language : GuideMarkdown.Language.values()) {
            writes.add(CompletableFuture.runAsync(() -> writeAlloyFurnacePage(cache, assets, language)));
        }
        for (Multiblock multiblock : multiblocks()) {
            writes.add(CompletableFuture.runAsync(() -> writeNbt(cache, data.resolve("structure/multiblock/" + multiblock.id() + ".nbt"), template(multiblock.layers(), multiblock.keys()))));
            writes.add(DataProvider.saveStable(cache, definition(multiblock), data.resolve("multiblock/" + multiblock.id() + ".json")));
            for (GuideMarkdown.Language language : GuideMarkdown.Language.values()) {
                writes.add(CompletableFuture.runAsync(() -> writeGuidePage(cache, assets, multiblock.id(), multiblock.trigger(),
                        multiblock.layers(), multiblock.keys(), multiblock.notes().getOrDefault(language, "") + MaterialRecipeProvider.guideTable(multiblock.id(), language), language)));
            }
        }
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    private static void writeGuidePage(CachedOutput cache, Path assets, String id, String trigger, String[][] layers,
                                       Map<Character, BlockState> keys, String notes, GuideMarkdown.Language language) {
        String langCode = language.name().toLowerCase() + (language == GuideMarkdown.Language.EN ? "_us" : "_fr");
        Map<Character, String> blockIds = new LinkedHashMap<>();
        keys.forEach((key, value) -> blockIds.put(key, BuiltInRegistries.BLOCK.getKey(value.getBlock()).toString()));
        Map<Character, String> facings = new LinkedHashMap<>();
        keys.forEach((key, value) -> value.getOptionalValue(value.getBlock() instanceof PortBlock ? PortBlock.FACING : HorizontalDirectionalBlock.FACING)
                .filter(facing -> facing != Direction.NORTH).ifPresent(facing -> facings.put(key, facing.getSerializedName())));
        String title = langValue(langCode, "block." + Arffornia.MODID + "." + id);
        String page = GuideMarkdown.multiblockPage(language, title, trigger, MaterialRecipeProvider.madeBy(id), List.of(layers), blockIds, facings, notes);
        String folder = language == GuideMarkdown.Language.EN ? "" : "_" + langCode + "/";
        byte[] content = page.getBytes(StandardCharsets.UTF_8);
        try {
            cache.writeIfNeeded(assets.resolve("guides/" + Arffornia.MODID + "/guide/" + folder + "multiblocks/" + id + ".md"), content,
                    Hashing.sha1().hashBytes(content));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String langValue(String langCode, String key) {
        try (InputStream stream = MultiblockStructureProvider.class.getResourceAsStream("/assets/" + Arffornia.MODID + "/lang/" + langCode + ".json")) {
            return com.google.gson.JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject().get(key).getAsString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void writeNbt(CachedOutput cache, Path path, CompoundTag tag) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tag, bytes);
            byte[] content = bytes.toByteArray();
            cache.writeIfNeeded(path, content, Hashing.sha1().hashBytes(content));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The keys with the front of each port turned out of the pattern, which must hold each kind of port at most once. */
    static Map<Character, BlockState> portsOutwards(String[][] layers, Map<Character, BlockState> keys) {
        Map<BlockPos, Character> cells = new LinkedHashMap<>();
        for (int y = 0; y < layers.length; y++) {
            for (int z = 0; z < layers[y].length; z++) {
                for (int x = 0; x < layers[y][z].length(); x++) {
                    if (layers[y][z].charAt(x) != ' ') {
                        cells.put(new BlockPos(x, y, z), layers[y][z].charAt(x));
                    }
                }
            }
        }
        Map<Character, BlockState> turned = new HashMap<>(keys);
        PortBlock.turnedOutwards(cells.entrySet().stream().map(cell -> new BlockPlacement(cell.getKey(), keys.get(cell.getValue()))).toList())
                .stream().filter(block -> block.state().getBlock() instanceof PortBlock)
                .forEach(block -> turned.put(cells.get(block.pos()), block.state()));
        return turned;
    }

    /** A structure template from layers (bottom to top, rows north to south, characters west to east); a space is air. */
    static CompoundTag template(String[][] layers, Map<Character, BlockState> keys) {
        List<Character> palette = new ArrayList<>(keys.keySet().stream().sorted().toList());
        ListTag paletteTag = new ListTag();
        palette.forEach(key -> paletteTag.add(NbtUtils.writeBlockState(keys.get(key))));
        ListTag blocks = new ListTag();
        for (int y = 0; y < layers.length; y++) {
            for (int z = 0; z < layers[y].length; z++) {
                for (int x = 0; x < layers[y][z].length(); x++) {
                    char key = layers[y][z].charAt(x);
                    if (key == ' ') {
                        continue;
                    }
                    CompoundTag block = new CompoundTag();
                    block.put("pos", ints(x, y, z));
                    block.putInt("state", palette.indexOf(key));
                    blocks.add(block);
                }
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        tag.put("size", ints(layers[0][0].length(), layers.length, layers[0].length));
        tag.put("palette", paletteTag);
        tag.put("blocks", blocks);
        tag.put("entities", new ListTag());
        return tag;
    }

    private static ListTag ints(int... values) {
        ListTag list = new ListTag();
        for (int value : values) {
            list.add(IntTag.valueOf(value));
        }
        return list;
    }

    private static JsonObject definition(Multiblock multiblock) {
        JsonObject json = new JsonObject();
        json.addProperty("structure", Arffornia.MODID + ":multiblock/" + multiblock.id());
        json.addProperty("trigger", multiblock.trigger());
        json.addProperty("master", multiblock.master());
        if (!multiblock.substitutes().isEmpty()) {
            json.add("substitutes", multiblock.substitutes());
        }
        return json;
    }

    @Override
    public String getName() {
        return "Arffornia multiblocks";
    }
}
