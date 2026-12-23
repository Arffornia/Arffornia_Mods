package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.scene.RocketScene;

import java.util.Locale;

/** What the scene harness needs of the rocket: the quality a shot names, and the timings of its frames. */
public final class RocketSceneHooks {
    private RocketSceneHooks() {
    }

    public static void prepare(String shot) {
        if (!shot.startsWith(RocketScene.PREFIX)) {
            return;
        }
        if (shot.contains("bench")) {
            RocketQuality.forced = null;
            RocketBench.start(shot.contains("quick") ? 0.25 : 1);
            return;
        }
        RocketClient.hidden = shot.contains("_off");
        for (RocketQuality quality : RocketQuality.values()) {
            if (shot.contains("_" + quality.name().toLowerCase(Locale.ROOT))) {
                RocketQuality.forced = quality;
            }
        }
    }

    /** A benchmark is playing: the shot is its result screen. */
    public static boolean busy() {
        return RocketBench.running();
    }

    public static void startTiming() {
        RocketTimers.start();
    }

    public static String timings(String shot) {
        if (!shot.startsWith(RocketScene.PREFIX)) {
            return "";
        }
        String line = RocketTimers.report() + String.format(Locale.ROOT, " draws=%d quads=%d puffs=%d", RocketRenderer.drawCalls, RocketRenderer.quads, RocketRenderer.puffsDrawn);
        RocketTimers.stop();
        return line;
    }
}
