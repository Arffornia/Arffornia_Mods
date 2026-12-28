package fr.thegostsniperfr.arffornia.client.multiblock;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** How often a formed machine is worked out again, by its distance to the camera, and how far it is drawn. */
public final class MachineDetail {
    /** Every frame, as a machine a player stands beside needs. */
    static final int LIVE = 0;
    private static final double LIVE_DISTANCE = 32;
    private static final int NEAR_TICKS = 2;
    private static final double NEAR_DISTANCE = 64;
    private static final int FAR_TICKS = 20;

    private MachineDetail() {
    }

    /** Ticks between two looks of a machine; {@link #LIVE} for a new one every frame. */
    static int redrawTicks(double distanceSqr) {
        if (distanceSqr <= LIVE_DISTANCE * LIVE_DISTANCE) {
            return LIVE;
        }
        return distanceSqr <= NEAR_DISTANCE * NEAR_DISTANCE ? NEAR_TICKS : FAR_TICKS;
    }

    /** The number of the look due at {@code gameTime}. The seed spreads the machines, so that a field is never redrawn in one frame. */
    static long look(long gameTime, int seed, int ticks) {
        return Math.floorDiv(gameTime + Math.floorMod(seed, ticks), ticks);
    }

    /** As far as the chunks: the parts of a formed machine are invisible blocks, so past its renderer's distance it is a hole in the ground. */
    public static boolean isInView(AABB machine, Vec3 camera) {
        return isInView(machine, camera, Minecraft.getInstance().options.getEffectiveRenderDistance());
    }

    /**
     * Height does not count, as for the chunks. Two chunks more than asked: the game draws chunks a little past its render
     * distance, and a machine reaches out of its own.
     */
    static boolean isInView(AABB machine, Vec3 camera, int renderDistanceChunks) {
        double distance = (renderDistanceChunks + 2) * 16;
        return machine.distanceToSqr(new Vec3(camera.x, machine.minY, camera.z)) < distance * distance;
    }
}
