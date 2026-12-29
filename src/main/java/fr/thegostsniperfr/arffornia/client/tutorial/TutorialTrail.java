package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The guidance trail of a block highlight: orange orbs, the game's own experience orbs, drifting along the walk from the player to the target, so a
 * player who cannot see the beam still knows which way to go. One target at a time, in the step's order: once the
 * player has been near a target, the trail moves on to the next. It fades out within {@link #NEAR} blocks of a
 * target on the player's screen or while they look at it, and comes back when they turn away. When the step names a
 * place to stand, the trail and the arrow lead there first, then to the target.
 */
public final class TutorialTrail {
    static final double NEAR = 3.0;
    private static final double LOOK_DEGREES = 10;
    private static final int RADIUS = 48;
    private static final int REPATH_TICKS = 5;
    private static final double SPACING = 1.6;
    private static final double SPEED = 2.6;
    private static final double MAX_LENGTH = 22;
    /** The side of an orb's picture in blocks, as the game draws its own, and how fast it pulses. */
    private static final float ORB_SIZE = 0.3f;
    private static final double PULSE = 4;
    private static final double VIEW_DEGREES = 32;
    /** The part of the screen, from its centre, where a target counts as seen: no edge pointer leads to it. */
    private static final double SEEN_PART = 0.85;
    /** Half the side of the square the edge pointer needs, in GUI px. */
    private static final int POINTER_ROOM = 18;
    private static final int TURN_PLATE_HEIGHT = 42;
    /** How far along the trail the pointer leads when a wall hides the target, in blocks. */
    private static final double WAY_AHEAD = 4;
    private static final double FACING_DEGREES = 20;
    /** How far a hand reaches, in blocks: from there a target in plain sight needs no detour by the place to stand. */
    static final double REACH = 4.5;

    private static List<TutorialClient.Highlight> seen = List.of();
    private static final Set<AABB> reached = new HashSet<>();
    @Nullable
    private static AABB target;
    private static List<TrailPath.Point> path = List.of();
    private static BlockPos pathFrom = BlockPos.ZERO;
    private static int repathIn;
    private static float shown;
    private static boolean wanted;
    private static int lastDrawn;
    private static int lastVisible;
    private static boolean pointerShown;
    /** Whether blocks stand between the player and the whole target: it is then not in view, wherever they look. */
    private static boolean hidden;
    /** Where the player must stand first, while they are not there and cannot reach the target from where they are. */
    @Nullable
    private static BlockPos stand;
    private static long lastFrameAt;

    private TutorialTrail() {
    }

    /** The block the trail leads to now, if any. */
    @Nullable
    public static AABB target() {
        return target;
    }

    /** Motes drawn in the last frame inside the middle of the view, for the playthrough's comprehension check. */
    public static int lastVisible() {
        return lastVisible;
    }

    /** Whether the screen-edge pointer toward an off-view target was drawn in the last frame. */
    public static boolean pointerShown() {
        return pointerShown;
    }

    /** Whether blocks hide the whole target from the player. */
    public static boolean targetHidden() {
        return hidden;
    }

    /** The block to stand in first, while the trail and the arrow lead there instead of to the target. */
    @Nullable
    public static BlockPos stand() {
        return stand;
    }

    /** Motes drawn in the last frame, for the playthrough's comprehension check. */
    public static int lastDrawn() {
        return lastDrawn;
    }

    static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        List<TutorialClient.Highlight> highlights = TutorialClient.INSTANCE.highlights();
        if (!highlights.equals(seen)) {
            seen = List.copyOf(highlights);
            reached.clear();
            target = null;
            path = List.of();
            shown = 0;
            stand = null;
        }
        if (player == null || level == null || TutorialCamera.active()) {
            wanted = false;
            return;
        }
        List<AABB> targets = new ArrayList<>();
        for (TutorialClient.Highlight h : highlights) {
            if (h.kind() == TutorialClient.Kind.BLOCK && h.trail() && h.box() != null) {
                targets.add(h.box());
            }
        }
        for (AABB box : targets) {
            if (horizontal(player.position(), box) <= NEAR) {
                reached.add(box);
            }
        }
        AABB next = targets.stream().filter(b -> !reached.contains(b)).findFirst().orElse(targets.isEmpty() ? null : targets.getLast());
        if (next != target) {
            target = next;
            path = List.of();
            repathIn = 0;
        }
        if (target == null) {
            wanted = false;
            stand = null;
            return;
        }
        BlockPos before = stand;
        stand = standFirst(standOf(highlights, target), player.blockPosition(), withinReach(player, target));
        if (!Objects.equals(before, stand)) {
            path = List.of();
            repathIn = 0;
        }
        hidden = stand != null || pointsInSight(player, target).isEmpty();
        wanted = hidden || !lookingAt(player, target) && !closeInView(player, target);
        BlockPos feet = player.blockPosition();
        if (--repathIn <= 0 && (path.isEmpty() || !feet.equals(pathFrom))) {
            repathIn = REPATH_TICKS;
            pathFrom = feet;
            AABB box = stand == null ? target : new AABB(stand);
            path = TrailPath.find((x, y, z) -> standable(level, x, y, z), feet.getX(), feet.getY(), feet.getZ(),
                    box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, stand == null ? 1.3 : 0, RADIUS);
            if (path.isEmpty()) {
                path = List.of(new TrailPath.Point(player.getX(), player.getY(), player.getZ()),
                        new TrailPath.Point(box.getCenter().x, box.minY, box.getCenter().z));
            }
        }
    }

    /** {@code place}, or null once the player is there or already has the target within reach from elsewhere. */
    @Nullable
    static BlockPos standFirst(@Nullable BlockPos place, BlockPos feet, boolean targetWithinReach) {
        boolean isThere = place != null && feet.getX() == place.getX() && feet.getZ() == place.getZ() && Math.abs(feet.getY() - place.getY()) <= 1;
        return targetWithinReach || isThere ? null : place;
    }

    @Nullable
    private static BlockPos standOf(List<TutorialClient.Highlight> highlights, AABB box) {
        return highlights.stream().filter(h -> h.box() == box).map(TutorialClient.Highlight::stand).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** Whether the middle of {@code box} is close and in plain sight: a corner seen past a wall is not enough to click it. */
    private static boolean withinReach(LocalPlayer player, AABB box) {
        return player.getEyePosition().distanceTo(box.getCenter()) <= REACH && inSight(player, box, box.getCenter());
    }

    private static boolean inSight(LocalPlayer player, AABB box, Vec3 point) {
        var hit = player.level().clip(new ClipContext(player.getEyePosition(), point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS || box.inflate(0.01).contains(hit.getLocation());
    }

    private static boolean standable(ClientLevel level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
    }

    static double horizontal(Vec3 at, AABB box) {
        double dx = Math.max(0, Math.max(box.minX - at.x, at.x - box.maxX));
        double dz = Math.max(0, Math.max(box.minZ - at.z, at.z - box.maxZ));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** The centre and the eight corners of {@code box}, just inside it. */
    private static List<Vec3> pointsOf(AABB box) {
        AABB inside = box.deflate(0.05);
        List<Vec3> points = new ArrayList<>(List.of(box.getCenter()));
        for (int i = 0; i < 8; i++) {
            points.add(new Vec3((i & 1) == 0 ? inside.minX : inside.maxX, (i & 2) == 0 ? inside.minY : inside.maxY,
                    (i & 4) == 0 ? inside.minZ : inside.maxZ));
        }
        return points;
    }

    /** The points of {@code box} with nothing between them and the player's eyes, wherever they look. */
    private static List<Vec3> pointsInSight(LocalPlayer player, AABB box) {
        return pointsOf(box).stream().filter(point -> inSight(player, box, point)).toList();
    }

    /** Whether a close target needs no guide: a part of it is on the player's screen, not behind a wall. */
    public static boolean closeInView(LocalPlayer player, AABB box) {
        return horizontal(player.position(), box) <= NEAR && pointsInSight(player, box).stream()
                .anyMatch(point -> isOnScreen(player.getLookAngle(), point.subtract(player.getEyePosition())));
    }

    private static boolean lookingAt(LocalPlayer player, AABB box) {
        Vec3 eye = player.getEyePosition();
        if (box.clip(eye, eye.add(player.getLookAngle().scale(64))).isPresent()) {
            return true;
        }
        Vec3 to = box.getCenter().subtract(eye).normalize();
        return Math.toDegrees(Math.acos(Mth.clamp(to.dot(player.getLookAngle()), -1, 1))) < LOOK_DEGREES;
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        long now = Util.getMillis();
        float frame = Math.min(0.25f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;
        shown = Mth.clamp(shown + (wanted ? 1 : -1) * frame * 4f, 0, 1);
        lastDrawn = 0;
        lastVisible = 0;
        // One guide at a time: lights beside an arrow that points elsewhere read as two different places.
        if (shown <= 0 || path.size() < 2 || pointerNeeded(Minecraft.getInstance())) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        Vec3 look = new Vec3(event.getCamera().getLookVector());
        PoseStack pose = event.getPoseStack();
        Matrix4f matrix = pose.last().pose();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Vector3f right = event.getCamera().getLeftVector().negate(new Vector3f()).mul(ORB_SIZE / 2), up = event.getCamera().getUpVector().mul(ORB_SIZE / 2, new Vector3f());
        VertexConsumer orbs = buffers.getBuffer(TrailRenderTypes.ORB);
        double seconds = Util.getMillis() / 1000.0;
        for (TrailPath.Mote mote : TrailPath.motes(TrailPath.length(path), seconds, SPACING, SPEED, MAX_LENGTH)) {
            float alpha = mote.alpha() * shown;
            if (alpha <= 0.01f) {
                continue;
            }
            TrailPath.Point p = TrailPath.at(path, mote.s());
            float bob = (float) (0.06 * Math.sin(seconds * 3 + mote.s()));
            Vector3f at = new Vector3f((float) (p.x() - camera.x), (float) (p.y() + 0.45 + bob - camera.y), (float) (p.z() - camera.z));
            orb(orbs, matrix, at, right, up, seconds * PULSE + mote.s() * 0.7, alpha);
            lastDrawn++;
            if (degreesOff(look, new Vec3(at)) < VIEW_DEGREES) {
                lastVisible++;
            }
        }
        buffers.endBatch(TrailRenderTypes.ORB);
    }

    /** One orb facing the camera; {@code pulse} swells it and warms its colour, as the game does with green and yellow. */
    private static void orb(VertexConsumer out, Matrix4f matrix, Vector3f at, Vector3f right, Vector3f up, double pulse, float alpha) {
        int frame = orbFrame(pulse);
        float u = frame % 4 / 4f, v = frame / 4 / 4f, green = 0.5f + 0.12f * (float) Math.sin(pulse);
        for (int corner = 0; corner < 4; corner++) {
            int x = corner == 0 || corner == 3 ? -1 : 1, y = corner < 2 ? -1 : 1;
            out.addVertex(matrix, at.x + x * right.x + y * up.x, at.y + x * right.y + y * up.y, at.z + x * right.z + y * up.z)
                    .setUv(u + (x + 1) / 8f, v + (1 - y) / 8f).setColor(1f, green, 0.08f, alpha);
        }
    }

    /** The texture's small orbs only: from the fourth frame on they are big and have a red heart. */
    static int orbFrame(double pulse) {
        return Math.clamp(Math.round(1 + Math.sin(pulse)), 0, 2);
    }

    private static double degreesOff(Vec3 look, Vec3 to) {
        return Math.toDegrees(Math.acos(Mth.clamp(to.normalize().dot(look), -1, 1)));
    }

    /** Whether the player sees the point {@code to}, relative to their eyes, on their screen and away from its edges. */
    public static boolean isOnScreen(Vec3 look, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        double depth = to.dot(look);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        double halfHeight = SEEN_PART * depth * Math.tan(Math.toRadians(mc.options.fov().get() / 2.0));
        double halfWidth = halfHeight * mc.getWindow().getWidth() / mc.getWindow().getHeight();
        return depth > 0 && Math.abs(to.dot(right)) < halfWidth && Math.abs(to.dot(right.cross(look))) < halfHeight;
    }

    /** Whether the way to go is out of view, so an arrow must say where to turn. */
    private static boolean pointerNeeded(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || target == null || mc.options.hideGui) {
            return false;
        }
        Vec3 look = player.getLookAngle();
        Vec3 to = way().subtract(player.getEyePosition());
        return !isOnScreen(look, to) || hidden && !facing(look, to);
    }

    /** Whether the way starts straight ahead, where the trail alone leads the player. */
    private static boolean facing(Vec3 look, Vec3 to) {
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        return degreesOff(flat, new Vec3(to.x, 0, to.z)) < FACING_DEGREES;
    }

    /** Where to go first: the target, or the start of the trail when a wall hides the target, so both say the same thing. */
    private static Vec3 way() {
        if (!hidden || path.size() < 2) {
            return target.getCenter();
        }
        TrailPath.Point ahead = TrailPath.at(path, Math.min(WAY_AHEAD, TrailPath.length(path)));
        return new Vec3(ahead.x(), ahead.y() + 0.45, ahead.z());
    }

    /**
     * An arrow at the screen edge pointing toward the target while it is well out of view, since the trail starts at
     * the player's feet and runs behind them when they face away. It stays in the middle band of the screen, clear of
     * the toasts above and the tracker below; a target behind the player points to the nearer side to turn to.
     */
    static void renderPointer(GuiGraphics g, Minecraft mc) {
        pointerShown = false;
        LocalPlayer player = mc.player;
        if (shown <= 0 || !pointerNeeded(mc)) {
            return;
        }
        Vec3 look = player.getLookAngle();
        Vec3 to = way().subtract(player.getEyePosition());
        boolean ahead = hidden && facing(look, to);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(look).normalize();
        double sx = to.dot(right);
        double sy = hidden && !ahead ? 0 : to.dot(up);
        boolean aboveOrBelow = Math.abs(to.y) > 0.7 * to.length();
        if (!ahead && !aboveOrBelow && Math.abs(sx) < 0.15 * to.length() && to.dot(look) < 0) {
            sx = Math.copySign(to.length(), sx == 0 ? 1 : sx);
        }
        double angle = Math.atan2(-sy * 0.5, sx);
        int w = g.guiWidth();
        int h = g.guiHeight();
        float cx = (float) (w / 2.0 + Math.cos(angle) * w * 0.40);
        float cy = (float) (h * 0.40 + Math.sin(angle) * h * 0.04);
        ToastClearance.Area tracker = TutorialHud.trackerArea();
        if (tracker != null && tracker.overlaps(new ToastClearance.Area(cx - POINTER_ROOM, cy - POINTER_ROOM, 2 * POINTER_ROOM, 2 * POINTER_ROOM))) {
            cx = tracker.x() > w / 2f ? tracker.x() - POINTER_ROOM : tracker.x() + tracker.w() + POINTER_ROOM;
        }
        float pulse = 0.75f + 0.25f * (float) Math.sin(Util.getMillis() / 220.0);
        int alpha = (int) (255 * shown * pulse);
        if (standOf(seen, target) != null && Math.abs(Math.cos(angle)) > 0.7) {
            cx = turnPlate(g, cx, cy, Math.cos(angle) < 0, tracker);
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) angle));
        arrow(g, 1, (alpha << 24) | 0x1A1020);
        arrow(g, 0, (alpha << 24) | (ArfTokens.ACCENT & 0xFFFFFF));
        g.pose().popPose();
        pointerShown = true;
    }

    /**
     * The plate that says to turn, under the arrow of a target with a place to stand: on a bare machine panel the arrow alone
     * reads as "this panel". Returns the arrow's x.
     */
    private static float turnPlate(GuiGraphics g, float cx, float cy, boolean left, @Nullable ToastClearance.Area tracker) {
        Component words = Component.translatable(left ? "gui.arffornia.tutorial.turn_left" : "gui.arffornia.tutorial.turn_right");
        int plateWidth = Mth.ceil(ArfKit.width(words, ArfKit.Font.LABEL, ArfKit.CAPTION)) + 16;
        int x = Math.max(4, Math.min(Math.round(cx) - plateWidth / 2, g.guiWidth() - 4 - plateWidth));
        int y = Math.round(cy) - 15;
        if (tracker != null && tracker.overlaps(new ToastClearance.Area(x, y, plateWidth, TURN_PLATE_HEIGHT))) {
            x = Math.round(tracker.x() > g.guiWidth() / 2f ? tracker.x() - 4 - plateWidth : tracker.x() + tracker.w() + 4);
        }
        BrandPaint.panel(g, x, y, plateWidth, TURN_PLATE_HEIGHT, 0xFF000000 | ArfTokens.PLUM_900);
        ArfKit.text(g, words, ArfKit.Font.LABEL, ArfKit.CAPTION, x + plateWidth / 2f, y + 28, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        return x + plateWidth / 2f;
    }

    /** An arrow along +x around the origin, {@code grow} px larger on every side. */
    private static void arrow(GuiGraphics g, int grow, int colour) {
        g.fill(-12 - grow, -3 - grow, -grow, 3 + grow, colour);
        for (int x = -grow; x < 13 + grow; x++) {
            int half = Math.round((13 + grow - x) * 0.7f);
            g.fill(x, -half, x + 1, half, colour);
        }
    }

    static void reset() {
        seen = List.of();
        reached.clear();
        target = null;
        path = List.of();
        shown = 0;
        wanted = false;
        pointerShown = false;
        hidden = false;
        stand = null;
    }
}
