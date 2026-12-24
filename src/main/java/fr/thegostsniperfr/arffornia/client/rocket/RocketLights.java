package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketSmoke;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Everything that shines, worked out from the pose: the light flames throw on the model and the smoke, the brightness
 * of each lamp class, the flames and the halos. No light block and no screen effect: faces drawn bright, and one
 * additive draw. Reuses its arrays, nothing is allocated per frame.
 */
final class RocketLights {
    static final int HALOS = 24, FLAMES = 5, FLOODS = 12;
    /** Warm white, as sodium lamps are. */
    static final float[] FLOOD_COLOR = {1, 0.75F, 0.46F};
    /** The square of the distance at which a flame's light is halved, in blocks: by day the sun drowns it sooner. */
    private static final float DAY_REACH = 34, NIGHT_REACH = 80;
    /** The floodlights on the ground, before the quay and behind the tower, then those at the corners of the deck. */
    private static final double GROUND_X = 11, GROUND_Y = 2.5, FRONT_Z = 20, BACK_Z = -12, DECK_X = 8, DECK_Y = 21.8, DECK_Z = 4.9, PAIR_X = 3.9;
    /** In model pixels above its lowest floor. */
    private static final double HOLD_MIDDLE = 48;
    private static final int COUNTDOWN = 20, TOWER = 30;
    /** Lamp classes of tools/rocket/bake.py, from 1. */
    enum Lamp { NONE, RED, FL, ARM, CA, LEVER, HOUSE, DOCK, SIGN, GUIDE, STAND, YARD, PLOT, GAUGE, CAP, BAY, GO, WARN, OTHER }

    /** Bells on the ship then the boosters, in model pixels at rest. */
    private static final double[][] BELLS = {{0, 24}, {-21, -12}, {21, -12}, {RocketMotion.BX, 0}, {-RocketMotion.BX, 0}};

    final float[] lights = new float[6 * 4];
    final float[] lamps = new float[40];
    final float[] flames = new float[FLAMES * 3 * 4];
    final float[] halos = new float[HALOS * 2 * 4];
    final float[] glow = new float[3];
    /** Two vectors each: where it stands and its power, which way it shines and how far. */
    final float[] floods = new float[FLOODS * 2 * 4];
    int floodCount;
    float flameReach = DAY_REACH;
    float flameSoftness;
    boolean burning;
    boolean shining;
    private int halo;
    private int haloLimit;
    private final double[] at = new double[3];
    private final double[] under = new double[3];
    private final Vector3f place = new Vector3f();
    private final Vector3f towards = new Vector3f();

    /** {@code model} stands in this frame's pose already: a lamp's halo goes where its part is. */
    void update(RocketModel model, RocketPose pose, RocketMotion.Timing timing, double t, float clock, float night, Vec3 eye, RocketQuality quality) {
        RocketMotion.Grade grade = timing.grade;
        Arrays.fill(lights, 0);
        Arrays.fill(flames, 0);
        Arrays.fill(halos, 0);
        halo = 0;
        haloLimit = quality.halos;
        boolean teal = grade == RocketMotion.Grade.STAGE;
        glow[0] = teal ? 0.27F : 1;
        glow[1] = teal ? 0.7F : 0.63F;
        glow[2] = teal ? 0.64F : 0.31F;
        float flicker = (float) (0.92 + 0.08 * Math.sin(clock * 57) + 0.05 * Math.sin(clock * 31));
        burning = false;
        boolean flight = t >= 0 && t < timing.end;
        for (int i = 0; i < FLAMES; i++) {
            flame(pose, i, flicker);
        }
        for (int i = 0; i < 3; i++) {
            float power = pose.flames[i] * flicker;
            if (power <= 0.01F) {
                continue;
            }
            RocketBone bone = bone(i);
            RocketSmoke.place(pose, bone, i == 0 ? 0 : i == 1 ? RocketMotion.BX : -RocketMotion.BX, RocketMotion.PAD - 40, 0, at);
            light(i, at[0], Math.max(16, at[1] - 2), at[2], power * 3.3F * (grade == RocketMotion.Grade.ORDINARY ? 0.75F : 1));
            double far = eye.distanceTo(new Vec3(at[0], at[1], at[2]));
            halo(at[0], at[1], at[2], (i == 0 ? 17 : 13) * (0.6 + pose.flames[i] * 0.5) + far * 0.035, 0.34F * power * (0.28F + night * 0.4F), glow[0], glow[1], glow[2]);
        }
        float blast = flight ? (float) (RocketMotion.ramp(t, timing.ignition, timing.liftoff) * (1 - RocketMotion.ramp(t, timing.liftoff + 0.7, timing.liftoff + 2.4)))
                * (grade == RocketMotion.Grade.ORDINARY ? 0.6F : teal ? 1.2F : 1) : 0;
        if (blast > 0.01F) {
            for (int s = -1; s <= 1; s += 2) {
                light(s < 0 ? 3 : 4, s * 11, 15, 0, blast * flicker * 3.6F);
                halo(s * 11, 16, 0, 26, 0.4F * blast * flicker * (1 - 0.45F * night), glow[0], glow[1], glow[2]);
            }
        } else if (pose.heat > 0.01F) {
            light(5, 0, 17, 0, pose.heat * 0.9F);
        }
        float open = holdOpen(pose);
        if (open * night > 0.01F && lights[5 * 4 + 3] == 0) {
            RocketSmoke.place(pose, RocketBone.SHIP, 0, RocketMotion.HOLD_Y + timing.level.top() + HOLD_MIDDLE, 24, at);
            light(5, at[0], at[1], at[2], 0.8F * open * night);
        }
        lamps(pose, clock, night, flight && t < timing.liftoff + 12);
        flameReach = (float) RocketMotion.mix(DAY_REACH, NIGHT_REACH, night);
        flameSoftness = 0.45F * night;
        floods(model, night);
        float flood = Math.max(pose.flood * 0.9F, night > 0.45F ? 1 : 0) * (0.25F + 0.75F * night);
        if (night > 0.05F) {
            // The beacons first: the lowest quality has few halos, and they are what shows the site from afar.
            halos(model, model.beacons, eye, 3, lamps[Lamp.RED.ordinal()] * 0.8F * night, 1, 0.2F, 0.12F);
            halos(model, model.floods, eye, 3.5, 0.7F * flood, 1, 0.91F, 0.77F);
        }
        shining = halo > 0;
    }

    /** How far the doors of the hold are open, from 0 to 1. */
    static float holdOpen(RocketPose pose) {
        return Math.min(1, pose.get(RocketBone.DOOR_R, RocketPose.TURN_Y) / 90);
    }

    private static RocketBone bone(int flame) {
        return flame == 0 ? RocketBone.SHIP : flame == 1 ? RocketBone.BOOSTER_R : RocketBone.BOOSTER_L;
    }

    private void flame(RocketPose pose, int i, float flicker) {
        int source = i < 3 ? 0 : i - 2;
        float k = pose.flames[source];
        if (k <= 0.01F || pose.singleEngine && (i == 1 || i == 2)) {
            return;
        }
        burning = true;
        RocketSmoke.place(pose, bone(source), BELLS[i][0], RocketMotion.PAD - 15, BELLS[i][1], at);
        RocketSmoke.place(pose, bone(source), BELLS[i][0], RocketMotion.PAD - 31, BELLS[i][1], under);
        double height = at[1], floor = Math.abs(at[0]) < 9 && Math.abs(at[2]) < 4.5 ? 17.6 : 0;
        double full = (source == 0 ? 11 : 15) * (0.35 + 0.65 * k) * (1 + RocketMotion.linear(height, 90, 250) * 0.9);
        int f = i * 12;
        flames[f] = (float) at[0];
        flames[f + 1] = (float) at[1];
        flames[f + 2] = (float) at[2];
        flames[f + 3] = (float) Math.min(full, Math.max(1.4, height - floor + 0.6));
        flames[f + 4] = (float) (under[0] - at[0]);
        flames[f + 5] = (float) (under[1] - at[1]);
        flames[f + 6] = (float) (under[2] - at[2]);
        flames[f + 7] = Math.min(1, k * 1.15F) * flicker;
        flames[f + 8] = source == 0 ? 0.62F : 0.95F;
        flames[f + 9] = (float) RocketMotion.linear(height, 100, 280);
    }

    private void light(int i, double x, double y, double z, float power) {
        lights[i * 4] = (float) x;
        lights[i * 4 + 1] = (float) y;
        lights[i * 4 + 2] = (float) z;
        lights[i * 4 + 3] = power;
    }

    /** The site's floodlights, at night only: each lights the faces turned to it, less and less with the distance. */
    private void floods(RocketModel model, float night) {
        floodCount = 0;
        float power = (float) RocketMotion.ramp(night, 0.15, 0.8);
        if (power < 0.01F) {
            return;
        }
        // One side a little stronger than the other, which gives the round body its shape.
        flood(-GROUND_X, GROUND_Y, FRONT_Z, 0, 1, -0.5, 3.6F * power, 38);
        flood(GROUND_X, GROUND_Y, FRONT_Z, 0, 1, -0.5, 0.9F * power, 40);
        flood(-GROUND_X, GROUND_Y, BACK_Z, 0, 1, 0.5, 2.4F * power, 34);
        flood(GROUND_X, GROUND_Y, BACK_Z, 0, 1, 0.5, 0.8F * power, 34);
        for (int corner = 0; corner < 4; corner++) {
            int x = (corner & 1) * 2 - 1, z = (corner & 2) - 1;
            flood(x * DECK_X, DECK_Y, z * DECK_Z, -x * 0.6, 1, -z * 0.4, (x < 0 ? 2.2F : 1.2F) * power, 9);
        }
        for (RocketModel.LampAt lamp : model.floods) {
            if (model.isShown(lamp.part())) {
                model.world(lamp.part()).transformPosition(lamp.middle(), place);
                model.world(lamp.part()).transformDirection(lamp.shines(), towards);
                // The lamps hang in pairs; the outer one stands for both.
                if (Math.abs(place.x) > PAIR_X) {
                    flood(place.x, place.y, place.z, towards.x - Math.signum(place.x) * 0.3, towards.y, towards.z, 2.2F * power, 16);
                }
            }
        }
    }

    private void flood(double x, double y, double z, double toX, double toY, double toZ, float power, float reach) {
        if (floodCount == FLOODS) {
            return;
        }
        int f = floodCount++ * 8;
        double length = Math.sqrt(toX * toX + toY * toY + toZ * toZ);
        floods[f] = (float) x;
        floods[f + 1] = (float) y;
        floods[f + 2] = (float) z;
        floods[f + 3] = power;
        floods[f + 4] = (float) (toX / length);
        floods[f + 5] = (float) (toY / length);
        floods[f + 6] = (float) (toZ / length);
        floods[f + 7] = reach;
    }

    private void halos(RocketModel model, List<RocketModel.LampAt> lamps, Vec3 eye, double size, float power, float r, float g, float b) {
        for (RocketModel.LampAt lamp : lamps) {
            if (model.isShown(lamp.part())) {
                model.world(lamp.part()).transformPosition(lamp.middle(), place);
                halo(place.x, place.y, place.z, size + place.distance((float) eye.x, (float) eye.y, (float) eye.z) * 0.03, power * seen(model, lamp, eye), r, g, b);
            }
        }
    }

    /** A lamp in a housing has no halo from behind; it comes in over the first third of the turn towards its face. */
    private float seen(RocketModel model, RocketModel.LampAt lamp, Vec3 eye) {
        if (lamp.shines().lengthSquared() == 0) {
            return 1;
        }
        model.world(lamp.part()).transformDirection(lamp.shines(), towards).normalize();
        double x = eye.x - place.x, y = eye.y - place.y, z = eye.z - place.z;
        return (float) Math.clamp(3 * (x * towards.x + y * towards.y + z * towards.z) / Math.max(0.01, Math.sqrt(x * x + y * y + z * z)), 0, 1);
    }

    private void halo(double x, double y, double z, double size, float power, float r, float g, float b) {
        if (halo >= haloLimit || power < 0.01F) {
            return;
        }
        int h = halo++ * 8;
        halos[h] = (float) x;
        halos[h + 1] = (float) y;
        halos[h + 2] = (float) z;
        halos[h + 3] = (float) size;
        halos[h + 4] = r * power;
        halos[h + 5] = g * power;
        halos[h + 6] = b * power;
    }

    private void lamp(Lamp lamp, double brightness) {
        lamps[lamp.ordinal()] = (float) Math.min(1.1, brightness);
    }

    private void lamps(RocketPose pose, float clock, float night, boolean leaving) {
        double pulse = Math.sin(clock * 5);
        double blink = clock * 0.8 % 1 < 0.42 ? 1 : 0.06;
        lamp(Lamp.RED, blink);
        lamp(Lamp.FL, 0.45 + 0.75 * Math.max(pose.flood, night));
        lamp(Lamp.ARM, 0.25 + pose.armLight * 0.9);
        lamp(Lamp.CA, 0.25 + pose.armLight * 0.9);
        lamp(Lamp.LEVER, pose.ready ? 0.6 + 0.5 * pulse : 0.35);
        lamp(Lamp.HOUSE, 0.5 + 0.6 * night);
        lamp(Lamp.DOCK, 0.4 + 0.8 * night);
        lamp(Lamp.SIGN, pose.ready ? 0.85 + 0.35 * pulse : 0.42);
        lamp(Lamp.GUIDE, 0.25 + 0.55 * night + pose.guide * (0.5 + 0.5 * Math.sin(clock * 9)));
        lamp(Lamp.STAND, 0.6 + 0.5 * night);
        lamp(Lamp.YARD, 0.55 + 0.55 * night);
        lamp(Lamp.PLOT, 0.3);
        lamp(Lamp.GAUGE, 0.7 + 0.35 * night);
        lamp(Lamp.CAP, 0.5 + 0.6 * pose.work * (0.8 + 0.2 * Math.sin(clock * 9)));
        lamp(Lamp.BAY, 0.35 + 0.5 * night + pose.heat);
        lamp(Lamp.GO, pose.ready ? 0.7 + 0.5 * pulse : 0.35 + 0.35 * night);
        lamp(Lamp.WARN, leaving ? blink * 1.2 : 0.2);
        lamp(Lamp.OTHER, 0.95);
        for (int i = 0; i < 10; i++) {
            lamps[COUNTDOWN + i] = i < pose.countdown ? 1.1F : 0;
            lamps[TOWER + i] = i < pose.tower ? 1 : 0;
        }
    }
}
