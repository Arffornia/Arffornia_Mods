package fr.thegostsniperfr.arffornia.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * The website hero's chimney smoke in game: a puff leaves the mouth dark and as wide as the opening, rises fast
 * then slows as it cools, and grows and greys out before it fades (tools/scenes/website-hero/factory.js in Assets).
 */
public class KilnSmokeParticle extends TextureSheetParticle {
    private static final float[][] COLOUR_STOPS = {
            {0f, 58, 53, 57}, {0.12f, 78, 72, 78}, {0.4f, 116, 110, 118}, {1f, 172, 167, 176}};
    private static final float GROWTH = 0.5f;

    private final SpriteSet sprites;
    private final float mouthSize;

    protected KilnSmokeParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 60 + random.nextInt(20);
        this.friction = 0.97f;
        this.gravity = 0f;
        this.hasPhysics = false;
        this.mouthSize = 0.18f + random.nextFloat() * 0.05f;
        age(0f);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            xd += (random.nextFloat() - 0.5f) * 0.002f;
            zd += (random.nextFloat() - 0.5f) * 0.002f;
            age((float) age / lifetime);
        }
    }

    private void age(float q) {
        quadSize = mouthSize + GROWTH * (float) Math.pow(q, 0.8);
        alpha = 0.95f * Math.min(1f, q / 0.03f + 0.55f) * (float) Math.pow(1f - q, 1.35f);
        for (int i = 1; i < COLOUR_STOPS.length; i++) {
            float[] a = COLOUR_STOPS[i - 1], b = COLOUR_STOPS[i];
            if (q <= b[0] || i == COLOUR_STOPS.length - 1) {
                float t = Math.max(0f, Math.min(1f, (q - a[0]) / (b[0] - a[0])));
                setColor((a[1] + (b[1] - a[1]) * t) / 255f, (a[2] + (b[2] - a[2]) * t) / 255f, (a[3] + (b[3] - a[3]) * t) / 255f);
                break;
            }
        }
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
            return new KilnSmokeParticle(level, x, y, z, xd, yd, zd, sprites);
        }
    }
}
