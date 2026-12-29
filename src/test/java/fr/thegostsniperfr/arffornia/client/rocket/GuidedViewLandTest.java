package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.ClearShot;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The film of a launch, played over real shapes of land: at every moment the camera is in the open and sees what it films. */
class GuidedViewLandTest {
    private static final Path PLOT = Path.of("src/generated/resources/data/arffornia/structure/tutorial/factory_v1.nbt");
    /** The rocket's axis on the ground of the tour's islet, seen from the plot's corner. */
    private static final Vec3 TOUR_ROCKET = new Vec3(17, 1, -21);
    /** Blocks that hide nothing behind them. */
    private static final String THIN = ".*(_wall|chain|lantern|campfire|slab)$";
    private static final double STEP = 1 / 20.0;

    /** Land by the height of its ground, around a rocket at the origin; the site itself is always levelled. */
    enum Shape {
        FLAT, HILLSIDE, PIT, WALL, HILLTOP;

        int ground(int x, int z) {
            boolean isSite = Math.abs(x) <= 11 && Math.abs(z) <= 12;
            return isSite ? 0 : switch (this) {
                case FLAT -> 0;
                case HILLSIDE -> Mth.clamp(z - 10, 0, 45);
                case PIT -> 24;
                case WALL -> z == 20 || z == 21 ? 30 : 0;
                case HILLTOP -> -(int) (Math.hypot(x, z) / 3);
            };
        }
    }

    private interface Ground {
        boolean isSolid(int x, int y, int z);
    }

    /** Nobody films from inside a pane of ice, though the rocket shows through it. */
    @Test
    void thePlaceOfTheFilmIsLeftWhenABlockFillsItEvenASeeThroughOne() {
        Vec3 wanted = new Vec3(20.5, 5.5, 0.5);
        ClearShot.Land ice = new ClearShot.Land() {
            @Override
            public boolean hides(int x, int y, int z) {
                return false;
            }

            @Override
            public boolean fills(int x, int y, int z) {
                return x == 20 && y == 5 && z == 0;
            }

            @Override
            public boolean isOfSite(int x, int y, int z) {
                return false;
            }

            @Override
            public boolean isKnown(int x, int z) {
                return true;
            }
        };

        Vec3 eye = new ClearShot().from(ice, wanted, new Vec3(0.5, 20, 0.5));

        assertTrue(eye != null && ClearShot.isOpen(ice, eye), "still at " + eye);
    }

    private static ClearShot.Land land(Ground ground) {
        return new ClearShot.Land() {
            @Override
            public boolean hides(int x, int y, int z) {
                return ground.isSolid(x, y, z);
            }

            @Override
            public boolean fills(int x, int y, int z) {
                return ground.isSolid(x, y, z);
            }

            @Override
            public boolean isOfSite(int x, int y, int z) {
                return false;
            }

            @Override
            public boolean isKnown(int x, int z) {
                return true;
            }
        };
    }

    private static Ground tourPlot() throws IOException {
        CompoundTag plot = NbtIo.readCompressed(PLOT, NbtAccounter.unlimitedHeap());
        ListTag palette = plot.getList("palette", Tag.TAG_COMPOUND);
        Map<BlockPos, String> blocks = new HashMap<>();
        for (Tag tag : plot.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) tag;
            ListTag pos = block.getList("pos", Tag.TAG_INT);
            String name = palette.getCompound(block.getInt("state")).getString("Name");
            if (!name.matches(THIN) && !name.equals("minecraft:structure_block")) {
                blocks.put(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)), name);
            }
        }
        return (x, y, z) -> blocks.containsKey(new BlockPos(x, y, z));
    }

    /** The moments the film shows the ground instead of the rocket, by whole second. */
    private static Set<String> blocked(Ground ground, Vec3 rocket, RocketMotion.Grade grade, int level) {
        RocketMotion.Timing timing = grade.at(level);
        RocketFilm film = new RocketFilm();
        RocketPose pose = new RocketPose();
        ClearShot shot = new ClearShot();
        Set<String> blocked = new TreeSet<>();
        for (double t = 0; t < timing.end; t += STEP) {
            RocketMotion.pose(pose, timing, t, new float[RocketSite.STANDS.size()], t);
            film.at(timing, t, pose, t);
            Vec3 look = rocket.add(film.lookX, film.lookY, film.lookZ);
            Vec3 eye = shot.from(land(ground), rocket.add(film.x, film.y, film.z), look);
            if (eye == null) {
                blocked.add((int) t + " s: nowhere");
                continue;
            }
            Vec3 view = look.subtract(eye);
            for (double along = 0; along < view.length() - 2; along += 0.2) {
                BlockPos at = BlockPos.containing(eye.add(view.normalize().scale(along)));
                if (ground.isSolid(at.getX(), at.getY(), at.getZ())) {
                    blocked.add((int) t + " s");
                }
            }
        }
        return blocked;
    }

    @Test
    void theLaunchIsSeenFromTheTourPlot() throws IOException {
        assertEquals(Set.of(), blocked(tourPlot(), TOUR_ROCKET, RocketMotion.Grade.ORDINARY, 0));
    }

    @ParameterizedTest
    @EnumSource(Shape.class)
    void everyFlightIsSeenOnAnyLand(Shape shape) {
        Ground ground = (x, y, z) -> y < shape.ground(x, z);
        Set<String> blocked = new TreeSet<>();

        for (RocketMotion.Grade grade : RocketMotion.Grade.values()) {
            for (int level = 0; level <= RocketSite.LAST_LEVEL; level++) {
                for (String moment : blocked(ground, Vec3.ZERO, grade, level)) {
                    blocked.add(grade + " " + level + " at " + moment);
                }
            }
        }

        assertEquals(Set.of(), blocked);
    }

    @Test
    void theFilmKeepsItsOwnPlacesOnOpenLand() {
        ClearShot shot = new ClearShot();
        Vec3 wanted = new Vec3(15, 1.62, 36), look = new Vec3(0, 23, 0);

        assertEquals(wanted, shot.from(land((x, y, z) -> y < 0), wanted, look));
    }

    @Test
    void theViewStaysWhereItMovedWhileTheShotLasts() {
        ClearShot shot = new ClearShot();
        ClearShot.Land wall = land((x, y, z) -> y < 0 || z == 20 && y < 12);
        Vec3 look = new Vec3(0, 23, 0);

        Vec3 first = shot.from(wall, new Vec3(15, 1.62, 36), look), second = shot.from(wall, new Vec3(15, 1.62, 36.1), look);

        assertTrue(first.distanceTo(second) < 0.5, first + " then " + second);
    }

    @Test
    void aRocketWalledInOnEverySideHasNoPlace() {
        assertEquals(null, new ClearShot().from(land((x, y, z) -> true), new Vec3(15, 1.62, 36), new Vec3(0, 23, 0)));
    }
}
