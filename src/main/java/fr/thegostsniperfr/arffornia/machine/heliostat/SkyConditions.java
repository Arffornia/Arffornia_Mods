package fr.thegostsniperfr.arffornia.machine.heliostat;

import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Sun and weather for a level, computed at most once per game second and shared by every receiver in it (spec 022
 * performance budget). Server thread only.
 */
public final class SkyConditions {
    public record Sky(double sun, float rain, float thunder) {
    }

    private record Cached(long second, Sky sky) {
    }

    private static final Map<ServerLevel, Cached> CACHE = new WeakHashMap<>();
    private static long computations;

    private SkyConditions() {
    }

    public static Sky of(ServerLevel level) {
        long second = level.getGameTime() / 20;
        Cached cached = CACHE.get(level);
        if (cached == null || cached.second() != second) {
            computations++;
            double sun = level.dimensionType().hasSkyLight() ? HeliostatMath.sunFactor(level.getSunAngle(1.0F)) : 0;
            cached = new Cached(second, new Sky(sun, level.getRainLevel(1.0F), level.getThunderLevel(1.0F)));
            CACHE.put(level, cached);
        }
        return cached.sky();
    }

    /** How many times the sky was computed since the server started; lets a test prove the cache is shared. */
    public static long computations() {
        return computations;
    }
}
