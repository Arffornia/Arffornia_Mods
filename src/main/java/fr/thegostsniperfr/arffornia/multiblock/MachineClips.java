package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.keyframe.event.ParticleKeyframeEvent;

/**
 * The clips of a machine model and which one its state calls for. The mechanism goes {@code start}, {@code working} for
 * as long as the machine works, {@code stop}, {@code idle}; it ends the cycle it is in, so no part jumps. A machine
 * stopped by its full output ends with {@code jam} and stays in {@code blocked} instead. The fire has a controller of its
 * own ({@code light}, {@code fire}, {@code die}, {@code cold}): it burns while there is fuel, working or not.
 */
final class MachineClips {
    private static final Animation.LoopType WHILE_WORKING = (animatable, controller, animation) ->
            animatable instanceof MultiblockMachineBlockEntity machine && machine.working();
    private static final int STEAM_PUFFS = 6;
    /** Ticks into the loop at which its pose is still the first one, where {@code stop} begins. */
    private static final int LOOP_JUST_BEGUN = 8;

    private final String prefix;
    private final String working;
    private final String stop;
    private final String idle;
    private final RawAnimation run;
    private final RawAnimation resumed;
    private final RawAnimation wind;
    private final RawAnimation rest;
    private final RawAnimation jam;
    private final RawAnimation stuck;
    private final RawAnimation ignite;
    private final RawAnimation burn;
    private final RawAnimation goOut;
    private final RawAnimation cold;

    private final boolean jams;
    private boolean looping;
    private long loopingSince;

    MachineClips(String model, boolean jams) {
        this.jams = jams;
        prefix = "animation." + model + ".";
        working = prefix + "working";
        stop = prefix + "stop";
        idle = prefix + "idle";
        run = then(RawAnimation.begin().thenPlay(prefix + "start"));
        resumed = then(RawAnimation.begin());
        wind = RawAnimation.begin().thenPlay(stop).thenLoop(idle);
        rest = RawAnimation.begin().thenLoop(idle);
        jam = RawAnimation.begin().thenPlay(prefix + "jam").thenLoop(prefix + "blocked");
        stuck = RawAnimation.begin().thenLoop(prefix + "blocked");
        ignite = RawAnimation.begin().thenPlay(prefix + "light").thenLoop(prefix + "fire");
        burn = RawAnimation.begin().thenLoop(prefix + "fire");
        goOut = RawAnimation.begin().thenPlay(prefix + "die").thenLoop(prefix + "cold");
        cold = RawAnimation.begin().thenLoop(prefix + "cold");
    }

    private RawAnimation then(RawAnimation before) {
        return before.then(working, WHILE_WORKING).thenPlay(stop).thenLoop(idle);
    }

    /** The mechanism's controller, then the fire's: the last one wins on the bones both move. */
    static AnimationController<?>[] controllers(MultiblockMachineBlockEntity machine, String model) {
        MachineClips clips = new MachineClips(model, machine.hasBlockedClips());
        return new AnimationController<?>[]{
                new AnimationController<>(machine, "work", 0, clips::work).setParticleKeyframeHandler(MachineClips::steam),
                new AnimationController<>(machine, "fire", 0, clips::fire)};
    }

    private PlayState work(AnimationState<MultiblockMachineBlockEntity> state) {
        MultiblockMachineBlockEntity machine = state.getAnimatable();
        AnimationController<?> controller = state.getController();
        Animation playing = controller.getCurrentAnimation() == null ? null : controller.getCurrentAnimation().animation();
        String clip = playing == null ? null : playing.name();
        boolean loopJustBegun = machine.loopIsOneCraft() && loopJustBegun(machine, playing);
        return state.setAndContinue(next(controller.getCurrentRawAnimation(), clip, machine.working(), jams && machine.blocked(), loopJustBegun));
    }

    private boolean loopJustBegun(MultiblockMachineBlockEntity machine, @Nullable Animation playing) {
        boolean wasLooping = looping;
        looping = playing != null && playing.name().equals(working);
        if (!looping || machine.getLevel() == null) {
            return false;
        }
        long now = machine.getLevel().getGameTime();
        if (!wasLooping) {
            loopingSince = now;
        }
        return (now - loopingSince) % Math.max(1, Math.round(playing.length())) < LOOP_JUST_BEGUN;
    }

    RawAnimation next(@Nullable RawAnimation now, @Nullable String clip, boolean isWorking, boolean blocked, boolean loopJustBegun) {
        // a machine first seen at work, as when its chunk loads, does not start again
        if (now == null || clip == null) {
            return now != null ? now : isWorking ? resumed : blocked ? stuck : rest;
        }
        boolean running = now.equals(run) || now.equals(resumed) || now.equals(wind);
        if (isWorking) {
            // back at work during `stop`: GeckoLib ignores an animation equal to the one that ends, so it rests first
            return !running ? run : clip.equals(idle) ? rest : now;
        }
        if (running && loopJustBegun && clip.equals(working)) {
            return wind;
        }
        if (running && !clip.equals(idle)) {
            return blocked && clip.equals(stop) ? jam : now;
        }
        if (blocked) {
            return now.equals(jam) ? now : stuck;
        }
        return rest;
    }

    private PlayState fire(AnimationState<MultiblockMachineBlockEntity> state) {
        RawAnimation now = state.getController().getCurrentRawAnimation();
        if (state.getAnimatable().hot()) {
            return state.setAndContinue(now == null || now.equals(burn) ? burn : ignite);
        }
        return state.setAndContinue(now == null || now.equals(cold) ? cold : goOut);
    }

    /** A puff of steam at the moment of the clip the model gives it; its locator is a point of the model. */
    private static void steam(ParticleKeyframeEvent<MultiblockMachineBlockEntity> event) {
        MultiblockMachineBlockEntity machine = event.getAnimatable();
        Level level = machine.getLevel();
        if (level == null) {
            return;
        }
        String[] at = event.getKeyframeData().getLocator().split(" ");
        Vec3 vent = machine.modelPoint(Double.parseDouble(at[0]), Double.parseDouble(at[1]), Double.parseDouble(at[2]));
        RandomSource random = level.getRandom();
        for (int puff = 0; puff < STEAM_PUFFS; puff++) {
            level.addParticle(ParticleTypes.POOF, vent.x + random.nextGaussian() * 0.05, vent.y, vent.z + random.nextGaussian() * 0.05,
                    random.nextGaussian() * 0.01, 0.03 + random.nextDouble() * 0.03, random.nextGaussian() * 0.01);
        }
    }
}
