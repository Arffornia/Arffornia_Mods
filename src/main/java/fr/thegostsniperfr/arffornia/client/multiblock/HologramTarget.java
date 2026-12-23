package fr.thegostsniperfr.arffornia.client.multiblock;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Which one of several unformed controllers shows its hologram: only one at a time, so structures side by side never
 * mix their ghosts. A glance at a neighbour while building does not steal it.
 */
final class HologramTarget {
    static final int SWITCH_TICKS = 20;
    static final int CLICK_TICKS = 600;
    static final int LINGER_TICKS = 240;

    @Nullable
    private BlockPos active;
    @Nullable
    private BlockPos candidate;
    private long candidateSince;
    private long shownUntil = Long.MIN_VALUE;

    /**
     * @param controller   the unformed controller under the crosshair, or null
     * @param isActiveNear whether the active structure is close enough to be the one the player builds
     */
    void look(@Nullable BlockPos controller, boolean isActiveNear, long now) {
        if (controller == null || controller.equals(active)) {
            candidate = null;
        } else if (active == null || !isActiveNear) {
            activate(controller);
        } else if (!controller.equals(candidate)) {
            candidate = controller.immutable();
            candidateSince = now;
        } else if (now - candidateSince >= SWITCH_TICKS) {
            activate(controller);
        }
    }

    /** A right-click shows the hologram at once, and for a while without any tool in hand. */
    void click(BlockPos controller, long now) {
        activate(controller);
        shownUntil = now + CLICK_TICKS;
    }

    /** The Wrench or a block of the plan is in hand; the hologram outlasts it, the time to fetch another block. */
    void hold(long now) {
        shownUntil = Math.max(shownUntil, now + LINGER_TICKS);
    }

    private void activate(BlockPos controller) {
        active = controller.immutable();
        candidate = null;
    }

    void clear() {
        active = null;
        candidate = null;
        shownUntil = Long.MIN_VALUE;
    }

    @Nullable
    BlockPos active() {
        return active;
    }

    boolean isShown(long now) {
        return now < shownUntil;
    }
}
