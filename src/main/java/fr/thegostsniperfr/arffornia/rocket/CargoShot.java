package fr.thegostsniperfr.arffornia.rocket;

import java.util.List;

import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.linear;
import static fr.thegostsniperfr.arffornia.rocket.RocketMotion.ramp;

/**
 * What flies from a site that has no rocket yet: each loaded pallet of the quay lights a small engine under itself and
 * goes up alone, one after the other. A pure function of the seconds since the launch, like {@link RocketMotion}.
 */
public final class CargoShot {
    /** The engine warms up, then the pallet climbs; {@link #GONE} seconds after its start it is out of sight. */
    public static final double WARM = 1.1, GONE = 7;
    /** Between one pallet and the next, long enough to be seen as two. */
    public static final double APART = 0.9;
    private static final double BACK = 1.2, SHAKE = 0.35, UNDER_QUAY = -12;

    private CargoShot() {
    }

    public static double end(int pallets) {
        return (pallets - 1) * APART + GONE + BACK;
    }

    /** Seconds since pallet number {@code place} lit its engine. */
    public static double since(double seconds, int place) {
        return seconds - place * APART;
    }

    /** Blocks above the quay. */
    public static double height(double since) {
        double u = Math.max(0, since - WARM);
        return 0.9 * u * u + 0.42 * u * u * u;
    }

    /** Blocks away from the tower, which leans over the quay. */
    public static double drift(double since) {
        double u = Math.max(0, since - WARM - 0.4);
        return 0.22 * u * u;
    }

    /** How hard the engine burns, 0 to 1. */
    public static double flame(double since) {
        return since <= 0 || since >= GONE ? 0 : 0.35 * linear(since, 0, 0.5) + 0.65 * ramp(since, WARM - 0.3, WARM + 0.2);
    }

    /** Puts the pallets of {@code stands} where they are {@code seconds} after the launch; the units on them go along. */
    public static void pose(RocketPose pose, List<Integer> stands, double seconds) {
        for (int place = 0; place < stands.size(); place++) {
            int stand = stands.get(place);
            double since = since(seconds, place);
            RocketBone pallet = RocketBone.PAL0.then(stand);
            boolean isBack = since >= GONE;
            for (int unit = 0; unit < 3; unit++) {
                RocketBone goods = RocketBone.UNIT0_0.then(stand * 3 + unit);
                pose.move(goods, 0, 0, 0);
                pose.show(goods, !isBack);
                pose.turn(RocketBone.CUR0_0.then(stand * 3 + unit), 0, 0, 0);
            }
            if (isBack) {
                pose.move(pallet, 0, UNDER_QUAY * (1 - ramp(since, GONE, GONE + BACK)), 0);
                continue;
            }
            double shake = SHAKE * linear(since, 0, WARM) * (1 - ramp(since, WARM + 1, WARM + 2));
            pose.move(pallet, shake * Math.sin(since * 67), height(since) * 16, drift(since) * 16 + shake * Math.cos(since * 79));
            pose.turn(pallet, 9 * ramp(since, WARM + 0.4, WARM + 2.4), 0, 0);
        }
    }
}
