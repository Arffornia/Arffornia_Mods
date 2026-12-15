package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where the parts of each build phase stand, in local coordinates: {@code x} across the front (-9..9), {@code y} up
 * (0..54), {@code z} away from the front (0..18). The controller is at the origin, in the middle of the front row, and
 * faces the player who placed it; the console block sits above it. The cells are the Arffornia_Assets model's
 * collision, voxelised by {@code tools/elevator/layout.py} into {@value #RESOURCE}: foot pads in the four corners,
 * legs and the deck up to 16 blocks, the mast to 52, the crown and spire to 55.
 */
public final class ElevatorLayout {
    public static final int HALF_WIDTH = 9;
    public static final int DEPTH = 19;
    public static final int HEIGHT = 55;
    /** The centre of the footprint, where the mast rises. */
    public static final int CENTRE_Z = 9;

    public record Cell(BlockPos local, PartLook look) {
    }

    private static final String RESOURCE = "/arffornia/elevator/layout.txt";
    private static final Layout LAYOUT = load();
    /** Where the capsule port feeds the storage, on the right-hand face (west when the controller faces south). */
    public static final BlockPos CAPSULE_PORT = LAYOUT.port("capsule");
    /** Where the Noyau module goes in, on the left-hand face; nothing reads it until the Noyau port exists. */
    public static final BlockPos NOYAU_PORT = LAYOUT.port("noyau");

    private ElevatorLayout() {
    }

    /** The cells {@code phase} adds; empty for the kit. */
    public static List<Cell> cells(int phase) {
        return LAYOUT.phases().get(phase);
    }

    /** Every cell of the finished Elevator, phase by phase. */
    public static List<Cell> all() {
        List<Cell> cells = new ArrayList<>();
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            cells.addAll(cells(phase));
        }
        return cells;
    }

    /** The block above the controller, placed with it. */
    public static BlockPos consoleLocal() {
        return new BlockPos(0, 1, 0);
    }

    public static BlockPos toWorld(BlockPos controller, Direction facing, BlockPos local) {
        Direction back = facing.getOpposite();
        Direction right = facing.getClockWise();
        return controller.relative(right, local.getX()).above(local.getY()).relative(back, local.getZ());
    }

    public static BlockPos toLocal(BlockPos controller, Direction facing, BlockPos world) {
        BlockPos d = world.subtract(controller);
        Direction back = facing.getOpposite();
        Direction right = facing.getClockWise();
        int x = d.getX() * right.getStepX() + d.getZ() * right.getStepZ();
        int z = d.getX() * back.getStepX() + d.getZ() * back.getStepZ();
        return new BlockPos(x, d.getY(), z);
    }

    /** What a block entity renderer drawing the whole Elevator from its controller must return as its render box. */
    public static AABB renderBox(BlockPos controller, Direction facing) {
        return AABB.of(footprint(controller, facing)).inflate(1);
    }

    /** The world box the finished Elevator of {@code controller} takes. */
    public static BoundingBox footprint(BlockPos controller, Direction facing) {
        return BoundingBox.fromCorners(toWorld(controller, facing, new BlockPos(-HALF_WIDTH, 0, 0)),
                toWorld(controller, facing, new BlockPos(HALF_WIDTH, HEIGHT - 1, DEPTH - 1)));
    }

    public static boolean inFootprint(BlockPos local) {
        return Math.abs(local.getX()) <= HALF_WIDTH && local.getZ() >= 0 && local.getZ() < DEPTH
                && local.getY() >= 0 && local.getY() < HEIGHT;
    }

    private record Layout(List<List<Cell>> phases, Map<String, BlockPos> ports) {
        BlockPos port(String name) {
            BlockPos pos = ports.get(name);
            if (pos == null) {
                throw new IllegalStateException(RESOURCE + " has no port " + name);
            }
            return pos;
        }
    }

    private static Layout load() {
        try (InputStream in = ElevatorLayout.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing from the jar");
            }
            return parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Layout parse(List<String> lines) {
        List<List<Cell>> phases = new ArrayList<>();
        for (int phase = ElevatorPhases.KIT; phase <= ElevatorPhases.LAST; phase++) {
            phases.add(new ArrayList<>());
        }
        Map<Character, PartLook> legend = new HashMap<>();
        Map<String, BlockPos> ports = new HashMap<>();
        int phase = -1;
        int y = -1;
        int z = 0;
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] words = line.split(" ");
            switch (words[0]) {
                case "size" -> {
                    if (Integer.parseInt(words[1]) != 2 * HALF_WIDTH + 1 || Integer.parseInt(words[2]) != HEIGHT
                            || Integer.parseInt(words[3]) != DEPTH) {
                        throw new IllegalStateException(RESOURCE + " is " + line + ", the layout expects "
                                + (2 * HALF_WIDTH + 1) + "x" + HEIGHT + "x" + DEPTH);
                    }
                }
                case "legend" -> {
                    for (int i = 1; i < words.length; i++) {
                        legend.put(words[i].charAt(0), PartLook.valueOf(words[i].substring(2).toUpperCase(Locale.ROOT)));
                    }
                }
                case "port" -> ports.put(words[1], new BlockPos(Integer.parseInt(words[2]), Integer.parseInt(words[3]), Integer.parseInt(words[4])));
                case "phase" -> {
                    requireWholeLayer(phase, y, z);
                    phase = Integer.parseInt(words[1]);
                    y = Integer.parseInt(words[3]);
                    z = 0;
                    if (y < 0 || y >= HEIGHT) {
                        throw new IllegalStateException(RESOURCE + ": " + line + " is outside 0.." + (HEIGHT - 1));
                    }
                }
                default -> {
                    if (phase < ElevatorPhases.FOUNDATION || phase > ElevatorPhases.LAST || line.length() != 2 * HALF_WIDTH + 1 || z >= DEPTH) {
                        throw new IllegalStateException(RESOURCE + ": unexpected row '" + line + "' in phase " + phase + " y " + y);
                    }
                    for (int i = 0; i < line.length(); i++) {
                        char c = line.charAt(i);
                        if (c != '.') {
                            PartLook look = legend.get(c);
                            if (look == null) {
                                throw new IllegalStateException(RESOURCE + ": no look for '" + c + "'");
                            }
                            phases.get(phase).add(new Cell(new BlockPos(i - HALF_WIDTH, y, z), look));
                        }
                    }
                    z++;
                }
            }
        }
        requireWholeLayer(phase, y, z);
        return new Layout(phases.stream().map(List::copyOf).toList(), Map.copyOf(ports));
    }

    private static void requireWholeLayer(int phase, int y, int rows) {
        if (phase >= 0 && rows != DEPTH) {
            throw new IllegalStateException(RESOURCE + ": phase " + phase + " y " + y + " has " + rows + " rows, not " + DEPTH);
        }
    }
}
