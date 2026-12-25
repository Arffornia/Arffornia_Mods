package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketShow;

import java.util.OptionalInt;

/** The last seconds before the biggest flight, for whoever has its site in sight. */
public final class StageCountdown {
    private static final int FROM = 10;

    private StageCountdown() {
    }

    public static OptionalInt secondsLeft() {
        RocketView site = RocketClient.nearestLaunch();
        if (site == null || site.timing.liftoff != RocketShow.Size.STAGE.grade().at(site.timing.level.index()).liftoff) {
            return OptionalInt.empty();
        }
        int left = (int) Math.ceil(site.timing.liftoff - site.seconds);
        return left > 0 && left <= FROM ? OptionalInt.of(left) : OptionalInt.empty();
    }
}
