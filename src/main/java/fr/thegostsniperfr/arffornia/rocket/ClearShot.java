package fr.thegostsniperfr.arffornia.rocket;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Keeps the guided view out of the ground. The film is written for a rocket on open flat land; here each of its places is
 * checked against the real one. Where a block is in the way, the view turns around what the film looks at, up first, then
 * aside, then closer, to the nearest place in the open that sees it.
 */
public final class ClearShot {
    /** What stands around the rocket. The site's own blocks never hide it: they are drawn as the tower and the rocket. */
    public interface Land {
        boolean hides(int x, int y, int z);

        /** Anything a camera cannot be in, water and the site's own blocks included. */
        boolean fills(int x, int y, int z);

        /** The film's own places may brush the tower and the rocket. */
        boolean isOfSite(int x, int y, int z);

        /** Nothing is drawn around a camera outside the chunks this client has. */
        boolean isKnown(int x, int z);
    }

    /** Degrees up and aside around what is looked at, and the share of the distance kept. */
    record Turn(double up, double aside, double nearer) {
        static final Turn NONE = new Turn(0, 0, 1);

        private double cost() {
            return up + Math.abs(aside) * 0.8 + (1 - nearer) * 60;
        }

        @Nullable
        Vec3 apply(Vec3 wanted, Vec3 look) {
            if (this == NONE) {
                return wanted;
            }
            Vec3 from = wanted.subtract(look);
            double flat = Math.hypot(from.x, from.z), far = from.length() * nearer;
            double height = Math.toDegrees(Math.atan2(from.y, flat)) + up, heading = Math.atan2(from.z, from.x) + Math.toRadians(aside);
            if (height > STEEPEST) {
                return null;
            }
            double level = far * Math.cos(Math.toRadians(height));
            return look.add(level * Math.cos(heading), far * Math.sin(Math.toRadians(height)), level * Math.sin(heading));
        }
    }

    private static final double STEEPEST = 82;
    /** Free space around the eye in blocks: to stay in a place, and to move to a new one. */
    private static final double STAYS = 0.3, MOVES = 1;
    /** How far beside what is looked at the view must be free too, and how close to it a block no longer counts. */
    private static final double BESIDE = 2.5, AT_SUBJECT = 1.5;
    /** The film cut to another shot when its place moved this much in a frame, seen from its subject. */
    private static final double CUT = 4;
    private static final List<Turn> TURNS = turns();

    private Turn turn = Turn.NONE;
    @Nullable
    private Vec3 lastFrom;

    private static List<Turn> turns() {
        List<Turn> turns = new ArrayList<>();
        for (double nearer : new double[] {1, 0.75, 0.5, 0.3}) {
            for (int up = 0; up <= 160; up += 8) {
                for (int aside = -180; aside < 180; aside += 20) {
                    turns.add(new Turn(up, aside, nearer));
                }
            }
        }
        turns.sort(Comparator.comparingDouble(Turn::cost));
        return List.copyOf(turns);
    }

    /** Where to look from in this frame; null when no place around the rocket is free. */
    @Nullable
    public Vec3 from(Land land, Vec3 wanted, Vec3 look) {
        Vec3 from = wanted.subtract(look);
        if (lastFrom == null || lastFrom.distanceTo(from) > CUT) {
            turn = Turn.NONE;
        }
        lastFrom = from;
        Vec3 eye = turn.apply(wanted, look);
        if (eye != null && isFree(land, eye, STAYS, turn != Turn.NONE) && sees(land, eye, look, false)) {
            return eye;
        }
        for (Turn next : TURNS) {
            eye = next.apply(wanted, look);
            if (eye != null && isFree(land, eye, MOVES, true) && sees(land, eye, look, true)) {
                turn = next;
                return eye;
            }
        }
        lastFrom = null;
        return null;
    }

    /** Whether the eye can stand here on its way to a place. */
    public static boolean isOpen(Land land, Vec3 eye) {
        return isFree(land, eye, STAYS, false);
    }

    private static boolean isFree(Land land, Vec3 eye, double around, boolean isOutOfSite) {
        if (!land.isKnown(Mth.floor(eye.x), Mth.floor(eye.z))) {
            return false;
        }
        for (int x = Mth.floor(eye.x - around); x <= Mth.floor(eye.x + around); x++) {
            for (int y = Mth.floor(eye.y - around); y <= Mth.floor(eye.y + around); y++) {
                for (int z = Mth.floor(eye.z - around); z <= Mth.floor(eye.z + around); z++) {
                    if (land.fills(x, y, z) && (isOutOfSite || !land.isOfSite(x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** @param isWhole on both sides of the subject too, not only one of them */
    private static boolean sees(Land land, Vec3 eye, Vec3 look, boolean isWhole) {
        if (!isClear(land, eye, look)) {
            return false;
        }
        Vec3 to = look.subtract(eye);
        double flat = Math.hypot(to.x, to.z);
        if (flat < 1e-3) {
            return true;
        }
        Vec3 side = new Vec3(-to.z / flat * BESIDE, 0, to.x / flat * BESIDE);
        boolean left = isClear(land, eye, look.add(side));
        return isWhole ? left && isClear(land, eye, look.subtract(side)) : left || isClear(land, eye, look.subtract(side));
    }

    /** Every block between two places, but the last ones before the second. */
    public static boolean isClear(Land land, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        double length = way.length() - AT_SUBJECT;
        if (length <= 0) {
            return true;
        }
        Vec3 along = way.normalize();
        int x = Mth.floor(from.x), y = Mth.floor(from.y), z = Mth.floor(from.z);
        double nextX = first(from.x, along.x), nextY = first(from.y, along.y), nextZ = first(from.z, along.z);
        while (true) {
            if (land.hides(x, y, z)) {
                return false;
            }
            double next = Math.min(nextX, Math.min(nextY, nextZ));
            if (next > length) {
                return true;
            }
            if (next == nextX) {
                x += (int) Math.signum(along.x);
                nextX += 1 / Math.abs(along.x);
            } else if (next == nextY) {
                y += (int) Math.signum(along.y);
                nextY += 1 / Math.abs(along.y);
            } else {
                z += (int) Math.signum(along.z);
                nextZ += 1 / Math.abs(along.z);
            }
        }
    }

    /** How far along the way the next block starts on one axis. */
    private static double first(double at, double along) {
        return along == 0 ? Double.POSITIVE_INFINITY : (along > 0 ? Math.floor(at) + 1 - at : at - Math.floor(at)) / Math.abs(along);
    }
}
