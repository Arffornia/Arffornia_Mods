package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.config.ClientConfig;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;

/**
 * What the show may cost. {@code puffs} is the most smoke ever alive at once, whatever the flight; {@code pixels} is
 * the size on screen under which a face of the model is not drawn.
 */
public enum RocketQuality {
    SMALL(1200, 3, 12), MEDIUM(3600, 1.5F, 20), FULL(9000, 0.75F, RocketLights.HALOS);

    public final int puffs;
    final float pixels;
    final int halos;

    /** Set while a benchmark or a picture asks for one level; null follows the setting. */
    static RocketQuality forced;
    private static RocketQuality automatic;
    private static float slowSeconds;

    RocketQuality(int puffs, float pixels, int halos) {
        this.puffs = puffs;
        this.pixels = pixels;
        this.halos = halos;
    }

    static RocketQuality current() {
        if (forced != null) {
            return forced;
        }
        return switch (ClientConfig.ROCKET_QUALITY.get()) {
            case SMALL -> SMALL;
            case MEDIUM -> MEDIUM;
            case FULL -> FULL;
            case AUTO -> automatic();
        };
    }

    private static RocketQuality automatic() {
        if (automatic == null) {
            Minecraft mc = Minecraft.getInstance();
            boolean fast = mc.options.graphicsMode().get() == GraphicsStatus.FAST;
            automatic = switch (mc.options.particles().get()) {
                case ParticleStatus.MINIMAL -> SMALL;
                case ParticleStatus.DECREASED -> fast ? SMALL : MEDIUM;
                case ParticleStatus.ALL -> fast ? MEDIUM : FULL;
            };
        }
        return automatic;
    }

    /** One level down after two seconds under 45 images a second in a flight; never up again before the next one. */
    static void watch(float frameSeconds, boolean flying) {
        if (!flying || forced != null || ClientConfig.ROCKET_QUALITY.get() != ClientConfig.RocketQualityChoice.AUTO) {
            slowSeconds = 0;
            return;
        }
        slowSeconds = Math.max(0, slowSeconds + (frameSeconds > 1 / 45F ? Math.min(frameSeconds, 0.2F) : -frameSeconds));
        if (slowSeconds > 2 && automatic().ordinal() > 0) {
            automatic = values()[automatic.ordinal() - 1];
            slowSeconds = 0;
        }
    }

    /** What a benchmark found for this machine, kept for the session when the setting is automatic. */
    static void advise(RocketQuality level) {
        automatic = level;
    }
}
