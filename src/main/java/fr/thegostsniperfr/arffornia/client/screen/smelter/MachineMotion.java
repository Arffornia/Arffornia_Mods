package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

/**
 * How much the open-machine screens move: the client config, the full opening only on the first open of a session, and
 * the fall back to a still picture when frames get slow.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MachineMotion {
    private static final float SLOW_FRAME_MS = 50;
    private static final float SLOW_SECONDS = 3;
    private static final float STALL_MS = 250;

    /** Set by the scene harness to shoot one opening length; null in play. */
    @Nullable
    public static Float forcedOpeningSeconds;
    private static boolean openedThisSession;
    private static boolean tripped;
    private static float frameMs = 16;
    private static float slowFor;

    private MachineMotion() {
    }

    public static ClientConfig.MachineMotion level() {
        return tripped ? ClientConfig.MachineMotion.STATIC : ClientConfig.MACHINE_MOTION.get();
    }

    /** The opening length for a screen opening now; the next one in this session gets the shorter length. */
    public static float takeOpeningSeconds() {
        if (forcedOpeningSeconds != null) {
            return forcedOpeningSeconds;
        }
        double seconds = openedThisSession ? ClientConfig.MACHINE_REOPENING_SECONDS.get() : ClientConfig.MACHINE_OPENING_SECONDS.get();
        openedThisSession = true;
        return level() == ClientConfig.MachineMotion.FULL ? (float) seconds : 0;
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
        openedThisSession = false;
        tripped = false;
        slowFor = 0;
    }
}
