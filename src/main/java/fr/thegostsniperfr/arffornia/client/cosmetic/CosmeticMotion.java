package fr.thegostsniperfr.arffornia.client.cosmetic;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

import java.util.function.DoubleSupplier;

/** Where one wearer's cosmetic is in its animations: {@code idle}, or {@code walk} while it moves. */
final class CosmeticMotion implements GeoAnimatable {
    /** The speed the walk was made for, in blocks per second. */
    private static final double WALK_SPEED = 1;
    /** Past this the short legs flicker instead of running. */
    private static final double FASTEST_WALK = 2.5;
    private static final int BLEND_TICKS = 3;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final RawAnimation idle, walk;
    private final DoubleSupplier speed;

    /** @param speed in blocks per second */
    CosmeticMotion(ResourceLocation key, DoubleSupplier speed) {
        String name = "animation." + key.getPath().substring(key.getPath().indexOf('/') + 1);
        idle = RawAnimation.begin().thenLoop(name + ".idle");
        walk = RawAnimation.begin().thenLoop(name + ".walk");
        this.speed = speed;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "motion", BLEND_TICKS, state -> state.setAndContinue(isWalking() ? walk : idle))
                .setAnimationSpeedHandler(motion -> motion.isWalking() ? Math.min(FASTEST_WALK, motion.speed.getAsDouble() / WALK_SPEED) : 1));
    }

    private boolean isWalking() {
        return speed.getAsDouble() > 0.2;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object object) {
        return RenderUtil.getCurrentTick();
    }
}
