package fr.thegostsniperfr.arffornia.client.sound;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The sounds of the formed machines around the player, played by the client from the state the server already sends. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MachineSounds {
    /** A little further than the sounds carry, which {@code sounds.json} sets to 16 blocks. */
    private static final double HEARD_WITHIN = 24;
    private static final int LOOK_EVERY = 20, CHUNKS_AROUND = 2, RETRY_TICKS = 20;
    private static final int QUIET_AT_LEAST = 400, QUIET_AT_MOST = 900;

    /** However many machines work in one room, this many are heard, the nearest ones, and together about as loud as one. */
    static final int MOST_AT_WORK = 3;

    /** @param fadeIn ticks the loop takes to rise under the end of the start sound */
    private record Kind(ArfSound idle, ArfSound start, ArfSound working, ArfSound stop, MachineCycle.Lengths lengths, int fadeIn) {
    }

    private static final Kind SMELTER = new Kind(ArfSound.SMELTER_IDLE, ArfSound.SMELTER_START, ArfSound.SMELTER_WORKING, ArfSound.SMELTER_STOP,
            new MachineCycle.Lengths(24, 70, 140), 36);
    /** Its start clip already makes the strokes of the working one, so the loop begins with it. */
    private static final Kind ASSEMBLER = new Kind(ArfSound.ASSEMBLER_IDLE, ArfSound.ASSEMBLER_START, ArfSound.ASSEMBLER_WORKING, ArfSound.ASSEMBLER_STOP,
            new MachineCycle.Lengths(0, 60, 120), 50);

    private static final Map<MultiblockMachineBlockEntity, Voice> voices = new HashMap<>();

    private MachineSounds() {
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            voices.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (level.getGameTime() % LOOK_EVERY == 0) {
            lookAround(level, mc.player.position());
        }
        voices.entrySet().removeIf(entry -> !isHeard(entry.getKey()));
        choose(mc.player.position());
        voices.values().forEach(voice -> voice.tick(level));
    }

    private static void choose(Vec3 listener) {
        List<Voice> working = voices.values().stream().filter(voice -> voice.machine.working()).toList();
        List<Voice> resting = voices.values().stream().filter(voice -> !voice.machine.working() && !voice.machine.blocked()).toList();
        Set<Voice> heard = NearestFew.of(working, voice -> voice.distance(listener), voice -> voice.isHeardWorking, MOST_AT_WORK);
        Set<Voice> atRest = NearestFew.of(resting, voice -> voice.distance(listener), voice -> voice.isHeardResting, 1);
        float share = share(heard.size());
        voices.values().forEach(voice -> {
            voice.wasHeardWorking = voice.isHeardWorking;
            voice.isHeardWorking = heard.contains(voice);
            voice.isHeardResting = atRest.contains(voice);
            voice.share = share;
        });
    }

    /** How loud each of a few machines is, so that all of them carry the power of one. */
    static float share(int machines) {
        return (float) (1 / Math.sqrt(Math.max(1, machines)));
    }

    private static void lookAround(ClientLevel level, Vec3 around) {
        int x = SectionPos.posToSectionCoord(around.x), z = SectionPos.posToSectionCoord(around.z);
        for (int dx = -CHUNKS_AROUND; dx <= CHUNKS_AROUND; dx++) {
            for (int dz = -CHUNKS_AROUND; dz <= CHUNKS_AROUND; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x + dx, z + dz);
                if (chunk == null) {
                    continue;
                }
                chunk.getBlockEntities().values().forEach(entity -> {
                    if (entity instanceof MultiblockMachineBlockEntity machine && kindOf(machine) != null && isHeard(machine)) {
                        voices.computeIfAbsent(machine, found -> new Voice(found, kindOf(found)));
                    }
                });
            }
        }
    }

    @Nullable
    private static Kind kindOf(MultiblockMachineBlockEntity machine) {
        BlockState state = machine.getBlockState();
        return state.is(ModBlocks.SMELTER.get()) ? SMELTER : state.is(ModBlocks.ASSEMBLER.get()) ? ASSEMBLER : null;
    }

    private static boolean isHeard(MultiblockMachineBlockEntity machine) {
        Minecraft mc = Minecraft.getInstance();
        return !machine.isRemoved() && machine.getLevel() == mc.level && mc.player != null && !machine.parts().isEmpty()
                && machine.bounds().getCenter().closerThan(mc.player.position(), HEARD_WITHIN);
    }

    private static final class Voice {
        private final MultiblockMachineBlockEntity machine;
        private final Kind kind;
        private final MachineCycle cycle;
        private boolean isHeardWorking;
        private boolean wasHeardWorking;
        private boolean isHeardResting;
        private float share = 1;
        @Nullable
        private MachineSound loop;
        private long askedAt;

        Voice(MultiblockMachineBlockEntity machine, Kind kind) {
            this.machine = machine;
            this.kind = kind;
            cycle = new MachineCycle(kind.lengths(), () -> machine.getLevel().getRandom().nextIntBetweenInclusive(QUIET_AT_LEAST, QUIET_AT_MOST));
        }

        double distance(Vec3 listener) {
            return machine.bounds().getCenter().distanceTo(listener);
        }

        void tick(ClientLevel level) {
            MachineCycle.Moment moment = cycle.tick(machine.working());
            if (moment == MachineCycle.Moment.REST && isHeardResting) {
                play(new MachineSound(kind.idle(), false, 10, kind.lengths().rest() - 10, () -> isHeardResting ? 1 : 0));
            } else if (moment == MachineCycle.Moment.START && isHeardWorking) {
                play(new MachineSound(kind.start(), false, 1, Integer.MAX_VALUE, () -> isHeardWorking ? share : 0));
            } else if (moment == MachineCycle.Moment.STOP && wasHeardWorking) {
                float loudness = share;
                play(new MachineSound(kind.stop(), false, 1, Integer.MAX_VALUE, () -> machine.working() ? 0 : loudness));
            }
            if (cycle.isLooping() && isHeardWorking) {
                keepLooping(level.getGameTime());
            }
        }

        private void keepLooping(long tick) {
            if (loop != null && (!loop.isStopped() && tick - askedAt < RETRY_TICKS || Minecraft.getInstance().getSoundManager().isActive(loop))) {
                return;
            }
            loop = new MachineSound(kind.working(), true, kind.fadeIn(), Integer.MAX_VALUE, () -> isHeardWorking ? share * cycle.loudness() : 0);
            askedAt = tick;
            play(loop);
        }

        private static void play(MachineSound sound) {
            Minecraft.getInstance().getSoundManager().play(sound);
        }

        private final class MachineSound extends FadingSound {
            private final Loudness loudness;
            private int ticksLeft;

            MachineSound(ArfSound sound, boolean looping, int fadeIn, int ticks, Loudness loudness) {
                super(ModSounds.get(sound), looping, fadeIn);
                this.loudness = loudness;
                ticksLeft = ticks;
                moveTo(position());
                if (fadeIn <= 1) {
                    volume = loudness.now();
                }
            }

            @Override
            protected float wantedVolume() {
                return ticksLeft-- > 0 && isHeard(machine) ? loudness.now() : 0;
            }

            @Override
            protected Vec3 position() {
                return machine.bounds().getCenter();
            }
        }
    }

    private interface Loudness {
        float now();
    }
}
