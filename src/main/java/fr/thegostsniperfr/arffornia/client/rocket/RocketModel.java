package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One level of the baked model (tools/rocket/bake.py) as data: its parts, its quads, and where a pose puts each part. */
final class RocketModel {
    private static final int MAGIC = 0x41524653;
    private static final float RAD = (float) (Math.PI / 180);

    /** What colours a face: its own texture, the team's colour, or the ink that reads on it. */
    enum Paint {
        OWN, TEAM, INK
    }

    /** @param corners x, y, z, u, v of the four corners, in blocks and in the part's own axes */
    record Quad(float size, int part, int lamp, Paint paint, float nx, float ny, float nz, float[] corners) {
    }

    /** The middle of a lit cube and the way it shines, zero for all round, in the axes of the part that carries it. */
    record LampAt(int part, int lamp, Vector3f middle, Vector3f shines) {
    }

    final List<Quad> fixed;
    final List<Quad> moving;
    final List<LampAt> floods;
    final List<LampAt> beacons;
    private final RocketBone[] bone;
    private final int[] parent;
    /** The ship, the boosters and what they carry. */
    private final boolean[] flies;
    /** The build step that raises each part. */
    private final int[] step;
    private final Matrix4f[] rest;
    private final float[] restTurn;
    private final Matrix4f[] world;

    RocketModel(InputStream stream) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        if (in.readInt() != MAGIC) {
            throw new IOException("not a baked rocket");
        }
        int count = in.readShort();
        bone = new RocketBone[count];
        parent = new int[count];
        flies = new boolean[count];
        step = new int[count];
        rest = new Matrix4f[count];
        restTurn = new float[count * 3];
        world = new Matrix4f[count];
        for (int i = 0; i < count; i++) {
            String name = in.readUTF();
            // The first parts are what stands still, one per build step.
            bone[i] = i < ElevatorPhases.LAST ? null : RocketBone.byName(name);
            parent[i] = in.readShort();
            flies[i] = bone[i] == RocketBone.SHIP || bone[i] == RocketBone.BOOSTER_L || bone[i] == RocketBone.BOOSTER_R || parent[i] >= 0 && flies[parent[i]];
            step[i] = in.readUnsignedByte();
            float[] m = new float[12];
            for (int k = 0; k < 12; k++) {
                m[k] = in.readFloat();
            }
            rest[i] = new Matrix4f(m[0], m[4], m[8], 0, m[1], m[5], m[9], 0, m[2], m[6], m[10], 0, m[3], m[7], m[11], 1);
            for (int k = 0; k < 3; k++) {
                restTurn[i * 3 + k] = in.readFloat();
            }
            world[i] = new Matrix4f();
        }
        fixed = quads(in);
        moving = quads(in);
        floods = lamps(RocketLights.Lamp.FL.ordinal());
        beacons = lamps(RocketLights.Lamp.RED.ordinal());
    }

    private static List<Quad> quads(DataInputStream in) throws IOException {
        int count = in.readInt();
        List<Quad> quads = new ArrayList<>(count);
        for (int q = 0; q < count; q++) {
            float size = in.readFloat();
            int part = in.readUnsignedByte(), lamp = in.readUnsignedByte();
            Paint paint = Paint.values()[in.readUnsignedByte()];
            float nx = in.readFloat(), ny = in.readFloat(), nz = in.readFloat();
            float[] corners = new float[20];
            for (int v = 0; v < 20; v++) {
                corners[v] = in.readFloat();
            }
            quads.add(new Quad(size, part, lamp, paint, nx, ny, nz, corners));
        }
        return quads;
    }

    int parts() {
        return bone.length;
    }

    /** The part {@code wanted} moves, or -1 when this level has none. */
    int part(RocketBone wanted) {
        for (int i = 0; i < bone.length; i++) {
            if (bone[i] == wanted) {
                return i;
            }
        }
        return -1;
    }

    /** Where the last {@link #pose} put a part. */
    Matrix4f world(int part) {
        return world[part];
    }

    /** Whether the last {@link #pose} shows a part: a hidden one has a matrix of zeros. */
    boolean isShown(int part) {
        return world[part].m33() != 0;
    }

    /** {@code sunk}: how far under its place the last step built still is, in blocks. A hidden part gets a matrix of zeros: its faces have no size, so the card drops them. */
    void pose(RocketPose pose, int phase, float sunk) {
        pose(pose, phase, sunk, false);
    }

    void pose(RocketPose pose, int phase, float sunk, boolean onlyWhatFlies) {
        for (int i = 0; i < bone.length; i++) {
            Matrix4f m = world[i];
            RocketBone b = bone[i];
            if (step[i] > phase) {
                m.zero();
            } else if (b == null) {
                m.identity();
            } else if (pose.get(b, RocketPose.SHOWN) == 0) {
                m.zero();
            } else {
                (parent[i] < 0 ? m.identity() : m.set(world[parent[i]])).mul(rest[i])
                        .translate(pose.get(b, RocketPose.X) / 16, pose.get(b, RocketPose.Y) / 16, pose.get(b, RocketPose.Z) / 16)
                        .rotateZYX((restTurn[i * 3 + 2] + pose.get(b, RocketPose.TURN_Z)) * RAD, (restTurn[i * 3 + 1] + pose.get(b, RocketPose.TURN_Y)) * RAD,
                                (restTurn[i * 3] + pose.get(b, RocketPose.TURN_X)) * RAD);
                float height = pose.get(b, RocketPose.HEIGHT);
                if (height != 1) {
                    m.scale(1, height, 1);
                }
            }
        }
        // Last: the ship hangs from the ground's own part.
        for (int i = 0; i < bone.length && onlyWhatFlies; i++) {
            if (!flies[i]) {
                world[i].zero();
            }
        }
        for (int i = 0; i < bone.length && sunk != 0; i++) {
            if (step[i] == phase && isShown(i)) {
                world[i].m31(world[i].m31() - sunk);
            }
        }
    }

    /** The lit cubes of a lamp class, one entry each: the faces of a cube share their corners. */
    private List<LampAt> lamps(int lamp) {
        List<Quad> left = new ArrayList<>();
        fixed.stream().filter(quad -> quad.lamp() == lamp).forEach(left::add);
        moving.stream().filter(quad -> quad.lamp() == lamp).forEach(left::add);
        List<LampAt> lamps = new ArrayList<>();
        while (!left.isEmpty()) {
            Quad first = left.removeFirst();
            Set<Vector3f> corners = new HashSet<>(corners(first));
            Vector3f shines = facing(first);
            List<Quad> touching;
            do {
                touching = left.stream().filter(quad -> quad.part() == first.part() && corners(quad).stream().anyMatch(corners::contains)).toList();
                touching.forEach(quad -> {
                    corners.addAll(corners(quad));
                    shines.add(facing(quad));
                });
                left.removeAll(touching);
            } while (!touching.isEmpty());
            Vector3f middle = new Vector3f();
            corners.forEach(middle::add);
            lamps.add(new LampAt(first.part(), lamp, middle.div(corners.size()), shines.length() < 0.01F ? shines.zero() : shines.normalize()));
        }
        return List.copyOf(lamps);
    }

    /** A cube's drawn faces cancel out, but for the one the model leaves out against its housing. */
    private static Vector3f facing(Quad quad) {
        return new Vector3f(quad.nx(), quad.ny(), quad.nz()).mul(quad.size() * quad.size());
    }

    private static List<Vector3f> corners(Quad quad) {
        List<Vector3f> corners = new ArrayList<>();
        for (int v = 0; v < 20; v += 5) {
            // Rounded to a hundredth of a block: a turned cube's faces are worked out one by one.
            corners.add(new Vector3f(Math.round(quad.corners()[v] * 100) / 100F, Math.round(quad.corners()[v + 1] * 100) / 100F, Math.round(quad.corners()[v + 2] * 100) / 100F));
        }
        return corners;
    }
}
