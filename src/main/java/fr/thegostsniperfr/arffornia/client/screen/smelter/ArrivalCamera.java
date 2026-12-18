package fr.thegostsniperfr.arffornia.client.screen.smelter;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The camera of the arrival: from the player's own view of the block in the world to the screen's framing of the model.
 * <p>
 * Both ends are cameras looking at the model. The start is the world camera (its turn, its place, its lens). The end is
 * the screen's orthographic view, taken as a perspective camera with a lens of {@value #END_FOV_DEGREES} degrees from
 * far away, which differs from it by well under a GUI pixel. In between, the camera turns from one orientation to the
 * other (slerp), the point it frames slides from the one on the world camera's axis to the model's middle, its image of
 * that point slides from the middle of the window to the middle of the screen's view, and the lens and the size of the
 * model there change in log space, so the world's wide lens flattens into the screen's view as the camera backs away.
 * <p>
 * Model space is GeckoLib's bone space in blocks (the origin under the model's middle, y up, the front towards +z). View
 * space looks down -z with y up. {@link #model} takes model space to view space; {@link #lens} takes view space to
 * homogeneous GUI pixels (y down, z the GUI depth), to be put in front of the GUI's own projection.
 */
public final class ArrivalCamera {
    static final float END_FOV_DEGREES = 1;
    /** The GUI depth the model's middle is drawn at, as in the screen's still view. */
    static final float DEPTH = 250;
    private static final float END_TAN = (float) Math.tan(Math.toRadians(END_FOV_DEGREES) / 2);
    /** Normals are drawn as the GUI draws them: its y-down scale (s, -s, s) flips the normal matrix's y. */
    private static final Matrix3f GUI_NORMAL_FLIP = new Matrix3f().scaling(1, -1, 1);

    private final Quaternionf startTurn;
    private final Quaternionf endTurn;
    private final Vector3f startPivot;
    private final Vector3f endPivot;
    private final float startCx, startCy, endCx, endCy;
    private final float startScale, endScale;
    private final float startFocal, endFocal;

    final Matrix4f model = new Matrix4f();
    final Matrix4f lens = new Matrix4f();
    final Matrix3f normal = new Matrix3f();
    final Quaternionf turn = new Quaternionf();
    /** GUI px per block at the framed point, this frame. */
    float scale;

    /**
     * @param worldTurn   model space to world camera view space (the camera's inverse rotation times the block's turn)
     * @param worldOrigin the model origin in the world camera's view space, in blocks
     * @param worldFocal  the world lens: GUI px per unit of x/depth (half the screen height times the projection's m11)
     * @param screenW     the screen in GUI px; the world camera's image is centred on it
     * @param guiTurn     model space to the screen's view space
     * @param guiPivot    the model point the screen centres, in model space
     * @param guiScale    GUI px per block in the screen's view
     * @param guiCx       where the screen draws {@code guiPivot}, in GUI px
     */
    ArrivalCamera(Quaternionfc worldTurn, Vector3fc worldOrigin, float worldFocal, float screenW, float screenH,
                  Quaternionfc guiTurn, Vector3fc guiPivot, float guiScale, float guiCx, float guiCy) {
        startTurn = new Quaternionf(worldTurn);
        endTurn = new Quaternionf(guiTurn);
        endPivot = new Vector3f(guiPivot);
        // the world camera frames the point on its axis at the depth of the model's middle
        Vector3f middle = startTurn.transform(new Vector3f(guiPivot)).add(worldOrigin);
        float depth = Math.max(0.3F, -middle.z);
        startPivot = startTurn.transformInverse(new Vector3f(0, 0, -depth).sub(worldOrigin));
        startCx = screenW / 2;
        startCy = screenH / 2;
        endCx = guiCx;
        endCy = guiCy;
        startFocal = worldFocal;
        endFocal = screenH / 2 / END_TAN;
        startScale = worldFocal / depth;
        endScale = guiScale;
        at(0);
    }

    /** Sets the matrices for the share {@code k} of the way travelled (0 the world view, 1 the screen's). */
    ArrivalCamera at(float k) {
        startTurn.slerp(endTurn, k, turn);
        Vector3f pivot = new Vector3f(startPivot).lerp(endPivot, k);
        float cx = startCx + (endCx - startCx) * k;
        float cy = startCy + (endCy - startCy) * k;
        scale = logLerp(startScale, endScale, k);
        float focal = logLerp(startFocal, endFocal, k);
        float distance = focal / scale;
        model.translation(0, 0, -distance).rotate(turn).translate(-pivot.x, -pivot.y, -pivot.z);
        GUI_NORMAL_FLIP.mul(new Matrix3f().set(turn), normal);
        // depth: the GUI depth DEPTH at the framed point, growing by `scale` per block towards the camera, as the
        // screen's own view does; z/w = -a/vz - b
        float a = scale * distance * distance;
        float b = scale * distance - DEPTH;
        lens.set(focal, 0, 0, 0,
                0, -focal, 0, 0,
                -cx, -cy, b, -1,
                0, 0, a, 0);
        return this;
    }

    /** Where a model point lands on the screen this frame, in GUI px (x, y) and GUI depth (z). */
    Vector3f project(Vector3fc point, Vector3f out) {
        return lens.transformProject(model.transformPosition(point, out));
    }

    /** A world light direction (as the world shades the block) in the normal space this frame draws with. */
    Vector3f light(Vector3fc worldLight, Quaternionfc blockTurn, Vector3f out) {
        blockTurn.transformInverse(worldLight, out);
        return normal.transform(out);
    }

    private static float logLerp(float from, float to, float k) {
        return (float) Math.exp(Math.log(from) + (Math.log(to) - Math.log(from)) * k);
    }
}
