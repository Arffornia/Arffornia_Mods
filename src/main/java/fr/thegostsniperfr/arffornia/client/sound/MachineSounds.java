package fr.thegostsniperfr.arffornia.client.sound;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** The sounds of the formed machines around the player, played by the client from the state the server already sends. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MachineSounds {
    /** A little further than the sounds carry, which {@code sounds.json} sets to 16 blocks. */
    private static final double HEARD_WITHIN = 24;
    private static final int LOOK_EVERY = 20, CHUNKS_AROUND = 2, RETRY_TICKS = 20;
    private static final int QUIET_AT_LEAST = 400, QUIET_AT_MOST = 900;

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
        voices.values().forEach(voice -> voice.tick(level));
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
        @Nullable
        private MachineSound loop;
        private long askedAt;

        Voice(MultiblockMachineBlockEntity machine, Kind kind) {
            this.machine = machine;
            this.kind = kind;
            cycle = new MachineCycle(kind.lengths(), () -> machine.getLevel().getRandom().nextIntBetweenInclusive(QUIET_AT_LEAST, QUIET_AT_MOST));
        }

        void tick(ClientLevel level) {
            MachineCycle.Moment moment = cycle.tick(machine.working());
            if (moment == MachineCycle.Moment.REST) {
                Minecraft.getInstance().getSoundManager().play(new MachineSound(machine, kind.idle(), false, 10, kind.lengths().rest() - 10));
            } else if (moment != null) {
                Vec3 at = machine.bounds().getCenter();
                SoundEvent sound = ModSounds.get(moment == MachineCycle.Moment.START ? kind.start() : kind.stop());
                level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1, 1, false);
            }
            if (cycle.isLooping()) {
                keepLooping(level.getGameTime());
            }
        }

        private void keepLooping(long tick) {
            if (loop != null && (!loop.isStopped() && tick - askedAt < RETRY_TICKS || Minecraft.getInstance().getSoundManager().isActive(loop))) {
                return;
            }
            loop = new MachineSound(machine, kind.working(), true, kind.fadeIn(), Integer.MAX_VALUE);
            askedAt = tick;
            Minecraft.getInstance().getSoundManager().play(loop);
        }
    }

    /** The loop is heard only while the machine works, the sound of rest only while it does not. */
    private static final class MachineSound extends FadingSound {
        private final MultiblockMachineBlockEntity machine;
        private int ticksLeft;

        MachineSound(MultiblockMachineBlockEntity machine, ArfSound sound, boolean working, int fadeIn, int ticks) {
            super(ModSounds.get(sound), working, fadeIn);
            this.machine = machine;
            ticksLeft = ticks;
            moveTo(position());
        }

        @Override
        protected float wantedVolume() {
            return ticksLeft-- > 0 && isHeard(machine) && machine.working() == looping ? 1 : 0;
        }

        @Override
        protected Vec3 position() {
            return machine.bounds().getCenter();
        }
    }
}
