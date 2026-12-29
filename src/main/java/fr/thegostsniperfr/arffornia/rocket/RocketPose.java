package fr.thegostsniperfr.arffornia.rocket;

import java.util.Arrays;

/**
 * One moment of the show, reused from frame to frame: for each bone a shift in model pixels, a turn in degrees around
 * x, y and z, whether it is drawn and its height scale, then the signals the lamps, flames and smoke read.
 */
public final class RocketPose {
    public static final int X = 0, Y = 1, Z = 2, TURN_X = 3, TURN_Y = 4, TURN_Z = 5, SHOWN = 6, HEIGHT = 7, STRIDE = 8;

    /** The three flames: the ship's engines, then the right and the left booster's. */
    public static final int SHIP = 0, RIGHT = 1, LEFT = 2;

    public final float[] bones = new float[RocketBone.ALL.length * STRIDE];
    public final float[] flames = new float[3];
    public boolean singleEngine;
    public float heat;
    public float flood;
    public float vent;
    public float armLight;
    public float guide;
    public float work;
    public boolean ready;
    /** Lamps lit on the trench front (countdown) and up the tower (the wait), out of ten. */
    public int countdown;
    public int tower;

    void reset() {
        Arrays.fill(bones, 0);
        for (int i = 0; i < bones.length; i += STRIDE) {
            bones[i + SHOWN] = 1;
            bones[i + HEIGHT] = 1;
        }
        Arrays.fill(flames, 0);
        singleEngine = false;
        heat = flood = vent = armLight = guide = work = 0;
        ready = false;
        countdown = tower = 10;
    }

    public float get(RocketBone bone, int channel) {
        return bones[bone.ordinal() * STRIDE + channel];
    }

    void move(RocketBone bone, double x, double y, double z) {
        int i = bone.ordinal() * STRIDE;
        bones[i] = (float) x;
        bones[i + 1] = (float) y;
        bones[i + 2] = (float) z;
    }

    void turn(RocketBone bone, double x, double y, double z) {
        int i = bone.ordinal() * STRIDE + TURN_X;
        bones[i] = (float) x;
        bones[i + 1] = (float) y;
        bones[i + 2] = (float) z;
    }

    void show(RocketBone bone, boolean shown) {
        bones[bone.ordinal() * STRIDE + SHOWN] = shown ? 1 : 0;
    }

    public void hide(RocketBone bone) {
        show(bone, false);
    }

    void height(RocketBone bone, double scale) {
        bones[bone.ordinal() * STRIDE + HEIGHT] = (float) scale;
        if (scale < 0.01) {
            show(bone, false);
        }
    }
}
