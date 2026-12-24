package fr.thegostsniperfr.arffornia.rocket;

import net.minecraft.core.Direction;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What the model says about the site, baked by {@code tools/rocket/bake.py} into {@value #RESOURCE}: where the stands
 * and ports are, what each level looks like and which cells are solid. A new model is new data, no new code.
 */
public final class RocketSite {
    private static final String RESOURCE = "/arffornia/rocket/site.txt";

    /** A quay stand: its middle in model pixels, and how far its pallet is turned. */
    public record Stand(double x, double z, double yaw) {
    }

    /**
     * @param top    shift of the hold and nose, in pixels
     * @param tip    height of the nose above the pad
     * @param tow    shift of the tower's head
     * @param lift   how far above the pad the tower catches
     * @param ship   share of the ship's frost shell in use, {@code boost} the boosters'
     * @param stands the stands in use, in the order they fill
     */
    public record Level(int index, double top, double tip, double tow, double lift, boolean boosters, int bells, double ship, double boost, double power, List<Integer> stands) {
    }

    /** Model blocks: x east, y up, z towards the front. {@code solid}: which eighths, bit x + 2y + 4z; 0 only needs clearing. {@code isHull}: the rocket itself, which flies away. */
    public record Cell(int step, int x, int y, int z, int solid, boolean isHull) {
    }

    /** @param front the side its mouth opens to, the only one it works from */
    public record Port(String name, int x, int y, int z, Direction front) {
    }

    private record Data(List<Stand> stands, List<Level> levels, List<List<Cell>> cells, List<List<Port>> ports) {
    }

    private static final Data DATA = load();
    public static final List<Stand> STANDS = DATA.stands();
    public static final List<Level> LEVELS = DATA.levels();
    public static final int LAST_LEVEL = LEVELS.size() - 1;

    private RocketSite() {
    }

    public static Level level(int index) {
        return LEVELS.get(index);
    }

    public static List<Cell> cells(int level) {
        return DATA.cells().get(level);
    }

    public static List<Port> ports(int level) {
        return DATA.ports().get(level);
    }

    private static Data load() {
        try (InputStream in = RocketSite.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing from the jar");
            }
            return parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Data parse(List<String> lines) {
        Data data = new Data(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (String line : lines) {
            String[] w = line.split(" ");
            switch (w[0]) {
                case "stand" -> data.stands().add(new Stand(Double.parseDouble(w[2]), Double.parseDouble(w[3]), Double.parseDouble(w[4])));
                case "level" -> {
                    Map<String, String> v = new HashMap<>();
                    for (int i = 2; i + 1 < w.length; i += 2) {
                        v.put(w[i], w[i + 1]);
                    }
                    data.levels().add(new Level(Integer.parseInt(w[1]), number(v, "top"), number(v, "tip"), number(v, "tow"), number(v, "lift"), v.get("boosters").equals("1"),
                            Integer.parseInt(v.get("bells")), number(v, "ship"), number(v, "boost"), number(v, "power"),
                            Arrays.stream(v.get("stands").split(",")).map(Integer::valueOf).toList()));
                    data.cells().add(new ArrayList<>());
                    data.ports().add(new ArrayList<>());
                }
                case "port" -> data.ports().get(Integer.parseInt(w[1])).add(new Port(w[2], Integer.parseInt(w[3]), Integer.parseInt(w[4]), Integer.parseInt(w[5]), Objects.requireNonNull(Direction.byName(w[6]))));
                case "cell", "hull" -> {
                    for (int x = Integer.parseInt(w[5]); x <= Integer.parseInt(w[6]); x++) {
                        data.cells().get(Integer.parseInt(w[1])).add(new Cell(Integer.parseInt(w[2]), x, Integer.parseInt(w[3]), Integer.parseInt(w[4]), Integer.parseInt(w[7]), w[0].equals("hull")));
                    }
                }
                default -> {
                    if (!w[0].startsWith("#")) {
                        throw new IllegalStateException(RESOURCE + ": unexpected line '" + line + "'");
                    }
                }
            }
        }
        return data;
    }

    private static double number(Map<String, String> values, String key) {
        return Double.parseDouble(values.get(key));
    }
}
