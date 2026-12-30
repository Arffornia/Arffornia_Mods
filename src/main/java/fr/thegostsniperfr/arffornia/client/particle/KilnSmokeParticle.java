package fr.thegostsniperfr.arffornia.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * The website hero's chimney smoke in game: a puff leaves the mouth dark and as wide as the opening, rises fast
 * then slows as it cools, and grows and greys out before it fades (tools/scenes/website-hero/factory.js in Assets).
 */
public class KilnSmokeParticle extends TextureSheetParticle {
    private static final float[][] KILN_COLOURS = {
            {0f, 58, 53, 57}, {0.12f, 78, 72, 78}, {0.4f, 116, 110, 118}, {1f, 172, 167, 176}};
    private static final float[][] SMELTER_COLOURS = {
            {0f, 112, 104, 101}, {0.15f, 134, 126, 122}, {0.45f, 168, 160, 156}, {1f, 206, 200, 196}};
    /** A puff this close to the eye, past its own size, is not drawn, and is whole a little farther: nobody loses sight in the smoke. */
    private static final float HIDDEN_BLOCKS = 1f;
    private static final float WHOLE_BLOCKS = 3f;
    private static final double FARTHEST_BLOCKS = 96;

    /**
     * How a chimney smokes, sizes in blocks and times in ticks.
     *
     * @param mouth    half the width of a puff as it leaves
     * @param spread   what a puff may be wider than another as it leaves
     * @param growth   what it gains by its end
     * @param wind     how fast it is carried east, more each tick
     * @param colours  the share of its life gone, then red, green and blue
     * @param isRagged whether each puff keeps one drawing of its own instead of passing through all of them
     */
    record Column(float mouth, float spread, float growth, int life, float friction, float wind, float opacity, float[][] colours, boolean isRagged) {
        static final Column KILN = new Column(0.18f, 0.05f, 0.5f, 60, 0.97f, 0f, 0.95f, KILN_COLOURS, false);
        static final Column SMELTER = new Column(0.24f, 0.16f, 1.1f, 110, 0.988f, 0.0003f, 0.5f, SMELTER_COLOURS, true);

        /** How far a puff that leaves at {@code speed} has risen when it fades. */
        double height(double speed) {
            return speed * (1 - Math.pow(friction, life)) / (1 - friction);
        }
    }

    private final SpriteSet sprites;
    private final Column column;
    private final float mouthSize;

    protected KilnSmokeParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites, Column column) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.column = column;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = column.life() + random.nextInt(20);
        this.friction = column.friction();
        this.gravity = 0f;
        this.hasPhysics = false;
        this.mouthSize = column.mouth() + random.nextFloat() * column.spread();
        if (column.isRagged()) {
            pickSprite(sprites);
        }
        age(0f);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            xd += column.wind() + (random.nextFloat() - 0.5f) * 0.002f;
            zd += (random.nextFloat() - 0.5f) * 0.002f;
            age((float) age / lifetime);
        }
    }

    private void age(float q) {
        quadSize = mouthSize + column.growth() * (float) Math.pow(q, 0.8);
        alpha = column.opacity() * Math.min(1f, q / 0.03f + 0.55f) * (float) Math.pow(1f - q, 1.35f);
        float[][] colours = column.colours();
        for (int i = 1; i < colours.length; i++) {
            float[] a = colours[i - 1], b = colours[i];
            if (q <= b[0] || i == colours.length - 1) {
                float t = Math.max(0f, Math.min(1f, (q - a[0]) / (b[0] - a[0])));
                setColor((a[1] + (b[1] - a[1]) * t) / 255f, (a[2] + (b[2] - a[2]) * t) / 255f, (a[3] + (b[3] - a[3]) * t) / 255f);
                break;
            }
        }
        if (!column.isRagged()) {
            setSpriteFromAge(sprites);
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float whole = alpha;
        alpha *= nearFade((float) camera.getPosition().distanceTo(getPos()) - quadSize);
        if (alpha > 0) {
            super.render(buffer, camera, partialTick);
        }
        alpha = whole;
    }

    static float nearFade(float blocks) {
        return Mth.clamp((blocks - HIDDEN_BLOCKS) / (WHOLE_BLOCKS - HIDDEN_BLOCKS), 0, 1);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final Column column;

        private Provider(SpriteSet sprites, Column column) {
            this.sprites = sprites;
            this.column = column;
        }

        public static Provider kiln(SpriteSet sprites) {
            return new Provider(sprites, Column.KILN);
        }

        public static Provider smelter(SpriteSet sprites) {
            return new Provider(sprites, Column.SMELTER);
        }

        /** The smoke is sent past the 32 blocks of vanilla, which also skips the player's Particles setting: both are held here. */
        static boolean isShown(ParticleStatus setting, double blocksSquared, boolean coin) {
            return blocksSquared < FARTHEST_BLOCKS * FARTHEST_BLOCKS && (setting == ParticleStatus.ALL || setting == ParticleStatus.DECREASED && coin);
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
            Minecraft mc = Minecraft.getInstance();
            if (column == Column.SMELTER && !isShown(mc.options.particles().get(), mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z), level.random.nextBoolean())) {
                return null;
            }
            return new KilnSmokeParticle(level, x, y, z, xd, yd, zd, sprites, column);
        }
    }
}
