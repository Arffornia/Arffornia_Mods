package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * How much the open-machine screens move: the client config, the arrival played on each open, and the fall back to a still
 * picture when frames get slow.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MachineMotion {
    private static final float SLOW_FRAME_MS = 50;
    private static final float SLOW_SECONDS = 3;
    private static final float STALL_MS = 250;

    /** Set by the scene and lint harnesses: the arrival to shoot, or empty for none; null in play. */
    @Nullable
    public static Optional<ClientConfig.MachineEntry> forcedEntry;
    private static boolean tripped;
    private static float frameMs = 16;
    private static float slowFor;

    private MachineMotion() {
    }

    public static ClientConfig.MachineMotion level() {
        return tripped ? ClientConfig.MachineMotion.STATIC : ClientConfig.MACHINE_MOTION.get();
    }

    /** The arrival a screen opening now plays, or empty when the motion setting or a slow client rules it out. */
    public static Optional<ClientConfig.MachineEntry> entry() {
        if (forcedEntry != null) {
            return forcedEntry;
        }
        return level() == ClientConfig.MachineMotion.FULL ? Optional.of(ClientConfig.MACHINE_ENTRY.get()) : Optional.empty();
    }

    /** The next arrival in the config, saved, for the in-screen key that compares them. */
    public static ClientConfig.MachineEntry cycleEntry() {
        ClientConfig.MachineEntry[] all = ClientConfig.MachineEntry.values();
        ClientConfig.MachineEntry next = all[(ClientConfig.MACHINE_ENTRY.get().ordinal() + 1) % all.length];
        ClientConfig.MACHINE_ENTRY.set(next);
        ClientConfig.MACHINE_ENTRY.save();
        return next;
    }

    /** Feeds one frame time; after {@value #SLOW_SECONDS} s of frames over {@value #SLOW_FRAME_MS} ms the screens go still. */
    public static void frame(float realMs) {
        // a frame counts for at most 250 ms, so one long pause (a reload, a GC) cannot lift the average for long,
        // while a client steadily under 4 FPS still trips it
        float counted = Math.min(realMs, STALL_MS);
        frameMs += (counted - frameMs) * 0.05F;
        if (tripped || !ClientConfig.MACHINE_AUTO_STATIC.get() || level() == ClientConfig.MachineMotion.STATIC) {
            return;
        }
        slowFor = frameMs > SLOW_FRAME_MS ? slowFor + counted / 1000F : 0;
        if (slowFor > SLOW_SECONDS) {
            tripped = true;
            Arffornia.LOGGER.info("Machine screens switched to a still picture: frames took {} ms on average", Math.round(frameMs));
        }
    }

    public static boolean tripped() {
        return tripped;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        tripped = false;
        slowFor = 0;
    }
}
