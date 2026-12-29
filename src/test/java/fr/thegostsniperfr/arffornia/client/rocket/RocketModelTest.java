package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is drawn, what is solid and what shines must be the same site, at every level and build step. */
class RocketModelTest {
    /** Points a block: closer than this, two faces touch. */
    private static final int FINE = 8;
    private static final int RED = 1, FLOOD = 2;

    record Stage(int level, int phase) {
    }

    static Stream<Stage> stages() {
        return RocketSite.LEVELS.stream().flatMap(level -> IntStream.rangeClosed(ElevatorPhases.FOUNDATION, ElevatorPhases.LAST).mapToObj(phase -> new Stage(level.index(), phase)));
    }

    private static RocketModel atRest(Stage stage) throws IOException {
        RocketModel model = read(stage.level());
        RocketMotion.Timing timing = RocketMotion.Grade.ORDINARY.at(stage.level());
        RocketPose pose = new RocketPose();
        RocketMotion.pose(pose, timing, timing.end, new float[RocketSite.STANDS.size()], 0);
        model.pose(pose, stage.phase(), 0);
        return model;
    }

    private static RocketModel read(int level) throws IOException {
        try (InputStream in = new BufferedInputStream(Objects.requireNonNull(RocketModelTest.class.getResourceAsStream("/assets/arffornia/rocket/level" + level + ".bin")))) {
            return new RocketModel(in);
        }
    }

    /** Every sixteenth of a block of the face, in the site's axes. */
    private static void spread(RocketModel model, RocketModel.Quad quad, Consumer<Vector3f> each) {
        Vector3f[] at = new Vector3f[4];
        for (int i = 0; i < 4; i++) {
            at[i] = model.world(quad.part()).transformPosition(new Vector3f(quad.corners()[i * 5], quad.corners()[i * 5 + 1], quad.corners()[i * 5 + 2]));
        }
        Vector3f across = at[1].sub(at[0], new Vector3f()), down = at[3].sub(at[0], new Vector3f());
        int wide = 1 + (int) (across.length() * 16), high = 1 + (int) (down.length() * 16);
        for (int i = 0; i <= wide; i++) {
            for (int j = 0; j <= high; j++) {
                each.accept(new Vector3f(at[0]).fma((float) i / wide, across).fma((float) j / high, down));
            }
        }
    }

    private static long at(Vector3f point, int perBlock) {
        return BlockPos.asLong((int) Math.floor(point.x * perBlock + 1e-3), (int) Math.floor(point.y * perBlock + 1e-3), (int) Math.floor(point.z * perBlock + 1e-3));
    }

    private static List<RocketModel.Quad> shown(RocketModel model) {
        return Stream.concat(model.fixed.stream(), model.moving.stream()).filter(quad -> model.isShown(quad.part())).toList();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void fromAfarOnlyTheShipTheBoostersAndWhatTheyCarryAreDrawn(int level) throws IOException {
        RocketModel model = read(level);
        RocketMotion.Timing timing = RocketMotion.Grade.STAGE.at(level);
        RocketPose pose = new RocketPose();
        RocketMotion.pose(pose, timing, timing.liftoff + 3, new float[RocketSite.STANDS.size()], 0);

        model.pose(pose, ElevatorPhases.LAST, 0);
        Vector3f nose = model.world(model.part(RocketBone.SHIP)).transformPosition(new Vector3f());
        model.pose(pose, ElevatorPhases.LAST, 0, true);

        assertEquals(nose, model.world(model.part(RocketBone.SHIP)).transformPosition(new Vector3f()), "the ship is where the site's own view has it");
        double lowest = model.moving.stream().filter(quad -> model.isShown(quad.part())).mapToDouble(quad -> model.world(quad.part()).transformPosition(new Vector3f()).y).min().orElseThrow();
        assertTrue(lowest > 21 + 3 * 9 / 2.0, "nothing is left on the ground, lowest at " + lowest);
        assertTrue(model.fixed.stream().noneMatch(quad -> model.isShown(quad.part())), "nor of what never moves");
    }

    /** The rocket and the pennant on the tower wear the team's colour and its ink at every size; a lamp never does. */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void theTeamsColourIsOnTheRocketAndOnThePennant(int level) throws IOException {
        RocketModel model = read(level);
        Set<Integer> rocket = Stream.of(RocketBone.SHIP, RocketBone.BOOSTER_L, RocketBone.BOOSTER_R).map(model::part).filter(part -> part >= 0).collect(Collectors.toSet());
        List<RocketModel.Quad> quads = Stream.concat(model.fixed.stream(), model.moving.stream()).toList();
        Predicate<RocketModel.Quad> onRocket = quad -> rocket.contains(quad.part()), onTower = quad -> quad.part() == ElevatorPhases.TOWER - 1;

        for (RocketModel.Paint paint : List.of(RocketModel.Paint.TEAM, RocketModel.Paint.INK)) {
            assertTrue(quads.stream().filter(onRocket).anyMatch(quad -> quad.paint() == paint), "no " + paint + " face on the rocket");
            assertTrue(quads.stream().filter(onTower).anyMatch(quad -> quad.paint() == paint), "no " + paint + " face on the tower");
        }
        assertTrue(quads.stream().noneMatch(quad -> quad.lamp() > 0 && quad.paint() != RocketModel.Paint.OWN), "a painted lamp");
    }

    /** Nothing drawn hangs in the air: from every face one can walk to the ground over faces that touch. */
    @ParameterizedTest
    @MethodSource("stages")
    void everyStandingPartIsCarriedByAnother(Stage stage) throws IOException {
        RocketModel model = atRest(stage);
        LongSet drawn = new LongOpenHashSet();
        shown(model).forEach(quad -> spread(model, quad, point -> drawn.add(at(point, FINE))));
        LongSet carried = new LongOpenHashSet();
        LongArrayFIFOQueue next = new LongArrayFIFOQueue();
        drawn.forEach(point -> {
            if (BlockPos.getY(point) <= 1 && carried.add(point)) {
                next.enqueue(point);
            }
        });
        while (!next.isEmpty()) {
            BlockPos from = BlockPos.of(next.dequeueLong());
            for (BlockPos to : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
                if (drawn.contains(to.asLong()) && carried.add(to.asLong())) {
                    next.enqueue(to.asLong());
                }
            }
        }

        Set<String> floating = new TreeSet<>();
        // The first parts stand still; ropes and lifts hold the others.
        shown(model).stream().filter(quad -> quad.part() < ElevatorPhases.LAST).forEach(quad -> spread(model, quad, point -> {
            if (!carried.contains(at(point, FINE))) {
                floating.add("%.0f %.0f %.0f".formatted(point.x, point.y, point.z));
            }
        }));

        assertEquals(Set.of(), floating, "faces that hang in the air, in blocks from the rocket's axis");
    }

    /** A solid block a player can walk or fly up to shows something of the model. */
    @ParameterizedTest
    @MethodSource("stages")
    void everySolidBlockShowsAPartOfTheModel(Stage stage) throws IOException {
        RocketModel model = atRest(stage);
        LongSet drawn = new LongOpenHashSet();
        // A face between two blocks belongs to both.
        shown(model).forEach(quad -> spread(model, quad, point -> {
            for (int corner = 0; corner < 8; corner++) {
                drawn.add(at(new Vector3f(point).add((corner & 1) * 0.04F - 0.02F, (corner >> 1 & 1) * 0.04F - 0.02F, (corner >> 2) * 0.04F - 0.02F), 1));
            }
        }));
        LongSet solid = RocketSite.cells(stage.level()).stream().filter(cell -> cell.step() <= stage.phase() && cell.solid() != 0)
                .map(cell -> BlockPos.asLong(cell.x(), cell.y(), cell.z())).collect(Collectors.toCollection(LongOpenHashSet::new));

        LongSet open = around(solid);

        List<BlockPos> empty = solid.longStream().filter(cell -> !drawn.contains(cell))
                .filter(cell -> Stream.of(Direction.values()).anyMatch(side -> open.contains(BlockPos.offset(cell, side)))).sorted().mapToObj(BlockPos::of).toList();

        assertEquals(List.of(), empty, "blocks that stop a player where nothing is drawn");
    }

    /** The free places one can reach from outside the site. */
    private static LongSet around(LongSet solid) {
        LongSet open = new LongOpenHashSet();
        LongArrayFIFOQueue next = new LongArrayFIFOQueue();
        next.enqueue(BlockPos.asLong(0, 120, 0));
        while (!next.isEmpty()) {
            long from = next.dequeueLong();
            for (Direction side : Direction.values()) {
                long to = BlockPos.offset(from, side);
                boolean isNear = Math.abs(BlockPos.getX(to)) < 20 && Math.abs(BlockPos.getZ(to)) < 20 && BlockPos.getY(to) >= 0 && BlockPos.getY(to) <= 120;
                if (isNear && !solid.contains(to) && open.add(to)) {
                    next.enqueue(to);
                }
            }
        }
        return open;
    }

    /** From the crane's first trip to the end of the flight, every halo sits on a lit lamp of the part that carries it. */
    @ParameterizedTest
    @MethodSource("stages")
    void everyHaloSitsOnALampThatIsDrawn(Stage stage) throws IOException {
        RocketModel model = read(stage.level());
        List<RocketModel.Quad> lit = Stream.concat(model.fixed.stream(), model.moving.stream()).filter(quad -> quad.lamp() == RED || quad.lamp() == FLOOD).toList();
        RocketMotion.Timing timing = RocketMotion.Grade.ORDINARY.at(stage.level());
        RocketPose pose = new RocketPose();
        RocketLights lights = new RocketLights();
        Set<String> alone = new TreeSet<>();
        for (double t = -RocketMotion.LOADING; t < timing.end + 1; t += 0.7) {
            RocketMotion.pose(pose, timing, t, RocketMotion.even(timing.level, 1), 0);
            // The flames' own halos are not lamps.
            Arrays.fill(pose.flames, 0);
            boolean fires = t > timing.ignition - 1 && t < timing.liftoff + 3;
            model.pose(pose, stage.phase(), 0);
            lights.update(model, pose, timing, fires ? -1 : t, 0, 1, Vec3.ZERO, RocketQuality.FULL);
            List<Vector3f> lamps = lit.stream().filter(quad -> model.isShown(quad.part())).map(quad -> middle(model, quad)).toList();
            for (int h = 0; h < RocketLights.HALOS; h++) {
                Vector3f halo = new Vector3f(lights.halos[h * 8], lights.halos[h * 8 + 1], lights.halos[h * 8 + 2]);
                if (lights.halos[h * 8 + 3] > 0 && lamps.stream().noneMatch(lamp -> lamp.distance(halo) < 0.5)) {
                    alone.add("%.1f %.1f %.1f at %.0f s".formatted(halo.x, halo.y, halo.z, t));
                }
            }
        }

        assertEquals(Set.of(), alone, "halos in the empty air");
    }

    @ParameterizedTest
    @MethodSource("stages")
    void aFloodlightHasAHaloFromItsFaceAndNoneFromBehind(Stage stage) throws IOException {
        RocketModel model = atRest(stage);
        List<String> wrong = new ArrayList<>();

        for (RocketModel.LampAt flood : model.floods) {
            if (model.isShown(flood.part())) {
                if (!hasHalo(model, stage, flood, 12)) {
                    wrong.add(flood.middle() + " dark from its face");
                }
                if (hasHalo(model, stage, flood, -12)) {
                    wrong.add(flood.middle() + " shines through its back");
                }
            }
        }

        assertEquals(List.of(), wrong);
    }

    /** {@code ahead}: how far in front of the lamp the eye is, in blocks. */
    private static boolean hasHalo(RocketModel model, Stage stage, RocketModel.LampAt lamp, float ahead) {
        Vector3f at = model.world(lamp.part()).transformPosition(lamp.middle(), new Vector3f());
        Vector3f eye = model.world(lamp.part()).transformDirection(lamp.shines(), new Vector3f()).mul(ahead).add(at);
        RocketLights lights = new RocketLights();
        lights.update(model, new RocketPose(), RocketMotion.Grade.ORDINARY.at(stage.level()), -1, 0, 1, new Vec3(eye), RocketQuality.FULL);
        return IntStream.range(0, RocketLights.HALOS).filter(h -> lights.halos[h * 8 + 3] > 0)
                .anyMatch(h -> at.distance(lights.halos[h * 8], lights.halos[h * 8 + 1], lights.halos[h * 8 + 2]) < 0.1);
    }

    private static Vector3f middle(RocketModel model, RocketModel.Quad quad) {
        Vector3f middle = new Vector3f();
        for (int v = 0; v < 20; v += 5) {
            middle.add(quad.corners()[v] / 4, quad.corners()[v + 1] / 4, quad.corners()[v + 2] / 4);
        }
        return model.world(quad.part()).transformPosition(middle);
    }
}
