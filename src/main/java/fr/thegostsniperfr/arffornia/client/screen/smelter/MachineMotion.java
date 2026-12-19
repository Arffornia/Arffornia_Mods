package fr.thegostsniperfr.arffornia.client.screen.smelter;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;


/**
 * How much the open-machine screens move: the client config, the arrival played on each open, and the fall back to a still
 * picture when frames get slow.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MachineMotion {
    private static final float SLOW_FRAME_MS = 50;
    private static final float SLOW_SECONDS = 3;
    private static final float STALL_MS = 250;

    /** Set by the scene and lint harnesses: whether the arrival plays; null in play. */
    @Nullable
    public static Boolean forcedArrival;
    /** The last world frame's lens, half its height in px per unit of x/depth (the projection's m11): the arrival starts with it. */
    private static float worldLens = Float.NaN;
    private static boolean tripped;
    private static float frameMs = 16;
    private static float slowFor;

    private MachineMotion() {
    }

    public static ClientConfig.MachineMotion level() {
        return tripped ? ClientConfig.MachineMotion.STATIC : ClientConfig.MACHINE_MOTION.get();
    }

    /** Whether a screen opening now plays its arrival: not when the motion setting or a slow client rules it out. */
    public static boolean arrival() {
        if (forcedArrival != null) {
            return forcedArrival;
        }
        return level() == ClientConfig.MachineMotion.FULL;
    }

    /** The m11 of the last world frame's projection (bobbing included), NaN before the first world frame. */
    static float worldLens() {
        return worldLens;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            worldLens = event.getProjectionMatrix().m11();
        }
    }

    /** The arrival flies a copy of the machine out of the clicked block: the world's selection box would cut across it. */
    @SubscribeEvent
    public static void onBlockHighlight(RenderHighlightEvent.Block event) {
        if (Minecraft.getInstance().screen instanceof SmelterScreen) {
            event.setCanceled(true);
        }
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
