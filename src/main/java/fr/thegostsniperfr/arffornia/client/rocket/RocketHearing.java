package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.Cue;
import fr.thegostsniperfr.arffornia.client.rocket.RocketCues.From;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What reaches the listener of one site, tick after tick. Sound takes time: each part of the flight is heard as it was
 * when the sound left it. A cue is played once, whatever the listener does.
 */
final class RocketHearing {
    /** Blocks a second, and how close everything is heard at once: at the foot of the tower sound and picture agree. */
    static final double SPEED = 90, AT_ONCE = 40;
    /** Whatever takes longer to arrive is out of earshot. */
    private static final double LONGEST_DELAY = 6;
    private static final int DELAY_STEPS = 9;
    /** A bigger step is a jump in time, not a tick: its sounds are over. */
    private static final double LONGEST_STEP = 1;
    /** A cue the listener only catches up with after this long, by moving very fast, is dropped. */
    private static final double LONGEST_LATE = 2;
    /** The site's clock stops with the flight: what is still on its way then is heard just before. */
    private static final double BEFORE_END = 0.2;
    private static final double PAD_HEIGHT = RocketMotion.PAD / 16, BOOSTER_X = RocketMotion.BX / 16;
    private static final float[] NO_GOODS = new float[RocketSite.STANDS.size()];

    /** @param seconds the moment of the flight that is heard now, with the pose of then and where the sound left from */
    record Heard(double seconds, RocketPose pose, Vec3 at, double distance) {
    }

    private final Map<From, Heard> heard = new EnumMap<>(From.class);
    private final Map<From, RocketPose> poses = new EnumMap<>(From.class);
    private final BitSet played = new BitSet();
    @Nullable
    private RocketMotion.Timing playedOf;
    private double before = Double.NEGATIVE_INFINITY;

    RocketHearing() {
        for (From from : From.values()) {
            poses.put(from, new RocketPose());
        }
    }

    /** Null while nothing of it reaches the listener. */
    @Nullable
    Heard of(From from) {
        return heard.get(from);
    }

    /**
     * Works out what is heard now and returns the cues that arrive.
     *
     * @param isGuided the guided view is on: as in a film, sound goes with the picture however far the camera is
     */
    List<Cue> listen(RocketView site, Vec3 listener, boolean isGuided) {
        heard.clear();
        if (site.flying()) {
            for (From from : From.values()) {
                double delay = isGuided ? 0 : delay(site, from, listener);
                if (delay <= LONGEST_DELAY) {
                    double then = site.seconds - delay;
                    Vec3 at = position(site, from, then);
                    heard.put(from, new Heard(then, poses.get(from), at, at.distanceTo(listener)));
                }
            }
        }
        forgetWhatIsOver(site);
        return site.flying() ? arriving(site) : List.of();
    }

    private void forgetWhatIsOver(RocketView site) {
        double now = site.seconds, over = Double.NEGATIVE_INFINITY;
        if (now < before || now - before > LONGEST_STEP) {
            played.clear();
            over = now < LONGEST_STEP ? over : now;
        } else if (site.timing != playedOf) {
            // A flight that turns out bigger, just after the lever, does not sound its horn again.
            played.clear();
            over = before;
        }
        before = now;
        playedOf = site.timing;
        List<Cue> cues = site.cues();
        for (int i = 0; i < cues.size(); i++) {
            if (cues.get(i).at() <= over) {
                played.set(i);
            }
        }
    }

    private List<Cue> arriving(RocketView site) {
        List<Cue> arriving = new ArrayList<>();
        List<Cue> cues = site.cues();
        for (int i = played.nextClearBit(0); i < cues.size(); i = played.nextClearBit(i + 1)) {
            Cue cue = cues.get(i);
            Heard from = heard.get(cue.from());
            if (from != null && (from.seconds() >= cue.at() || site.seconds >= site.timing.end - BEFORE_END)) {
                played.set(i);
                if (from.seconds() - cue.at() < LONGEST_LATE) {
                    arriving.add(cue);
                }
            }
        }
        return arriving;
    }

    /** How long ago what is heard now left its place, which may move as fast as sound. */
    private double delay(RocketView site, From from, Vec3 listener) {
        double least = 0, most = LONGEST_DELAY;
        if (late(site, from, listener, most) > most) {
            return Double.POSITIVE_INFINITY;
        }
        if (late(site, from, listener, least) <= least) {
            return 0;
        }
        for (int i = 0; i < DELAY_STEPS; i++) {
            double middle = (least + most) / 2;
            if (late(site, from, listener, middle) > middle) {
                least = middle;
            } else {
                most = middle;
            }
        }
        return most;
    }

    /** The time sound takes from where the source was {@code ago} seconds ago. */
    private double late(RocketView site, From from, Vec3 listener, double ago) {
        return Math.max(0, position(site, from, site.seconds - ago).distanceTo(listener) - AT_ONCE) / SPEED;
    }

    /** Leaves the pose of that moment in {@link #poses}. */
    private Vec3 position(RocketView site, From from, double seconds) {
        RocketPose pose = poses.get(from);
        return switch (from) {
            case PAD -> site.toWorld(0, PAD_HEIGHT, 0);
            case TOWER -> site.toWorld(0, PAD_HEIGHT + 15, -9);
            case SHIP -> foot(site, pose, RocketBone.SHIP, 0, seconds);
            case RIGHT -> foot(site, pose, RocketBone.BOOSTER_R, BOOSTER_X, seconds);
            case LEFT -> foot(site, pose, RocketBone.BOOSTER_L, -BOOSTER_X, seconds);
        };
    }

    /** The foot of a stage, where its engines are. */
    private static Vec3 foot(RocketView site, RocketPose pose, RocketBone bone, double restX, double seconds) {
        RocketMotion.pose(pose, site.timing, seconds, NO_GOODS, 0);
        return site.toWorld(restX + pose.get(bone, RocketPose.X) / 16, PAD_HEIGHT + pose.get(bone, RocketPose.Y) / 16, pose.get(bone, RocketPose.Z) / 16);
    }
}
